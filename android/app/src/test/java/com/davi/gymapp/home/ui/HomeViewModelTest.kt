package com.davi.gymapp.home.ui

import com.davi.gymapp.core.network.GymApi
import com.davi.gymapp.core.network.HealthResponse
import com.davi.gymapp.home.data.HealthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    @Test
    fun `connection check can recover after server becomes available`() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            try {
                var status = "unavailable"
                val repository =
                    HealthRepository(
                        object : GymApi {
                            override suspend fun health() = HealthResponse(status)
                        },
                    )
                val viewModel = HomeViewModel(repository)
                viewModel.localNetworkPermissionRequired()
                assertEquals(ConnectionStatus.PermissionRequired, viewModel.uiState.value)
                viewModel.checkConnection()
                assertEquals(ConnectionStatus.Checking, viewModel.uiState.value)
                advanceUntilIdle()
                assertEquals(ConnectionStatus.Unavailable, viewModel.uiState.value)
                status = "ok"
                viewModel.checkConnection()
                advanceUntilIdle()
                assertEquals(ConnectionStatus.Available, viewModel.uiState.value)
            } finally {
                Dispatchers.resetMain()
            }
        }
}
