package com.davi.gymapp.home.data

import com.davi.gymapp.core.network.GymApi
import com.davi.gymapp.core.network.createRetrofit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HealthRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repository: HealthRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val api =
            createRetrofit(server.url("/api/v1/").toString(), OkHttpClient())
                .create(GymApi::class.java)
        repository = HealthRepository(api)
    }

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun `server health is parsed and versioned route is used`() =
        runBlocking {
            server.enqueue(MockResponse().setBody("""{"status":"ok","extra":true}"""))
            assertTrue(repository.isServerAvailable())
            assertEquals("/api/v1/health", server.takeRequest().path)
        }

    @Test
    fun `server failure is reported without throwing`() =
        runBlocking {
            server.enqueue(MockResponse().setResponseCode(503))
            assertFalse(repository.isServerAvailable())
        }

    @Test
    fun `invalid response is reported as unavailable`() =
        runBlocking {
            server.enqueue(MockResponse().setBody("{invalid"))
            assertFalse(repository.isServerAvailable())
        }

    @Test(expected = CancellationException::class)
    fun `cancellation remains cancellation`() =
        runBlocking<Unit> {
            val cancelled =
                HealthRepository(
                    object : GymApi {
                        override suspend fun health(): Nothing = throw CancellationException()
                    },
                )
            cancelled.isServerAvailable()
        }
}
