package com.davi.gymapp.training.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.davi.gymapp.R
import com.davi.gymapp.training.data.PlanKind
import com.davi.gymapp.training.data.Workout
import com.davi.gymapp.training.data.WorkoutPlan

@Composable
fun PlansScreen(
    accountId: String,
    managed: Boolean,
    viewModel: PlansViewModel,
    onCatalog: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(accountId, managed) {
        viewModel.loadPlans(accountId, if (managed) PlanKind.Template else state.kind, state.search)
    }
    when {
        state.draft != null ->
            PlanEditorScreen(
                accountId,
                checkNotNull(state.draft),
                state.busy,
                state.actionError,
                viewModel::changeDraft,
                { viewModel.save(accountId) },
                viewModel::discardDraft,
            )
        state.detail != null -> {
            BackHandler(enabled = !state.busy) { viewModel.closeDetail() }
            PlanDetailScreen(
                checkNotNull(state.detail),
                managed,
                state.busy,
                state.actionError,
                viewModel::closeDetail,
                viewModel::editPlan,
                { id, name -> viewModel.copy(accountId, id, name) },
                { viewModel.activate(accountId, it) },
                { viewModel.archive(accountId, it) },
            )
        }
        else ->
            PlanListScreen(
                state,
                managed,
                { kind, search -> viewModel.loadPlans(accountId, kind, search) },
                { viewModel.loadPlans(accountId, state.kind, state.search, true) },
                { viewModel.openPlan(accountId, it) },
                { viewModel.newPlan(managed) },
                onCatalog,
            )
    }
}

@Composable
private fun PlanListScreen(
    state: PlansUiState,
    managed: Boolean,
    onSearch: (PlanKind, String) -> Unit,
    onMore: () -> Unit,
    onDetail: (String) -> Unit,
    onNew: () -> Unit,
    onCatalog: () -> Unit,
) {
    var search by remember(state.kind) { mutableStateOf(state.search) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (managed) "Gerenciar fichas padrão" else stringResource(R.string.plans_title),
                    style = MaterialTheme.typography.headlineLarge,
                )
                if (!managed) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSearch(PlanKind.Personal, search) },
                            enabled = state.kind != PlanKind.Personal,
                        ) { Text("Minhas fichas") }
                        Button(
                            onClick = { onSearch(PlanKind.Template, search) },
                            enabled = state.kind != PlanKind.Template,
                        ) { Text("Fichas padrão") }
                    }
                    TextButton(onClick = onCatalog) { Text("Catálogo de exercícios") }
                }
                TrainingField("Buscar ficha", search, { search = it })
                Button(onClick = { onSearch(state.kind, search) }) { Text("Buscar") }
                if (managed ||
                    state.kind == PlanKind.Personal
                ) {
                    Button(enabled = !state.busy, onClick = onNew) { Text(if (managed) "Nova ficha padrão" else "Nova ficha") }
                }
                TrainingError(state.listError) { onSearch(state.kind, search) }
                TrainingError(state.actionError)
            }
        }
        items(state.plans, key = { it.id }) { plan ->
            OutlinedCard(Modifier.fillMaxWidth().clickable(enabled = !state.busy) { onDetail(plan.id) }) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(plan.name, style = MaterialTheme.typography.titleLarge)
                    plan.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    Text("${plan.workouts.size} treino(s)", style = MaterialTheme.typography.bodySmall)
                    PlanStatus(plan)
                    TextButton(enabled = !state.busy, onClick = { onDetail(plan.id) }) { Text("Ver ficha") }
                }
            }
        }
        item {
            if (state.loading || state.busy) TrainingProgress()
            if (!state.loading &&
                state.listError == null &&
                state.plans.isEmpty()
            ) {
                Text(if (state.kind == PlanKind.Personal) stringResource(R.string.plans_empty) else "Nenhuma ficha padrão.")
            }
            if (state.plans.size < state.total) TextButton(enabled = !state.loading, onClick = onMore) { Text("Mostrar mais") }
        }
    }
}

