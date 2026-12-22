package com.davi.gymapp.reminder.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davi.gymapp.reminder.data.DailyReminder
import com.davi.gymapp.reminder.data.ReminderSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReminderUiState(val settings: ReminderSettings = ReminderSettings(), val busy: Boolean = false, val error: String? = null)

@HiltViewModel
class ReminderViewModel @Inject constructor(private val reminder: DailyReminder) : ViewModel() {
    private val _state = MutableStateFlow(ReminderUiState())
    val state = _state.asStateFlow()
    private var refreshJob: Job? = null
    private var toggleJob: Job? = null

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            try {
                val settings = reminder.reconcile()
                _state.value = _state.value.copy(settings = settings, error = null)
            }
            catch (error: CancellationException) { throw error }
            catch (_: Exception) { _state.value = _state.value.copy(error = "Não foi possível programar o lembrete diário.") }
        }
    }

    fun setEnabled(accountId: String, enabled: Boolean) {
        if (toggleJob?.isActive == true) return
        refreshJob?.cancel()
        _state.value = _state.value.copy(busy = true, error = null)
        toggleJob = viewModelScope.launch {
            try {
                val settings = reminder.setEnabled(accountId, enabled)
                _state.value = _state.value.copy(settings = settings)
            }
            catch (error: CancellationException) { throw error }
            catch (_: Exception) { _state.value = _state.value.copy(error = "Não foi possível alterar o lembrete diário.") }
            finally { _state.value = _state.value.copy(busy = false) }
        }
    }

    fun claimPermissionPrompt(accountId: String, onPrompt: () -> Unit) {
        viewModelScope.launch {
            try {
                if (reminder.claimPermissionPrompt(accountId) && _state.value.settings.accountId == accountId) onPrompt()
                refresh()
            } catch (error: CancellationException) { throw error }
            catch (_: Exception) { _state.value = _state.value.copy(error = "Não foi possível solicitar a permissão.") }
        }
    }
}
