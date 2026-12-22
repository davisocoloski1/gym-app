package com.davi.gymapp.home.data

import com.davi.gymapp.core.network.GymApi
import com.davi.gymapp.core.network.createRetrofit
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class LocalBackendTest {
    @Test
    fun `client connects to local FastAPI instance`() =
        runBlocking {
            val url = System.getenv("GYM_TEST_BACKEND_URL")
            assumeTrue("Local backend test is opt-in", !url.isNullOrBlank())
            val api = createRetrofit(requireNotNull(url), OkHttpClient()).create(GymApi::class.java)
            assertTrue(HealthRepository(api).isServerAvailable())
        }
}
