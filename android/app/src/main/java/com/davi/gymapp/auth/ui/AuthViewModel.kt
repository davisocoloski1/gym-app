package com.davi.gymapp.auth.ui

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davi.gymapp.R
import com.davi.gymapp.auth.data.AuthFailure
import com.davi.gymapp.auth.data.AuthIssue
import com.davi.gymapp.auth.data.AuthRepository
import com.davi.gymapp.auth.data.AuthState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthUiState(
    val registering: Boolean = false,
    val busy: Boolean = false,
    val loggingOut: Boolean = false,
    @StringRes val error: Int? = null,
    val registrationCompleted: Boolean = false,
)

@HiltViewModel
class AuthViewModel
    @Inject
    constructor(
        private val repository: AuthRepository,
    ) : ViewModel() {
        val session = repository.state
        private val _uiState = MutableStateFlow(AuthUiState())
        val uiState = _uiState.asStateFlow()
        private var operation: Job? = null

        init {
            restore()
            viewModelScope.launch {
                session.collectLatest { current ->
                    if (current is AuthState.SignedIn) {
                        delay((current.sessionExpiresAt - System.currentTimeMillis()).coerceAtLeast(0))
                        try {
                            repository.expireIfNeeded()
                        } catch (_: AuthFailure) {
                            // The repository publishes the signed-out state on storage failure.
                        }
                    }
                }
            }
        }

        fun restore() = runOperation { repository.restore() }

        fun onForeground() {
            if (session.value is AuthState.SignedIn) restore()
        }

        fun showRegistration(registering: Boolean) {
            if (!_uiState.value.busy) _uiState.value = AuthUiState(registering = registering)
        }

        fun submit(
            name: String,
            email: String,
            password: String,
            confirmation: String,
        ) {
            val registering = _uiState.value.registering
            val error =
                when {
                    email.isBlank() || !email.contains('@') || email.length > 254 -> R.string.auth_email_invalid
                    password.isEmpty() || password.codePointCount(0, password.length) > 256 -> R.string.auth_password_invalid
                    registering && (name.isBlank() || name.trim().length > 120) -> R.string.auth_name_invalid
                    registering && !hasPasswordRequirements(password) -> R.string.auth_password_policy
                    registering && password != confirmation -> R.string.auth_password_mismatch
                    else -> null
                }
            if (error != null) {
                _uiState.value = _uiState.value.copy(error = error)
                return
            }
            runOperation {
                if (registering) {
                    repository.register(name.trim(), email.trim(), password)
                } else {
                    repository.login(email.trim(), password)
                }
                _uiState.value = AuthUiState()
            }
        }

        fun logout() =
            runOperation(loggingOut = true) {
                repository.logout()
                _uiState.value = AuthUiState()
            }

        private fun hasPasswordRequirements(password: String): Boolean =
            password.codePointCount(0, password.length) >= 12 &&
                password.contains(Regex("\\p{N}")) &&
                password.contains(Regex("[\\p{P}\\p{S}]"))

        private fun runOperation(
            loggingOut: Boolean = false,
            action: suspend () -> Unit,
        ) {
            if (operation?.isActive == true) return
            _uiState.value = _uiState.value.copy(busy = true, loggingOut = loggingOut, error = null, registrationCompleted = false)
            operation =
                viewModelScope.launch {
                    try {
                        action()
                    } catch (failure: AuthFailure) {
                        _uiState.value =
                            _uiState.value.copy(
                                registering = _uiState.value.registering && !failure.accountCreated,
                                error = failure.issue.messageResource(),
                                registrationCompleted = failure.accountCreated,
                            )
                    } finally {
                        _uiState.value = _uiState.value.copy(busy = false, loggingOut = false)
                    }
                }
        }
    }

@StringRes
fun AuthIssue.messageResource(): Int =
    when (this) {
        AuthIssue.InvalidCredentials -> R.string.auth_invalid_credentials
        AuthIssue.DuplicateEmail -> R.string.auth_duplicate_email
        AuthIssue.InvalidInput -> R.string.auth_invalid_input
        AuthIssue.RateLimited -> R.string.auth_rate_limited
        AuthIssue.Connection -> R.string.auth_connection_error
        AuthIssue.Server -> R.string.auth_server_error
        AuthIssue.SessionExpired -> R.string.auth_expired
        AuthIssue.RefreshUncertain -> R.string.auth_refresh_uncertain
        AuthIssue.Storage -> R.string.auth_storage_error
    }
