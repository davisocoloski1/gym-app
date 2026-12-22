package com.davi.gymapp.training.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davi.gymapp.auth.data.AuthFailure
import com.davi.gymapp.auth.data.AuthIssue
import com.davi.gymapp.execution.data.ExecutionRepository
import com.davi.gymapp.training.data.DraftIssue
import com.davi.gymapp.training.data.Exercise
import com.davi.gymapp.training.data.ExerciseCategory
import com.davi.gymapp.training.data.ExerciseFilter
import com.davi.gymapp.training.data.ExerciseWrite
import com.davi.gymapp.training.data.InvalidDraft
import com.davi.gymapp.training.data.MuscleGroup
import com.davi.gymapp.training.data.MuscleGroupWrite
import com.davi.gymapp.training.data.PlanDraft
import com.davi.gymapp.training.data.PlanKind
import com.davi.gymapp.training.data.TrainingRepository
import com.davi.gymapp.training.data.WorkoutPlan
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

internal fun trainingError(error: Exception): String =
    when (error) {
        is InvalidDraft ->
            when (error.issue) {
                DraftIssue.Name -> "Informe um nome válido para a ficha e cada treino."
                DraftIssue.Rest -> "O descanso entre séries deve ser de 0 a 180 segundos e entre exercícios de 0 a 300 segundos."
                DraftIssue.Sets -> "Informe uma quantidade positiva de séries ou deixe em branco."
                DraftIssue.Repetitions -> "Informe um intervalo válido de repetições."
                DraftIssue.CardioDuration -> "Informe uma duração positiva para o cardio ou deixe em branco."
                DraftIssue.Distance -> "Informe uma distância positiva em metros ou deixe em branco."
                DraftIssue.WarmupDuration -> "A duração do aquecimento deve ser de 1 a 600 segundos."
            }
        is AuthFailure ->
            when (error.issue) {
                AuthIssue.Connection -> "Sem conexão com o servidor. Tente novamente."
                AuthIssue.RateLimited -> "Muitas tentativas. Aguarde antes de tentar novamente."
                AuthIssue.SessionExpired, AuthIssue.RefreshUncertain -> "Entre novamente para continuar."
                else -> "Não foi possível autenticar a operação."
            }
        is HttpException ->
            when (error.code()) {
                403 -> "Sua conta não tem permissão para esta operação."
                404 -> "Registro não encontrado ou indisponível."
                409 -> "Alteração em conflito com os dados existentes. Verifique os registros vinculados."
                422 -> "Confira os dados informados e os exercícios e grupos disponíveis."
                429 -> "Muitas tentativas. Aguarde antes de tentar novamente."
                else -> "O servidor não conseguiu concluir a operação."
            }
        is IOException -> "Não foi possível conectar ao servidor. Tente novamente."
        is SerializationException -> "Não foi possível ler os dados do servidor."
        else -> "Não foi possível concluir a operação."
    }

data class PlansUiState(
    val kind: PlanKind = PlanKind.Personal,
    val search: String = "",
    val plans: List<WorkoutPlan> = emptyList(),
    val total: Int = 0,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val listError: String? = null,
    val actionError: String? = null,
    val detail: WorkoutPlan? = null,
    val draft: PlanDraft? = null,
    val active: WorkoutPlan? = null,
    val selectedWorkoutId: String? = null,
    val activeLoading: Boolean = false,
    val activeError: String? = null,
)

