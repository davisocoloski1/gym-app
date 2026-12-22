package com.davi.gymapp.history.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davi.gymapp.history.data.BodyMeasurement
import com.davi.gymapp.history.data.ExerciseHistoryEntry
import com.davi.gymapp.history.data.HistoryPeriod
import com.davi.gymapp.history.data.HistoryRepository
import com.davi.gymapp.history.data.LatestMeasurements
import com.davi.gymapp.history.data.SessionDetail
import com.davi.gymapp.history.data.SessionSummary
import com.davi.gymapp.history.data.historyDetail
import com.davi.gymapp.history.data.measurementFromInput
import com.davi.gymapp.history.data.mergeExerciseHistory
import com.davi.gymapp.history.data.mergeSessions
import com.davi.gymapp.execution.data.WorkoutSession
import com.davi.gymapp.training.data.Exercise
import com.davi.gymapp.training.data.Page
import com.davi.gymapp.training.ui.trainingError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

enum class HistoryTab(val title: String) { Workouts("Treinos"), Exercises("Exercícios"), Body("Corporal") }

data class HistoryPage<T>(
    val items: List<T> = emptyList(),
    val offset: Int = 0,
    val total: Int = 0,
    val loading: Boolean = false,
    val attempted: Boolean = false,
    val error: String? = null,
) {
    val hasMore get() = offset < total

    fun received(page: Page<T>, append: Boolean, key: (T) -> String): HistoryPage<T> = copy(
        items = ((if (append) items else emptyList()) + page.items).distinctBy(key),
        offset = if (page.items.isEmpty()) page.total else page.offset + page.items.size,
        total = page.total, loading = false, attempted = true, error = null,
    )
}

data class HistoryUiState(
    val account: String? = null,
    val tab: HistoryTab = HistoryTab.Workouts,
    val period: HistoryPeriod = HistoryPeriod(),
    val pending: List<WorkoutSession> = emptyList(),
    val sessionPage: HistoryPage<SessionSummary> = HistoryPage(),
    val selectedSession: String? = null,
    val detail: SessionDetail? = null,
    val detailLoading: Boolean = false,
    val detailError: String? = null,
    val exerciseId: String? = null,
    val exerciseName: String = "",
    val exercisePage: HistoryPage<ExerciseHistoryEntry> = HistoryPage(),
    val search: String = "",
    val catalog: HistoryPage<Exercise> = HistoryPage(),
    val measurementPage: HistoryPage<BodyMeasurement> = HistoryPage(),
    val latest: LatestMeasurements = LatestMeasurements(),
    val latestLoading: Boolean = false,
    val latestError: String? = null,
    val measurementSaving: Boolean = false,
    val measurementError: String? = null,
    val pendingMeasurement: BodyMeasurement? = null,
    val pendingMeasurementLoaded: Boolean = false,
) {
    val sessions get() = mergeSessions(sessionPage.items, pending, period)
    val exerciseEntries get() = exerciseId?.let { mergeExerciseHistory(exercisePage.items, pending, it, period) }.orEmpty()
}

@HiltViewModel
class HistoryViewModel @Inject constructor(private val repository: HistoryRepository, private val clock: Clock) : ViewModel() {
    private val _state = MutableStateFlow(HistoryUiState())
    val state = _state.asStateFlow()
    private var observation: Job? = null
    private var sessionJob: Job? = null
    private var detailJob: Job? = null
    private var exerciseJob: Job? = null
    private var catalogJob: Job? = null
    private var measurementJob: Job? = null
    private var latestJob: Job? = null
    private var saveJob: Job? = null

