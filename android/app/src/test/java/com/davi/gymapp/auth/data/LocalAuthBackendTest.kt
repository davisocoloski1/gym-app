package com.davi.gymapp.auth.data

import com.davi.gymapp.core.network.GymApi
import com.davi.gymapp.core.network.createAuthHttpClient
import com.davi.gymapp.core.network.createRetrofit
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

class LocalAuthBackendTest {
    @Test
    fun `real backend rotates tokens and rejects a replaced session`() =
        runBlocking {
            val url = System.getenv("GYM_TEST_AUTH_BACKEND_URL")
            assumeTrue(!url.isNullOrBlank())
            val retrofit = createRetrofit(checkNotNull(url), createAuthHttpClient(OkHttpClient()))
            val api = retrofit.create(AuthApi::class.java)
            val gymApi = retrofit.create(GymApi::class.java)
            var persisted: StoredSession? = null
            val store =
                object : SessionStore {
                    override fun read() = persisted

                    override fun write(session: StoredSession?) {
                        persisted = session
                    }
                }
            var now = Instant.now()
            val clock =
                object : Clock() {
                    override fun instant() = now

                    override fun getZone(): ZoneId = ZoneOffset.UTC

                    override fun withZone(zone: ZoneId): Clock = this
                }
            val repository = AuthRepository(api, gymApi, store, clock)
            val email = "android-${UUID.randomUUID()}@example.com"
            val password = "Test-password123!"
            repository.register("Android test", email, password)
            val account = (repository.state.value as AuthState.SignedIn).account
            val original = checkNotNull(persisted?.tokens)
            now = now.plusSeconds(901)
            assertEquals(account, repository.authorized(account.id, api::me))
            val rotated = checkNotNull(persisted?.tokens)
            assertNotEquals(original.refreshToken, rotated.refreshToken)
            assertNotEquals(original.accessToken, rotated.accessToken)
            assertEquals(original.sessionExpiresAt, rotated.sessionExpiresAt)

            val replacement = api.login(Credentials(email, password))
            repository.restore()
            assertEquals(AuthIssue.SessionExpired, (repository.state.value as AuthState.SignedOut).issue)
            assertNull(persisted?.tokens)
            api.logout("Bearer ${replacement.accessToken}")
        }
}
