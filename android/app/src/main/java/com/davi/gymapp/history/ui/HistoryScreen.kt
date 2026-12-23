package com.davi.gymapp.history.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.davi.gymapp.execution.data.ProofKind
import com.davi.gymapp.execution.data.AdministrativeDecision
import com.davi.gymapp.execution.data.ValidationStatus
import com.davi.gymapp.execution.ui.loadModeLabel
import com.davi.gymapp.history.data.BodyMeasurement
import com.davi.gymapp.history.data.ExerciseHistoryEntry
import com.davi.gymapp.history.data.HistoryProof
import com.davi.gymapp.history.data.SessionDetail
import com.davi.gymapp.history.data.SessionSummary
import com.davi.gymapp.training.ui.TrainingError
import com.davi.gymapp.training.ui.TrainingProgress
import java.time.Instant
import java.time.ZoneId

@Composable
fun HistoryScreen(account: String, viewModel: HistoryViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(account) {
        viewModel.bind(account)
        viewModel.openTab(viewModel.state.value.tab)
    }
    if (state.account != account) { TrainingProgress(); return }
    if (state.selectedSession != null) {
        BackHandler { viewModel.closeSession() }
        DetailScreen(state, viewModel)
        return
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Histórico", style = MaterialTheme.typography.headlineLarge)
        TabRow(selectedTabIndex = state.tab.ordinal) {
            HistoryTab.entries.forEach { tab -> Tab(selected = state.tab == tab, onClick = { viewModel.openTab(tab) }, text = { Text(tab.title) }) }
        }
        when (state.tab) {
            HistoryTab.Workouts -> WorkoutsTab(state, viewModel)
            HistoryTab.Exercises -> ExerciseTab(state, viewModel)
            HistoryTab.Body -> BodyTab(state, viewModel)
        }
    }
}

@Composable
private fun WorkoutsTab(state: HistoryUiState, viewModel: HistoryViewModel) {
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PeriodControls(state.period, viewModel::setPeriod) }
        item { TextButton(onClick = { viewModel.loadSessions() }) { Text("Atualizar") } }
        items(state.sessions, key = { it.id }) { session -> SessionCard(session) { viewModel.openSession(session.id) } }
        if (state.sessions.isEmpty() && state.sessionPage.attempted && state.sessionPage.error == null && !state.sessionPage.loading) {
            item { Text("Nenhum treino registrado nesse período.") }
        }
        item { PageFooter(state.sessionPage, { viewModel.loadSessions() }, { viewModel.loadSessions(true) }) }
    }
}