@Composable
private fun PlanDetailScreen(
    plan: WorkoutPlan,
    managed: Boolean,
    busy: Boolean,
    error: String?,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onCopy: (String, String) -> Unit,
    onActivate: (String) -> Unit,
    onArchive: (String) -> Unit,
) {
    var confirmArchive by remember { mutableStateOf(false) }
    var confirmActivate by remember { mutableStateOf(false) }
    var copyOpen by remember { mutableStateOf(false) }
    var copyName by remember(plan.id) { mutableStateOf(plan.name) }
    val canEdit = if (managed) plan.template else !plan.template
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(enabled = !busy, onClick = onBack) { Text("Voltar às fichas") }
        Text(plan.name, style = MaterialTheme.typography.headlineLarge)
        plan.description?.let { Text(it) }
        PlanStatus(plan)
        TrainingError(error)
        if (busy) TrainingProgress()
        if (canEdit) {
            Button(enabled = !busy, onClick = onEdit) { Text("Editar ficha") }
            if (!plan.template && !plan.active) Button(enabled = !busy, onClick = { confirmActivate = true }) { Text("Ativar ficha") }
            TextButton(enabled = !busy, onClick = { confirmArchive = true }) { Text("Excluir ficha") }
        }
        if (plan.template && !managed) Button(enabled = !busy, onClick = { copyOpen = true }) { Text("Copiar ficha") }
        Text("Treinos", style = MaterialTheme.typography.titleLarge)
        if (plan.workouts.isEmpty()) Text("Nenhum treino planejado.")
        plan.workouts.sortedBy { it.position }.forEach { workout ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { WorkoutSummary(workout) }
            }
        }
    }
    if (confirmArchive) {
        ConfirmTrainingAction(
            "Excluir ficha?",
            "A ficha será arquivada. Seus registros históricos serão preservados.",
            "Excluir",
            {
                confirmArchive = false
                onArchive(plan.id)
            },
            { confirmArchive = false },
        )
    }
    if (confirmActivate) {
        val message =
            if (plan.complete) {
                "Esta ficha passará a ser a sua ficha ativa."
            } else {
                "Esta ficha está incompleta. A execução dependerá de um treino completo e de cardio planejado."
            }
        ConfirmTrainingAction(
            "Ativar ficha?",
            message,
            "Ativar",
            {
                confirmActivate = false
                onActivate(plan.id)
            },
            { confirmActivate = false },
        )
    }
    if (copyOpen) {
        AlertDialog(
            onDismissRequest = { copyOpen = false },
            title = { Text("Copiar ficha padrão") },
            text = { TrainingField("Nome da sua ficha", copyName, { copyName = it }) },
            confirmButton = {
                TextButton(enabled = copyName.isNotBlank() && !busy, onClick = {
                    copyOpen = false
                    onCopy(plan.id, copyName)
                }) { Text("Copiar") }
            },
            dismissButton = { TextButton(onClick = { copyOpen = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
fun WorkoutSummary(workout: Workout) {
    Text(workout.name, style = MaterialTheme.typography.titleLarge)
    if (!workout.complete) Text("Treino incompleto", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    Text(
        "Descanso: ${workout.restSets} s entre séries · ${workout.restExercises} s entre exercícios",
        style = MaterialTheme.typography.bodySmall,
    )
    workout.warmup?.let {
        Text(
            "Aquecimento: ${it.exercise.name} · ${it.durationSeconds?.let { seconds ->
                "$seconds s"
            } ?: "duração pendente"}",
        )
    }
    workout.exercises.sortedBy { it.position }.forEach { planned ->
        Text(planned.exercise.name, style = MaterialTheme.typography.titleSmall)
        Text(
            "${planned.sets?.let { "$it séries" } ?: "Séries pendentes"} · ${planned.minReps} a ${planned.maxReps} repetições",
            style = MaterialTheme.typography.bodySmall,
        )
        if (!planned.exercise.active) Text("Exercício inativo, mantido nesta ficha", style = MaterialTheme.typography.bodySmall)
    }
    workout.cardio?.let {
        Text(
            "Cardio final: ${it.exercise.name} · ${it.durationSeconds?.let { seconds ->
                "$seconds s"
            } ?: "duração pendente"} · ${it.distanceMeters?.let { meters -> "$meters m" } ?: "distância pendente"}",
        )
    }
}
