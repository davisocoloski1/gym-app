package com.davi.gymapp.execution.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davi.gymapp.execution.data.ExecutionFailure
import com.davi.gymapp.execution.data.AdministrativeDecision
import com.davi.gymapp.execution.data.ProofKind
import com.davi.gymapp.execution.data.ExecutionOverview
import com.davi.gymapp.execution.data.ExecutionRepository
import com.davi.gymapp.execution.data.PhotoFiles
import com.davi.gymapp.execution.data.PhotoProof
import com.davi.gymapp.execution.data.WorkoutSyncCoordinator
import com.davi.gymapp.execution.data.RecordedActivity
import com.davi.gymapp.execution.data.RecordedSet
import com.davi.gymapp.execution.data.RestAlarm
import com.davi.gymapp.execution.data.RestKind
import com.davi.gymapp.execution.data.trainingDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

data class ExecutionUiState(
    val accountId: String? = null,
    val overview: ExecutionOverview = ExecutionOverview(),
    val loaded: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val networkAvailable: Boolean = false,
) {
    fun completedToday(now: Long): Boolean = trainingDate(Instant.ofEpochMilli(now), ZoneId.systemDefault()) in overview.completedDays

    fun synchronizedToday(now: Long): Boolean = trainingDate(Instant.ofEpochMilli(now), ZoneId.systemDefault()) in overview.synchronizedDays
}

@HiltViewModel
class ExecutionViewModel @Inject constructor(
    private val repository: ExecutionRepository,
    private val clock: Clock,
    private val alarms: RestAlarm,
    val photoFiles: PhotoFiles,
    private val sync: WorkoutSyncCoordinator,
) : ViewModel() {
    private val _state = MutableStateFlow(ExecutionUiState())
    val state = _state.asStateFlow()
    private val _now = MutableStateFlow(clock.millis())
    val now = _now.asStateFlow()
    private val _exactAvailable = MutableStateFlow(alarms.exactAvailable())
    val exactAvailable = _exactAvailable.asStateFlow()
    private var observation: Job? = null
    private var operation: Job? = null

    init {
        viewModelScope.launch {
            while (true) {
                val currentTime = clock.millis()
                _now.value = currentTime
                val connected = sync.hasNetwork()
                if (_state.value.networkAvailable != connected) _state.value = _state.value.copy(networkAvailable = connected)
                val session = _state.value.overview.active
                val rest = session?.rest
                if (session != null && rest?.deadlineMillis != null && rest.remainingAt(currentTime) == 0L) {
                    try {
                        repository.expireRest(session.accountId, session.id, rest.id)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        _state.value = _state.value.copy(error = "Não foi possível atualizar o cronômetro.")
                    }
                }
                delay(1000 - currentTime % 1000)
            }
        }
    }

    fun bind(accountId: String?) {
        if (accountId == _state.value.accountId && observation?.isActive == true) return
        val previous = _state.value.accountId
        observation?.cancel()
        operation?.cancel()
        _state.value = ExecutionUiState(accountId = accountId, loaded = accountId == null, networkAvailable = sync.hasNetwork())
        observation = viewModelScope.launch {
            try {
                if (previous != null && previous != accountId) repository.pauseOnAccountChange(previous)
                if (accountId == null) return@launch
                repository.observe(accountId).collect { overview ->
                    _state.value = _state.value.copy(overview = overview, loaded = true)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _state.value = _state.value.copy(error = "Não foi possível recuperar os dados locais do treino.")
            }
        }
    }

    fun onForeground() {
        _exactAvailable.value = alarms.exactAvailable()
        viewModelScope.launch {
            try {
                repository.restoreAlarms()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _state.value = _state.value.copy(error = "Não foi possível restaurar o cronômetro.")
            }
        }
    }

    fun requestSync(accountId: String) = sync.request(accountId)

    fun retrySync(accountId: String) = action(accountId) {
        repository.clearSyncFailures(accountId)
        sync.request(accountId)
    }

    fun confirmPhoto(accountId: String, sessionId: String, proof: PhotoProof, onSaved: () -> Unit) = action(accountId) {
        repository.recordProof(accountId, sessionId, proof)
        sync.request(accountId)
        onSaved()
    }

    fun start(accountId: String, workoutId: String, onStarted: () -> Unit) = action(accountId) {
        repository.start(accountId, workoutId)
        onStarted()
    }

    fun recordSet(accountId: String, exerciseId: String, index: Int?, value: RecordedSet) = action(accountId) {
        repository.recordSet(accountId, exerciseId, index, value)
    }

    fun removeSet(accountId: String, exerciseId: String, index: Int) = action(accountId) {
        repository.removeSet(accountId, exerciseId, index)
    }

    fun recordActivity(accountId: String, warmup: Boolean, value: RecordedActivity?) = action(accountId) {
        repository.recordActivity(accountId, warmup, value)
    }

    fun configureRest(accountId: String, kind: RestKind, seconds: Int) = action(accountId) {
        repository.configureRest(accountId, kind, seconds)
    }

    fun pauseRest(accountId: String) = action(accountId) { repository.pauseRest(accountId) }
    fun resumeRest(accountId: String) = action(accountId) { repository.resumeRest(accountId) }
    fun restartRest(accountId: String) = action(accountId) { repository.restartRest(accountId) }
    fun skipRest(accountId: String) = action(accountId) { repository.skipRest(accountId) }

    fun finish(accountId: String, onFinished: () -> Unit) = action(accountId) {
        repository.finish(accountId, waitForOnline = sync.hasNetwork())
        sync.request(accountId)
        onFinished()
    }

    fun setAdministrativeMode(accountId: String, enabled: Boolean) = action(accountId) {
        repository.setAdministrativeMode(accountId, enabled)
        sync.request(accountId)
    }

    fun decideProof(accountId: String, kind: ProofKind, id: String?, decision: AdministrativeDecision?, reason: String?) = action(accountId) {
        repository.decideProof(accountId, kind, id, decision, reason)
        sync.request(accountId)
    }

    fun completionExceptions(accountId: String, strength: Boolean, cardio: Boolean, waivePhotos: Boolean, reason: String?, onFinished: () -> Unit) = action(accountId) {
        repository.setCompletionExceptions(accountId, strength, cardio, waivePhotos, reason)
        if (waivePhotos) {
            repository.finish(accountId, waitForOnline = sync.hasNetwork())
            sync.request(accountId)
            onFinished()
        }
    }

    fun cancel(accountId: String, onCancelled: () -> Unit) = action(accountId) {
        repository.cancel(accountId)
        onCancelled()
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    private fun action(accountId: String, operation: suspend () -> Unit) {
        if (_state.value.accountId != accountId || !_state.value.loaded || this.operation?.isActive == true) return
        _state.value = _state.value.copy(busy = true, error = null)
        this.operation = viewModelScope.launch {
            try {
                operation()
            } catch (error: CancellationException) {
                throw error
            } catch (error: ExecutionFailure) {
                if (_state.value.accountId == accountId) _state.value = _state.value.copy(error = error.message)
            } catch (_: Exception) {
                if (_state.value.accountId == accountId) _state.value = _state.value.copy(error = "Não foi possível salvar o treino. Tente novamente.")
            } finally {
                if (_state.value.accountId == accountId) _state.value = _state.value.copy(busy = false)
            }
        }
    }
}
