package com.davi.gymapp.auth.data

import com.davi.gymapp.core.network.GymApi
import com.davi.gymapp.core.network.createAuthHttpClient
import com.davi.gymapp.core.network.createRetrofit
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.UnknownHostException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

class AuthRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var store: MemoryStore
    private lateinit var clock: MutableClock
    private lateinit var repository: AuthRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        clock = MutableClock()
        store = MemoryStore()
        repository = createRepository()
    }

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun `register logs in and loads account`() =
        runBlocking {
            server.enqueue(accountResponse(201))
            enqueueLogin()
            repository.register("Davi", "davi@example.com", "Test-password123!")
            assertEquals("/api/v1/auth/register", server.takeRequest().path)
            assertEquals("/api/v1/auth/login", server.takeRequest().path)
            val me = server.takeRequest()
            assertEquals("/api/v1/users/me", me.path)
            assertEquals("Bearer access-1", me.getHeader("Authorization"))
            assertEquals("account-1", signedIn().account.id)
            assertEquals("refresh-1", store.session?.tokens?.refreshToken)
        }

    @Test
    fun `restore uses previous account when network fails and refreshes when back online`() =
        runBlocking {
            login()
            clock.advanceSeconds(901)
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
            repository = createRepository()
            repository.restore()
            assertEquals("account-1", signedIn().account.id)
            assertTrue(store.session!!.refreshStarted)
            assertNotNull(store.session!!.refreshRecoveryKey)
            server.enqueue(tokensResponse("2"))
            server.enqueue(accountResponse())
            repository = createRepository()
            repository.restore()
            assertEquals("account-1", signedIn().account.id)
            assertEquals("refresh-2", store.session?.tokens?.refreshToken)
            assertNull(store.session?.refreshRecoveryKey)
            val requests = List(server.requestCount) { server.takeRequest() }.filter { it.path == "/api/v1/auth/refresh" }
            assertEquals(2, requests.size)
            assertEquals(requests[0].body.readUtf8(), requests[1].body.readUtf8())
        }

    @Test
    fun `refresh rate limit preserves session and later rotates both tokens`() =
        runBlocking {
            login()
            clock.advanceSeconds(901)
            server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "1"))
            repository.restore()
            assertEquals("account-1", signedIn().account.id)
            assertTrue(store.session!!.refreshStarted)
            assertEquals("refresh-1", store.session?.tokens?.refreshToken)
            server.enqueue(tokensResponse("2"))
            server.enqueue(accountResponse())
            repository.restore()
            assertEquals("refresh-2", store.session?.tokens?.refreshToken)
            val requests = List(server.requestCount) { server.takeRequest() }
            assertEquals("Bearer access-2", requests.last().getHeader("Authorization"))
        }

    @Test
    fun `offline refresh failure before sending can recover with the same token`() =
        runBlocking {
            login()
            clock.advanceSeconds(901)
            val offlineRetrofit =
                createRetrofit(
                    "http://offline.invalid/api/v1/",
                    createAuthHttpClient(OkHttpClient.Builder().dns { throw UnknownHostException() }.build()),
                )
            val offlineRepository =
                AuthRepository(
                    offlineRetrofit.create(AuthApi::class.java),
                    offlineRetrofit.create(GymApi::class.java),
                    store,
                    clock,
                )
            offlineRepository.restore()
            assertTrue(offlineRepository.state.value is AuthState.SignedIn)
            assertTrue(store.session!!.refreshStarted)
            assertEquals("refresh-1", store.session?.tokens?.refreshToken)

            server.enqueue(tokensResponse("2"))
            server.enqueue(accountResponse())
            repository = createRepository()
            repository.restore()
            assertEquals("account-1", signedIn().account.id)
            assertEquals("refresh-2", store.session?.tokens?.refreshToken)
        }

    @Test
    fun `concurrent protected requests use a single refresh and retry on unauthorized`() =
        runBlocking {
            login()
            val api = createApi()
            server.dispatcher =
                object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse =
                        when {
                            request.path == "/api/v1/auth/refresh" -> tokensResponse("2").setBodyDelay(100, TimeUnit.MILLISECONDS)
                            request.getHeader("Authorization") == "Bearer access-1" -> MockResponse().setResponseCode(401)
                            else -> accountResponse()
                        }
                }
            val results =
                listOf(
                    async { repository.authorized("account-1", api::me) },
                    async { repository.authorized("account-1", api::me) },
                ).awaitAll()
            assertEquals(listOf("account-1", "account-1"), results.map { it.id })
            val requests = List(server.requestCount) { server.takeRequest() }
            val refresh = requests.filter { it.path == "/api/v1/auth/refresh" }
            assertEquals(1, refresh.size)
            assertTrue(
                refresh
                    .single()
                    .body
                    .readUtf8()
                    .contains("refresh-1"),
            )
            assertEquals(2, requests.count { it.getHeader("Authorization") == "Bearer access-2" })
            assertEquals("refresh-2", store.session?.tokens?.refreshToken)
        }

    @Test
    fun `absolute expiration requires login and retains owner for offline recovery`() =
        runBlocking {
            login()
            clock.advanceSeconds(90L * 24 * 60 * 60)
            repository.expireIfNeeded()
            val state = repository.state.value as AuthState.SignedOut
            assertEquals(AuthIssue.SessionExpired, state.issue)
            assertEquals("account-1", state.previousUserId)
            assertNull(store.session?.tokens)
            assertEquals(2, server.requestCount)
        }

    @Test
    fun `revoked session loses credentials after refresh is rejected`() =
        runBlocking {
            login()
            server.enqueue(MockResponse().setResponseCode(401))
            server.enqueue(MockResponse().setResponseCode(401))
            repository.restore()
            assertEquals(AuthIssue.SessionExpired, (repository.state.value as AuthState.SignedOut).issue)
            assertNull(store.session?.tokens)
        }

    @Test
    fun `logout failure preserves session and only confirmed logout clears it`() =
        runBlocking {
            login()
            server.enqueue(MockResponse().setResponseCode(503))
            assertEquals(AuthIssue.Server, failure { repository.logout() }.issue)
            assertNotNull(store.session?.tokens)
            assertEquals("account-1", signedIn().account.id)
            server.enqueue(MockResponse().setResponseCode(204))
            repository.logout()
            assertNull(store.session)
            assertTrue(repository.state.value is AuthState.SignedOut)
        }

    @Test
    fun `pending request for a different account is never sent using new credentials`() =
        runBlocking {
            login()
            server.enqueue(MockResponse().setResponseCode(204))
            repository.logout()
            server.enqueue(tokensResponse("2"))
            server.enqueue(accountResponse(id = "account-2"))
            repository.login("other@example.com", "Test-password123!")
            val requestsBefore = server.requestCount
            assertEquals(AuthIssue.SessionExpired, failure { repository.authorized("account-1", createApi()::me) }.issue)
            assertEquals(requestsBefore, server.requestCount)
            assertEquals("account-2", signedIn().account.id)
        }

    @Test
    fun `account created is reported when login fails after registration`() =
        runBlocking {
            server.enqueue(accountResponse(201))
            server.enqueue(MockResponse().setResponseCode(503))
            val failure = failure { repository.register("Davi", "davi@example.com", "Test-password123!") }
            assertEquals(AuthIssue.Server, failure.issue)
            assertTrue(failure.accountCreated)
            assertNull(store.session)
        }

    @Test
    fun `profile failure after login can be recovered without another login`() =
        runBlocking {
            server.enqueue(tokensResponse("1"))
            server.enqueue(MockResponse().setResponseCode(503))
            assertEquals(AuthIssue.Server, failure { repository.login("davi@example.com", "Test-password123!") }.issue)
            assertTrue(repository.state.value is AuthState.SignedOut)
            assertNotNull(store.session?.tokens)
            server.enqueue(accountResponse())
            repository = createRepository()
            repository.restore()
            assertEquals("account-1", signedIn().account.id)
            assertEquals(3, server.requestCount)
        }

    @Test
    fun `invalid credentials do not create local session`() =
        runBlocking {
            server.enqueue(MockResponse().setResponseCode(401))
            assertEquals(AuthIssue.InvalidCredentials, failure { repository.login("davi@example.com", "wrong") }.issue)
            assertNull(store.session)
        }

    private fun createApi(): AuthApi = retrofit().create(AuthApi::class.java)

    private fun retrofit() =
        createRetrofit(
            server.url("/api/v1/").toString(),
            createAuthHttpClient(OkHttpClient.Builder().readTimeout(2, TimeUnit.SECONDS).build()),
        )

    private fun createRepository() = AuthRepository(createApi(), retrofit().create(GymApi::class.java), store, clock)

    private suspend fun login() {
        enqueueLogin()
        repository.login("davi@example.com", "Test-password123!")
    }

    private fun enqueueLogin() {
        server.enqueue(tokensResponse("1"))
        server.enqueue(accountResponse())
    }

    private fun accountResponse(
        status: Int = 200,
        id: String = "account-1",
    ) = MockResponse()
        .setResponseCode(status)
        .setBody("""{"id":"$id","name":"Davi","email":"davi@example.com","role":"user"}""")

    private fun tokensResponse(number: String) =
        MockResponse().setBody(
            """{"access_token":"access-$number","refresh_token":"refresh-$number","expires_in":900,"session_expires_at":"2027-03-21T00:00:00Z"}""",
        )

    private fun signedIn() = repository.state.value as AuthState.SignedIn

    private suspend fun failure(block: suspend () -> Unit): AuthFailure {
        try {
            block()
        } catch (failure: AuthFailure) {
            return failure
        }
        error("Expected an authentication failure")
    }

    private class MemoryStore : SessionStore {
        var session: StoredSession? = null

        override fun read() = session

        override fun write(session: StoredSession?) {
            this.session = session
        }
    }

    private class MutableClock : Clock() {
        private var now = Instant.parse("2026-12-21T00:00:00Z")

        override fun instant() = now

        override fun getZone(): ZoneId = ZoneOffset.UTC

        override fun withZone(zone: ZoneId): Clock = this

        fun advanceSeconds(seconds: Long) {
            now = now.plusSeconds(seconds)
        }
    }
}