@HiltViewModel
class PlansViewModel
    @Inject
    constructor(
        private val repository: TrainingRepository,
        private val execution: ExecutionRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(PlansUiState())
        val state = _state.asStateFlow()
        private var listJob: Job? = null
        private var actionJob: Job? = null
        private var activeJob: Job? = null

        fun loadPlans(
            account: String,
            kind: PlanKind,
            search: String = "",
            append: Boolean = false,
        ) {
            if (append && (_state.value.loading || _state.value.plans.size >= _state.value.total)) return
            listJob?.cancel()
            val offset = if (append) _state.value.plans.size else 0
            _state.value =
                _state.value.copy(
                    kind = kind,
                    search = search,
                    loading = true,
                    listError = null,
                    plans = if (append) _state.value.plans else emptyList(),
                    total = if (append) _state.value.total else 0,
                )
            listJob =
                viewModelScope.launch {
                    try {
                        val page = repository.plans(account, kind, search, offset)
                        _state.value = _state.value.copy(plans = _state.value.plans + page.items, total = page.total, loading = false)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        _state.value = _state.value.copy(loading = false, listError = trainingError(error))
                    }
                }
        }

        fun loadActive(account: String, fetchRemote: Boolean = true) {
            activeJob?.cancel()
            _state.value = _state.value.copy(activeLoading = true, activeError = null)
            activeJob =
                viewModelScope.launch {
                    try {
                        showActive(execution.cachedPlan(account))
                        if (fetchRemote) {
                            showActive(execution.refreshPlan(account))
                            execution.refreshDaily(account)
                        }
                        _state.value = _state.value.copy(activeLoading = false)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        _state.value = _state.value.copy(activeLoading = false, activeError = trainingError(error))
                    }
                }
        }

        private fun showActive(active: WorkoutPlan?) {
            val previous = _state.value
            val selected = previous.selectedWorkoutId?.takeIf { id ->
                previous.active?.id == active?.id &&
                    previous.active?.nextWorkoutId == active?.nextWorkoutId &&
                    active?.workouts?.any { it.id == id } == true
            }
            _state.value = previous.copy(active = active, selectedWorkoutId = selected)
        }

        fun selectWorkout(id: String) {
            if (_state.value.active
                    ?.workouts
                    ?.any { it.id == id } == true
            ) {
                _state.value = _state.value.copy(selectedWorkoutId = id)
            }
        }

        fun openPlan(
            account: String,
            id: String,
        ) = action {
            _state.value = _state.value.copy(detail = repository.plan(account, id), draft = null)
        }

        fun newPlan(template: Boolean) {
            if (!_state.value.busy) {
                _state.value =
                    _state.value.copy(detail = null, draft = PlanDraft(template = template), actionError = null)
            }
        }

        fun editPlan() {
            _state.value.detail?.let { _state.value = _state.value.copy(draft = PlanDraft.from(it), actionError = null) }
        }

        fun changeDraft(draft: PlanDraft) {
            if (!_state.value.busy) _state.value = _state.value.copy(draft = draft, actionError = null)
        }

        fun discardDraft() {
            _state.value = _state.value.copy(draft = null, actionError = null)
        }

        fun closeDetail() {
            _state.value = _state.value.copy(detail = null, actionError = null)
        }

        fun save(account: String) =
            action {
                val draft = _state.value.draft ?: return@action
                val saved = repository.savePlan(account, draft.id, draft.template, draft.toWrite())
                if (saved.active) {
                    activeJob?.cancel()
                    execution.invalidatePlan(account)
                }
                _state.value = _state.value.copy(draft = null, detail = saved)
                reloadAfterMutation(account, if (saved.template) PlanKind.Template else PlanKind.Personal)
            }

        fun copy(
            account: String,
            id: String,
            name: String,
        ) = action {
            val copied = repository.copyPlan(account, id, name.trim().ifEmpty { null })
            if (copied.active) {
                activeJob?.cancel()
                execution.invalidatePlan(account)
            }
            _state.value = _state.value.copy(detail = copied)
            reloadAfterMutation(account, PlanKind.Personal)
        }

        fun activate(
            account: String,
            id: String,
        ) = action {
            _state.value = _state.value.copy(detail = repository.activatePlan(account, id))
            activeJob?.cancel()
            execution.invalidatePlan(account)
            reloadAfterMutation(account, PlanKind.Personal)
        }

        fun archive(
            account: String,
            id: String,
        ) = action {
            repository.archivePlan(account, id)
            if (_state.value.active?.id == id || _state.value.detail?.active == true) {
                activeJob?.cancel()
                execution.invalidatePlan(account)
            }
            _state.value = _state.value.copy(detail = null)
            reloadAfterMutation(account, _state.value.kind)
        }

        private fun reloadAfterMutation(
            account: String,
            kind: PlanKind,
        ) {
            loadPlans(account, kind, _state.value.search)
            loadActive(account)
        }

        private fun action(block: suspend () -> Unit) {
            if (actionJob?.isActive == true) return
            _state.value = _state.value.copy(busy = true, actionError = null)
            actionJob =
                viewModelScope.launch {
                    try {
                        block()
                    } catch (
                        error: CancellationException,
                    ) {
                        throw error
                    } catch (
                        error: Exception,
                    ) {
                        _state.value = _state.value.copy(actionError = trainingError(error))
                    } finally {
                        _state.value = _state.value.copy(busy = false)
                    }
                }
        }
    }

data class CatalogUiState(
    val filter: ExerciseFilter = ExerciseFilter(),
    val exercises: List<Exercise> = emptyList(),
    val groups: List<MuscleGroup> = emptyList(),
    val groupOptions: List<MuscleGroup> = emptyList(),
    val groupSearch: String = "",
    val groupInactive: Boolean = false,
    val groupsMode: Boolean = false,
    val total: Int = 0,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val actionError: String? = null,
    val revision: Int = 0,
)

