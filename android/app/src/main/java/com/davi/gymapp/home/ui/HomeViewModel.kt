package com.davi.gymapp.home.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davi.gymapp.home.data.HealthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ConnectionStatus {
    Checking,
    Available,
    Unavailable,
    PermissionRequired,
}

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val repository: HealthRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(ConnectionStatus.Checking)
        val uiState = _uiState.asStateFlow()
        private var connectionJob: Job? = null

        fun localNetworkPermissionRequired() {
            connectionJob?.cancel()
            _uiState.value = ConnectionStatus.PermissionRequired
        }

        fun checkConnection() {
            if (connectionJob?.isActive == true) return
            _uiState.value = ConnectionStatus.Checking
            connectionJob =
                viewModelScope.launch {
                    _uiState.value =
                        if (repository.isServerAvailable()) {
                            ConnectionStatus.Available
                        } else {
                            ConnectionStatus.Unavailable
                        }
                }
        }
    }