@Composable
private fun SessionCard(summary: SessionSummary, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(formatDate(summary.trainingDate), style = MaterialTheme.typography.labelLarge)
            Text(summary.workoutName, style = MaterialTheme.typography.titleLarge)
            Text(summary.planName, style = MaterialTheme.typography.bodyMedium)
            Text("Musculação: ${formatNumber(summary.strengthPercent)}% concluída")
            if (summary.cardioSeconds != null) Text("Cardio: ${elapsed(summary.cardioSeconds)} • ${summary.cardioMeters ?: 0} m")
            Text(summary.validation.label(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            if (summary.administrativeActions.isNotEmpty()) Text("Intervenções administrativas: ${summary.administrativeActions.size}")
            if (summary.localPending) Text("Sincronização pendente", style = MaterialTheme.typography.bodySmall)
            else if (!summary.syncComplete) Text("Processamento pendente", style = MaterialTheme.typography.bodySmall)
            summary.syncError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun DetailScreen(state: HistoryUiState, viewModel: HistoryViewModel) {
    val detail = state.detail
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = viewModel::closeSession) { Text("Voltar ao histórico") } }
        if (state.detailLoading) item { TrainingProgress() }
        item { TrainingError(state.detailError) { state.selectedSession?.let(viewModel::openSession) } }
        if (detail != null) {
            item { SessionHeader(detail) }
            items(detail.exercises.sortedBy { it.position }, key = { it.plannedExerciseId }) { result ->
                val planned = detail.workout.exercises.find { it.id == result.plannedExerciseId }
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(planned?.exercise?.name ?: "Exercício", style = MaterialTheme.typography.titleMedium)
                        Text("${result.sets.size}/${result.plannedSets} séries • ${if (result.complete) "Concluído" else "Incompleto"}")
                        planned?.let { Text("Planejamento: ${it.minReps}–${it.maxReps} repetições", style = MaterialTheme.typography.bodySmall) }
                        result.sets.sortedBy { it.position }.forEachIndexed { index, set ->
                            val load = "${formatDecimal(set.weightKg)} kg ${loadModeLabel(set.weightPerSide)}"
                            Text("Série ${index + 1}${if (index >= result.plannedSets) " (extra)" else ""} • ${set.repetitions} reps • $load")
                        }
                        detail.proofs.find { it.kind == ProofKind.Exercise && it.plannedExerciseId == result.plannedExerciseId }?.let {
                            Text("Foto: ${proofLabel(detail, it)}", style = MaterialTheme.typography.labelLarge)
                            it.reason?.takeIf(String::isNotBlank)?.let { reason -> Text(reason, style = MaterialTheme.typography.bodySmall) }
                        }
                        if (planned != null && result.sets.isNotEmpty()) TextButton(onClick = { viewModel.selectExercise(result.exerciseId, planned.exercise.name) }) { Text("Ver evolução do exercício") }
                    }
                }
            }
            item {
                detail.warmupSeconds?.let { Text("Aquecimento: ${detail.workout.warmup?.exercise?.name.orEmpty()} • ${elapsed(it)}${detail.warmupMeters?.let { m -> " • $m m" }.orEmpty()}") }
                detail.summary.cardioSeconds?.let { seconds ->
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Cardio final: ${detail.workout.cardio?.exercise?.name.orEmpty()}", style = MaterialTheme.typography.titleMedium)
                            Text("${elapsed(seconds)} • ${detail.summary.cardioMeters ?: 0} m")
                            detail.workout.cardio?.let { planned -> Text("Meta: ${elapsed(planned.durationSeconds ?: 0)} • ${planned.distanceMeters ?: 0} m", style = MaterialTheme.typography.bodySmall) }
                            detail.proofs.find { it.kind == ProofKind.Cardio }?.let { proof ->
                                Text("Foto: ${proofLabel(detail, proof)}")
                                proof.reason?.takeIf(String::isNotBlank)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
            }
            detail.proofs.find { it.kind == ProofKind.Gym }?.let { proof ->
                item {
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text("Foto da academia", style = MaterialTheme.typography.titleMedium)
                            Text(proofLabel(detail, proof))
                            proof.reason?.takeIf(String::isNotBlank)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
        }
    }
}

private fun proofLabel(detail: SessionDetail, proof: HistoryProof): String {
    val waived = detail.summary.administrativeActions.any {
        it.kind == proof.kind.name.lowercase() && it.plannedExerciseId == proof.plannedExerciseId && it.decision == AdministrativeDecision.Waived
    }
    return if (waived && proof.status == ValidationStatus.Pending) "Análise dispensada" else proof.status.label()
}

@Composable
private fun SessionHeader(detail: SessionDetail) {
    val summary = detail.summary
    val zone = ZoneId.of(summary.timezone)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(summary.workoutName, style = MaterialTheme.typography.headlineLarge)
        Text(summary.planName, style = MaterialTheme.typography.titleMedium)
        Text("Dia de treino: ${formatDate(summary.trainingDate)}")
        Text("Início: ${formatInstant(summary.startedAt, zone)}")
        Text("Término: ${formatInstant(summary.finishedAt, zone)}")
        Text("Musculação: ${formatNumber(summary.strengthPercent)}%")
        summary.cardioPercent?.let { Text("Cardio: ${formatNumber(it)}%") }
        Text(summary.validation.label(), color = MaterialTheme.colorScheme.primary)
        summary.administrativeActions.forEach { action ->
            val target = when (action.kind) {
                "exercise" -> detail.workout.exercises.find { it.id == action.plannedExerciseId }?.exercise?.name ?: "Exercício"
                "cardio" -> "Foto do cardio"
                "gym" -> "Foto da academia"
                "strength_goal" -> "Meta de musculação"
                "cardio_goal" -> "Meta de cardio"
                else -> action.kind
            }
            Text("$target • ${action.decision.label}")
            Text("${formatInstant(action.decidedAt, zone)} • Conta proprietária", style = MaterialTheme.typography.bodySmall)
            action.reason?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        if (summary.localPending || !summary.syncComplete) Text("Sincronização pendente", style = MaterialTheme.typography.bodySmall)
        summary.syncError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun ExerciseTab(state: HistoryUiState, viewModel: HistoryViewModel) {
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.exerciseId == null) {
            item {
                Text("Selecione um exercício de musculação", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = state.search, onValueChange = viewModel::searchExercises, modifier = Modifier.fillMaxWidth(), label = { Text("Buscar exercício") }, singleLine = true)
            }
            val pendingExercises = state.pending.flatMap { session -> session.workout.exercises.filter { session.sets[it.id].orEmpty().isNotEmpty() }.map { it.exercise } }
                .filter { it.name.contains(state.search, ignoreCase = true) }
            val exercises = (pendingExercises + state.catalog.items).distinctBy { it.id }
            items(exercises, key = { it.id }) { exercise ->
                OutlinedCard(onClick = { viewModel.selectExercise(exercise.id, exercise.name) }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) { Text(exercise.name, style = MaterialTheme.typography.titleMedium); Text(exercise.primary.name) }
                }
            }
            if (exercises.isEmpty() && state.catalog.attempted && state.catalog.error == null) item { Text("Nenhum exercício encontrado.") }
            item { PageFooter(state.catalog, { viewModel.loadCatalog() }, { viewModel.loadCatalog(true) }) }
        } else {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(state.exerciseName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = viewModel::changeExercise) { Text("Trocar") }
                }
                PeriodControls(state.period, viewModel::setPeriod)
                TextButton(onClick = { viewModel.loadExercise() }) { Text("Atualizar") }
            }
            val entries = state.exerciseEntries
            fun points(value: (ExerciseHistoryEntry) -> Double) = entries.map {
                TrendPoint(Instant.parse(it.startedAt).toEpochMilli(), it.trainingDate, value(it))
            }
            if (entries.isNotEmpty()) {
                val loadModes = listOf<Pair<String, (ExerciseHistoryEntry) -> String?>>(
                    "Carga máxima total" to { it.maxTotalWeightKg },
                    "Carga máxima por lado" to { it.maxPerSideWeightKg },
                    "Carga máxima (modalidade desconhecida)" to { it.unknownWeightKg },
                )
                loadModes.forEach { (title, value) ->
                    val values = entries.mapNotNull { entry ->
                        value(entry)?.toDoubleOrNull()?.let { TrendPoint(Instant.parse(entry.startedAt).toEpochMilli(), entry.trainingDate, it) }
                    }
                    if (values.isNotEmpty()) item { TrendChart(title, "kg", values) }
                }
                item { TrendChart("Séries realizadas", "séries", points { it.setCount.toDouble() }) }
                item { TrendChart("Total de repetições", "reps", points { it.totalRepetitions.toDouble() }) }
            } else if (state.exercisePage.attempted && state.exercisePage.error == null && !state.exercisePage.loading) item { Text("Sem registros no período.") }
            items(entries, key = { it.sessionId }) { entry ->
                OutlinedCard(onClick = { viewModel.openSession(entry.sessionId) }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(formatDate(entry.trainingDate), style = MaterialTheme.typography.titleMedium)
                        entry.maxTotalWeightKg?.let { Text("${formatDecimal(it)} kg total") }
                        entry.maxPerSideWeightKg?.let { Text("${formatDecimal(it)} kg por lado") }
                        entry.unknownWeightKg?.let { Text("${formatDecimal(it)} kg (modalidade desconhecida)") }
                        Text("${entry.setCount} séries • ${entry.totalRepetitions} repetições")
                        Text(entry.validation.label(), style = MaterialTheme.typography.bodySmall)
                        if (entry.localPending) Text("Sincronização pendente", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item { PageFooter(state.exercisePage, { viewModel.loadExercise() }, { viewModel.loadExercise(true) }) }
        }
    }
}

@Composable
private fun BodyTab(state: HistoryUiState, viewModel: HistoryViewModel) {
    val records = state.measurementPage.items
    fun points(value: (BodyMeasurement) -> String?) = records.mapNotNull { record ->
        value(record)?.toDoubleOrNull()?.let { measurement ->
            val instant = Instant.parse(record.measuredAt)
            TrendPoint(instant.toEpochMilli(), instant.atZone(ZoneId.systemDefault()).toLocalDate().toString(), measurement)
        }
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Evolução corporal", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { viewModel.loadMeasurements() }) { Text("Atualizar") }
        }
        item { TrendChart("Peso corporal", "kg", points { it.weightKg }) }
        item { TrendChart("Altura", "cm", points { it.heightCm }) }
        item { Text("Registros corporais", style = MaterialTheme.typography.titleLarge) }
        items(records, key = { it.id }) { record ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(formatInstant(record.measuredAt), style = MaterialTheme.typography.titleMedium)
                    record.weightKg?.let { Text("Peso: ${formatDecimal(it)} kg") }
                    record.heightCm?.let { Text("Altura: ${formatDecimal(it)} cm") }
                }
            }
        }
        if (records.isEmpty() && state.measurementPage.attempted && state.measurementPage.error == null) item { Text("Registre suas medidas no Perfil.") }
        item { PageFooter(state.measurementPage, { viewModel.loadMeasurements() }, { viewModel.loadMeasurements(true) }) }
    }
}