    fun bind(account: String) {
        if (_state.value.account == account) return
        listOf(observation, sessionJob, detailJob, exerciseJob, catalogJob, measurementJob, latestJob, saveJob).forEach { it?.cancel() }
        _state.value = HistoryUiState(account = account)
        observation = viewModelScope.launch {
            try {
                _state.value = _state.value.copy(pendingMeasurement = repository.pendingMeasurement(account), pendingMeasurementLoaded = true)
                repository.pendingSessions(account).collect { pending ->
                    val previous = _state.value
                    val removed = previous.pending.map { it.id }.toSet() - pending.map { it.id }.toSet()
                    _state.value = previous.copy(pending = pending)
                    previous.selectedSession?.let { id ->
                        pending.find { it.id == id }?.let { local ->
                            if (previous.detail?.summary?.localPending == true) _state.value = _state.value.copy(detail = local.historyDetail())
                        }
                        if (id in removed) openSession(id)
                    }
                    if (removed.isNotEmpty()) {
                        if (previous.sessionPage.attempted) loadSessions()
                        if (previous.exercisePage.attempted && previous.exerciseId != null) loadExercise()
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.value = _state.value.copy(sessionPage = _state.value.sessionPage.copy(error = trainingError(error)))
            }
        }
    }

    fun openTab(tab: HistoryTab) {
        _state.value = _state.value.copy(tab = tab, selectedSession = null, detail = null)
        detailJob?.cancel()
        val current = _state.value
        when (tab) {
            HistoryTab.Workouts -> if (!current.sessionPage.attempted && !current.sessionPage.loading) loadSessions()
            HistoryTab.Exercises -> if (current.exerciseId != null) {
                if (!current.exercisePage.attempted && !current.exercisePage.loading) loadExercise()
            } else if (!current.catalog.attempted && !current.catalog.loading) loadCatalog()
            HistoryTab.Body -> if (!current.measurementPage.attempted && !current.measurementPage.loading) loadMeasurements()
        }
    }

    fun setPeriod(period: HistoryPeriod) {
        if (_state.value.period == period) return
        sessionJob?.cancel()
        exerciseJob?.cancel()
        _state.value = _state.value.copy(period = period, sessionPage = HistoryPage(), exercisePage = HistoryPage())
        if (_state.value.tab == HistoryTab.Workouts) loadSessions()
        if (_state.value.tab == HistoryTab.Exercises && _state.value.exerciseId != null) loadExercise()
    }

    fun loadSessions(append: Boolean = false) {
        val current = _state.value
        val account = current.account ?: return
        if (append && (current.sessionPage.loading || !current.sessionPage.hasMore)) return
        sessionJob?.cancel()
        val offset = if (append) current.sessionPage.offset else 0
        _state.value = current.copy(sessionPage = current.sessionPage.copy(loading = true, error = null))
        sessionJob = viewModelScope.launch {
            try {
                val page = repository.sessions(account, current.period, offset)
                _state.value = _state.value.copy(sessionPage = _state.value.sessionPage.received(page, append) { it.id })
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) {
                _state.value = _state.value.copy(sessionPage = _state.value.sessionPage.copy(loading = false, attempted = true, error = trainingError(error)))
            }
        }
    }

    fun openSession(id: String) {
        val account = _state.value.account ?: return
        detailJob?.cancel()
        val local = _state.value.pending.find { it.id == id }
        _state.value = _state.value.copy(selectedSession = id, detail = local?.historyDetail(), detailLoading = local == null || local.remoteStored, detailError = null)
        if (local != null && !local.remoteStored) return
        detailJob = viewModelScope.launch {
            try {
                val detail = repository.detail(account, id)
                _state.value = _state.value.copy(detail = detail, detailLoading = false)
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { _state.value = _state.value.copy(detailLoading = false, detailError = trainingError(error)) }
        }
    }

    fun closeSession() {
        detailJob?.cancel()
        _state.value = _state.value.copy(selectedSession = null, detail = null, detailLoading = false, detailError = null)
    }

    fun selectExercise(id: String, name: String) {
        closeSession()
        exerciseJob?.cancel()
        _state.value = _state.value.copy(tab = HistoryTab.Exercises, exerciseId = id, exerciseName = name, exercisePage = HistoryPage())
        loadExercise()
    }

    fun changeExercise() {
        exerciseJob?.cancel()
        _state.value = _state.value.copy(exerciseId = null, exerciseName = "", exercisePage = HistoryPage())
        if (!_state.value.catalog.attempted) loadCatalog()
    }

    fun searchExercises(query: String) {
        _state.value = _state.value.copy(search = query, catalog = HistoryPage())
        loadCatalog(debounce = true)
    }

    fun loadCatalog(append: Boolean = false, debounce: Boolean = false) {
        val current = _state.value
        val account = current.account ?: return
        if (append && (current.catalog.loading || !current.catalog.hasMore)) return
        catalogJob?.cancel()
        val offset = if (append) current.catalog.offset else 0
        _state.value = current.copy(catalog = current.catalog.copy(loading = true, error = null))
        catalogJob = viewModelScope.launch {
            try {
                if (debounce) delay(300)
                val page = repository.exercises(account, current.search, offset)
                _state.value = _state.value.copy(catalog = _state.value.catalog.received(page, append) { it.id })
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { _state.value = _state.value.copy(catalog = _state.value.catalog.copy(loading = false, attempted = true, error = trainingError(error))) }
        }
    }

    fun loadExercise(append: Boolean = false) {
        val current = _state.value
        val account = current.account ?: return
        val id = current.exerciseId ?: return
        if (append && (current.exercisePage.loading || !current.exercisePage.hasMore)) return
        exerciseJob?.cancel()
        val offset = if (append) current.exercisePage.offset else 0
        _state.value = current.copy(exercisePage = current.exercisePage.copy(loading = true, error = null))
        exerciseJob = viewModelScope.launch {
            try {
                val page = repository.exerciseHistory(account, id, current.period, offset)
                _state.value = _state.value.copy(exercisePage = _state.value.exercisePage.received(page, append) { it.sessionId })
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { _state.value = _state.value.copy(exercisePage = _state.value.exercisePage.copy(loading = false, attempted = true, error = trainingError(error))) }
        }
    }

    fun loadMeasurements(append: Boolean = false) {
        val current = _state.value
        val account = current.account ?: return
        if (append && (current.measurementPage.loading || !current.measurementPage.hasMore)) return
        measurementJob?.cancel()
        val offset = if (append) current.measurementPage.offset else 0
        _state.value = current.copy(measurementPage = current.measurementPage.copy(loading = true, error = null))
        measurementJob = viewModelScope.launch {
            try {
                val page = repository.measurements(account, offset)
                _state.value = _state.value.copy(measurementPage = _state.value.measurementPage.received(page, append) { it.id })
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { _state.value = _state.value.copy(measurementPage = _state.value.measurementPage.copy(loading = false, attempted = true, error = trainingError(error))) }
        }
    }

    fun loadLatest() {
        val account = _state.value.account ?: return
        latestJob?.cancel()
        _state.value = _state.value.copy(latestLoading = true, latestError = null)
        latestJob = viewModelScope.launch {
            try {
                val latest = repository.latestMeasurements(account)
                _state.value = _state.value.copy(latest = latest, latestLoading = false)
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { _state.value = _state.value.copy(latestLoading = false, latestError = trainingError(error)) }
        }
    }

    fun saveMeasurement(weight: String, height: String, date: LocalDate, onSaved: () -> Unit) {
        val measurement = measurementFromInput(weight, height, date, clock.instant(), ZoneId.systemDefault())
        if (measurement == null) {
            _state.value = _state.value.copy(measurementError = "Informe peso e/ou altura positivos, com até duas casas decimais, e uma data válida.")
            return
        }
        sendMeasurement(measurement, onSaved)
    }

    fun retryMeasurement(onSaved: () -> Unit = {}) = sendMeasurement(null, onSaved)

    private fun sendMeasurement(value: BodyMeasurement?, onSaved: () -> Unit) {
        val account = _state.value.account ?: return
        if (saveJob?.isActive == true) return
        _state.value = _state.value.copy(measurementSaving = true, measurementError = null)
        saveJob = viewModelScope.launch {
            try {
                val saved = repository.saveMeasurement(account, value)
                val previous = _state.value
                fun newest(old: BodyMeasurement?, hasValue: Boolean): BodyMeasurement? =
                    if (hasValue && (old == null || !Instant.parse(saved.measuredAt).isBefore(Instant.parse(old.measuredAt)))) saved else old
                _state.value = previous.copy(pendingMeasurement = null, latest = LatestMeasurements(newest(previous.latest.weight, saved.weightKg != null), newest(previous.latest.height, saved.heightCm != null)))
                onSaved()
                loadLatest()
                if (previous.measurementPage.attempted) loadMeasurements()
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) {
                _state.value = _state.value.copy(measurementError = trainingError(error), pendingMeasurement = repository.pendingMeasurement(account))
            } finally {
                _state.value = _state.value.copy(measurementSaving = false)
            }
        }
    }

    fun clearMeasurementError() { _state.value = _state.value.copy(measurementError = null) }
}