@HiltViewModel
class CatalogViewModel
    @Inject
    constructor(
        private val repository: TrainingRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(CatalogUiState())
        val state = _state.asStateFlow()
        private var listJob: Job? = null
        private var optionsJob: Job? = null
        private var mutationJob: Job? = null

        fun start(
            account: String,
            admin: Boolean,
            category: ExerciseCategory?,
        ) {
            listJob?.cancel()
            optionsJob?.cancel()
            mutationJob?.cancel()
            _state.value = CatalogUiState(filter = ExerciseFilter(category = category), loading = true)
            loadOptions(account, admin)
            loadExercises(account, _state.value.filter)
        }

        fun loadOptions(
            account: String,
            admin: Boolean,
        ) {
            optionsJob?.cancel()
            optionsJob =
                viewModelScope.launch {
                    try {
                        _state.value = _state.value.copy(groupOptions = repository.allGroups(account, admin))
                    } catch (
                        error: CancellationException,
                    ) {
                        throw error
                    } catch (error: Exception) {
                        _state.value = _state.value.copy(error = trainingError(error))
                    }
                }
        }

        fun loadExercises(
            account: String,
            filter: ExerciseFilter,
            append: Boolean = false,
        ) {
            if (append && (_state.value.loading || _state.value.exercises.size >= _state.value.total)) return
            listJob?.cancel()
            val offset = if (append) _state.value.exercises.size else 0
            _state.value =
                _state.value.copy(
                    filter = filter,
                    groupsMode = false,
                    loading = true,
                    error = null,
                    exercises = if (append) _state.value.exercises else emptyList(),
                    total = if (append) _state.value.total else 0,
                )
            listJob =
                viewModelScope.launch {
                    try {
                        val page = repository.exercises(account, filter, offset)
                        _state.value =
                            _state.value.copy(exercises = _state.value.exercises + page.items, total = page.total, loading = false)
                    } catch (
                        error: CancellationException,
                    ) {
                        throw error
                    } catch (error: Exception) {
                        _state.value = _state.value.copy(error = trainingError(error), loading = false)
                    }
                }
        }

        fun loadGroups(
            account: String,
            search: String,
            inactive: Boolean,
            append: Boolean = false,
        ) {
            if (append && (_state.value.loading || _state.value.groups.size >= _state.value.total)) return
            listJob?.cancel()
            val offset = if (append) _state.value.groups.size else 0
            _state.value =
                _state.value.copy(
                    groupSearch = search,
                    groupInactive = inactive,
                    groupsMode = true,
                    loading = true,
                    error = null,
                    groups = if (append) _state.value.groups else emptyList(),
                    total = if (append) _state.value.total else 0,
                )
            listJob =
                viewModelScope.launch {
                    try {
                        val page = repository.groups(account, search, inactive, offset)
                        _state.value = _state.value.copy(groups = _state.value.groups + page.items, total = page.total, loading = false)
                    } catch (
                        error: CancellationException,
                    ) {
                        throw error
                    } catch (error: Exception) {
                        _state.value = _state.value.copy(error = trainingError(error), loading = false)
                    }
                }
        }

        fun clearActionError() {
            _state.value = _state.value.copy(actionError = null)
        }

        fun saveGroup(
            account: String,
            id: String?,
            data: MuscleGroupWrite,
        ) = mutate(account) { repository.saveGroup(account, id, data) }

        fun deactivateGroup(
            account: String,
            id: String,
        ) = mutate(account) { repository.deactivateGroup(account, id) }

        fun saveExercise(
            account: String,
            id: String?,
            data: ExerciseWrite,
        ) = mutate(account) { repository.saveExercise(account, id, data) }

        fun deactivateExercise(
            account: String,
            id: String,
        ) = mutate(account) { repository.deactivateExercise(account, id) }

        private fun mutate(
            account: String,
            block: suspend () -> Unit,
        ) {
            if (mutationJob?.isActive == true) return
            _state.value = _state.value.copy(busy = true, actionError = null)
            mutationJob =
                viewModelScope.launch {
                    try {
                        block()
                        _state.value = _state.value.copy(revision = _state.value.revision + 1)
                        loadOptions(account, true)
                        if (_state.value.groupsMode) {
                            loadGroups(account, _state.value.groupSearch, _state.value.groupInactive)
                        } else {
                            loadExercises(account, _state.value.filter)
                        }
                    } catch (
                        error: CancellationException,
                    ) {
                        throw error
                    } catch (
                        error: Exception,
                    ) {
                        _state.value = _state.value.copy(actionError = trainingError(error))
                    } finally {
                        _state.value = _state.value.copy(busy = false)
                    }
                }
        }
    }
