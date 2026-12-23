package com.davi.gymapp.auth.data

import com.davi.gymapp.core.network.GymApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.time.Clock
import java.time.DateTimeException
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class AuthIssue {
    InvalidCredentials,
    DuplicateEmail,
    InvalidInput,
    RateLimited,
    Connection,
    Server,
    SessionExpired,
    RefreshUncertain,
    Storage,
}

class AuthFailure(
    val issue: AuthIssue,
    val accountCreated: Boolean = false,
) : Exception(issue.name)

sealed interface AuthState {
    data object Loading : AuthState

    data class SignedOut(
        val issue: AuthIssue? = null,
        val previousUserId: String? = null,
    ) : AuthState

    data class SignedIn(
        val account: Account,
        val sessionKey: String,
        val sessionExpiresAt: Long,
    ) : AuthState
}

@Singleton
class AuthRepository
    @Inject
    constructor(
        private val api: AuthApi,
        private val gymApi: GymApi,
        private val store: SessionStore,
        private val clock: Clock,
    ) {
        private val mutex = Mutex()
        private val _state = MutableStateFlow<AuthState>(AuthState.Loading)
        val state = _state.asStateFlow()
        private var loaded = false
        private var session: StoredSession? = null

        // Alarm delivery must be able to identify the last local account without making an API call.
        suspend fun localReminderOwner(): String? = withContext(Dispatchers.IO) {
            when (val current = state.value) {
                is AuthState.SignedIn -> current.account.id
                is AuthState.SignedOut -> current.previousUserId
                AuthState.Loading -> mutex.withLock {
                    try {
                        if (!loaded) {
                            session = store.read()
                            loaded = true
                        }
                        session?.account?.id ?: session?.previousUserId
                    } catch (_: SessionStorageException) { null }
                }
            }
        }

        suspend fun restore() =
            withContext(Dispatchers.IO) {
                mutex.withLock {
                    try {
                        if (!loaded) {
                            loaded = true
                            session = store.read()
                        }
                        if (session?.tokens == null) {
                            publish(if (session?.previousUserId != null) AuthIssue.SessionExpired else null)
                            return@withLock
                        }
                        checkSessionLocked()
                        fetchAccountLocked()
                    } catch (failure: AuthFailure) {
                        publish(failure.issue)
                    } catch (_: SessionStorageException) {
                        storageFailed()
                    }
                }
            }

        suspend fun login(
            email: String,
            password: String,
        ) = withContext(Dispatchers.IO) {
            mutex.withLock { loginLocked(email, password) }
        }

        suspend fun register(
            name: String,
            email: String,
            password: String,
        ) = withContext(Dispatchers.IO) {
            mutex.withLock {
                authCall { api.register(Registration(name, email, password)) }
                try {
                    loginLocked(email, password)
                } catch (failure: AuthFailure) {
                    throw AuthFailure(failure.issue, accountCreated = true)
                }
            }
        }

        suspend fun logout() =
            withContext(Dispatchers.IO) {
                mutex.withLock {
                    if (session?.tokens == null) {
                        if (session != null) { save(null); publish() }
                        return@withLock
                    }
                    try {
                        authCall { requestLocked { api.logout(it) } }
                    } catch (failure: AuthFailure) {
                        if (failure.issue != AuthIssue.SessionExpired) throw failure
                    }
                    save(null)
                    publish()
                }
            }

        suspend fun expireIfNeeded() =
            withContext(Dispatchers.IO) {
                mutex.withLock {
                    if (session?.tokens?.sessionExpiresAt?.let { it <= clock.millis() } == true) {
                        invalidateLocked()
                    }
                }
            }

        // Protected data requests must carry their owning account, including queued work.
        suspend fun <T> authorized(
            accountId: String,
            request: suspend (String) -> T,
        ): T =
            withContext(Dispatchers.IO) {
                val (key, token) =
                    mutex.withLock {
                        if (session?.account?.id != accountId) throw AuthFailure(AuthIssue.SessionExpired)
                        val current = checkSessionLocked()
                        current.key to usableTokenLocked()
                    }
                val result =
                    try {
                        request(bearer(token))
                    } catch (error: HttpException) {
                        if (error.code() != 401) throw error
                        val replacement =
                            mutex.withLock {
                                requireSessionKeyLocked(key)
                                tokenAfterUnauthorizedLocked(token)
                            }
                        try {
                            request(bearer(replacement))
                        } catch (retry: HttpException) {
                            if (retry.code() != 401) throw retry
                            mutex.withLock {
                                requireSessionKeyLocked(key)
                                if (session?.tokens?.accessToken == replacement) invalidateLocked()
                            }
                            throw AuthFailure(AuthIssue.SessionExpired)
                        }
                    }
                mutex.withLock { requireSessionKeyLocked(key) }
                result
            }

        private suspend fun loginLocked(
            email: String,
            password: String,
        ) {
            val response = authCall { api.login(Credentials(email, password)) }
            save(StoredSession(key = UUID.randomUUID().toString(), tokens = response.toTokens()))
            try {
                fetchAccountLocked()
            } catch (failure: AuthFailure) {
                publish(failure.issue)
                throw failure
            }
        }

        private suspend fun fetchAccountLocked() {
            val account = authCall { requestLocked { api.me(it) } }
            val current = checkSessionLocked()
            if (current.account?.id?.let { it != account.id } == true) {
                invalidateLocked()
                throw AuthFailure(AuthIssue.SessionExpired)
            }
            save(current.copy(account = account))
            publish()
        }

        private suspend fun <T> requestLocked(request: suspend (String) -> T): T {
            val original = usableTokenLocked()
            return try {
                request(bearer(original))
            } catch (error: HttpException) {
                if (error.code() != 401) throw error
                val replacement = tokenAfterUnauthorizedLocked(original)
                try {
                    request(bearer(replacement))
                } catch (retry: HttpException) {
                    if (retry.code() != 401) throw retry
                    invalidateLocked()
                    throw AuthFailure(AuthIssue.SessionExpired)
                }
            }
        }

        private suspend fun usableTokenLocked(): String {
            val tokens = checkNotNull(checkSessionLocked().tokens)
            return if (checkSessionLocked().refreshStarted || tokens.accessExpiresAt <= clock.millis()) refreshLocked() else tokens.accessToken
        }

        private suspend fun tokenAfterUnauthorizedLocked(previous: String): String {
            val tokens = checkNotNull(checkSessionLocked().tokens)
            return if (tokens.accessToken != previous) usableTokenLocked() else refreshLocked()
        }

        private suspend fun refreshLocked(): String {
            val current = checkSessionLocked()
            val tokens = checkNotNull(current.tokens)
            // Sessions interrupted by pre-1.1 clients have no recovery key.
            if (current.refreshStarted && current.refreshRecoveryKey == null) {
                authCall { gymApi.health() }
                invalidateLocked(AuthIssue.RefreshUncertain)
                throw AuthFailure(AuthIssue.RefreshUncertain)
            }
            val recoveryKey = current.refreshRecoveryKey ?: (UUID.randomUUID().toString() + UUID.randomUUID().toString())
            save(current.copy(refreshStarted = true, refreshRecoveryKey = recoveryKey))
            val response =
                try {
                    api.refresh(RefreshRequest(tokens.refreshToken, recoveryKey))
                } catch (error: HttpException) {
                    when (error.code()) {
                        401 -> {
                            invalidateLocked()
                            throw AuthFailure(AuthIssue.SessionExpired)
                        }
                    }
                    throw error.toFailure()
                } catch (_: IOException) {
                    throw AuthFailure(AuthIssue.Connection)
                } catch (_: SerializationException) {
                    throw AuthFailure(AuthIssue.Server)
                }
            val replacement = response.toTokens()
            save(current.copy(tokens = replacement, refreshStarted = false, refreshRecoveryKey = null))
            return replacement.accessToken
        }

        private fun checkSessionLocked(): StoredSession {
            val current = session ?: throw AuthFailure(AuthIssue.SessionExpired)
            val tokens = current.tokens ?: throw AuthFailure(AuthIssue.SessionExpired)
            if (tokens.sessionExpiresAt <= clock.millis()) {
                invalidateLocked()
                throw AuthFailure(AuthIssue.SessionExpired)
            }
            return current
        }

        private fun requireSessionKeyLocked(key: String) {
            if (checkSessionLocked().key != key) throw AuthFailure(AuthIssue.SessionExpired)
        }

        private fun invalidateLocked(issue: AuthIssue = AuthIssue.SessionExpired) {
            val current = session
            val owner = current?.account?.id ?: current?.previousUserId
            save(if (current != null && owner != null) StoredSession(key = current.key, previousUserId = owner) else null)
            _state.value = AuthState.SignedOut(issue, owner)
        }

        private fun publish(issue: AuthIssue? = null) {
            val current = session
            val tokens = current?.tokens
            val account = current?.account
            _state.value =
                if (account != null && tokens != null && tokens.sessionExpiresAt > clock.millis()) {
                    AuthState.SignedIn(account, current.key, tokens.sessionExpiresAt)
                } else {
                    AuthState.SignedOut(issue, current?.account?.id ?: current?.previousUserId)
                }
        }

        private fun save(value: StoredSession?) {
            try {
                store.write(value)
                session = value
                loaded = true
            } catch (_: SessionStorageException) {
                storageFailed()
                throw AuthFailure(AuthIssue.Storage)
            }
        }

        private fun storageFailed() {
            val previousUserId = session?.account?.id ?: session?.previousUserId
            session = null
            _state.value = AuthState.SignedOut(AuthIssue.Storage, previousUserId)
            try {
                store.write(null)
            } catch (_: SessionStorageException) {
                // Keep the app signed out if the credential store is unavailable.
            }
        }

        private fun TokenResponse.toTokens(): SessionTokens {
            val expiresAt =
                try {
                    Instant.parse(sessionExpiresAt).toEpochMilli()
                } catch (_: DateTimeException) {
                    throw AuthFailure(AuthIssue.Server)
                }
            if (accessToken.isBlank() || refreshToken.isBlank() || expiresIn !in 0..900) throw AuthFailure(AuthIssue.Server)
            return SessionTokens(accessToken, refreshToken, minOf(clock.millis() + expiresIn * 1000, expiresAt), expiresAt)
        }

        private suspend fun <T> authCall(call: suspend () -> T): T =
            try {
                call()
            } catch (error: HttpException) {
                throw error.toFailure()
            } catch (_: SerializationException) {
                throw AuthFailure(AuthIssue.Server)
            } catch (_: IOException) {
                throw AuthFailure(AuthIssue.Connection)
            }

        private fun HttpException.toFailure() =
            AuthFailure(
                when (code()) {
                    401 -> AuthIssue.InvalidCredentials
                    409 -> AuthIssue.DuplicateEmail
                    422 -> AuthIssue.InvalidInput
                    429 -> AuthIssue.RateLimited
                    else -> AuthIssue.Server
                },
            )

        private fun bearer(token: String) = "Bearer $token"
    }
