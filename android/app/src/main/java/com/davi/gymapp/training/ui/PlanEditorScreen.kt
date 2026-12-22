package com.davi.gymapp.training.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.davi.gymapp.training.data.ActivityDraft
import com.davi.gymapp.training.data.ExerciseCategory
import com.davi.gymapp.training.data.ExerciseDraft
import com.davi.gymapp.training.data.PlanDraft
import com.davi.gymapp.training.data.WorkoutDraft
import com.davi.gymapp.training.data.move
import com.davi.gymapp.training.data.replace

private enum class PickerTarget { Strength, Cardio, Warmup }

@Composable
internal fun PlanEditorScreen(
    accountId: String,
    draft: PlanDraft,
    busy: Boolean,
    error: String?,
    onChange: (PlanDraft) -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
) {
    val focus = LocalFocusManager.current
    var workoutIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val index = workoutIndex
    val workout = index?.let { draft.workouts.getOrNull(it) }
    BackHandler(enabled = !busy) {
        if (workout != null) workoutIndex = null else confirmDiscard = true
    }
    if (workout != null) {
        WorkoutEditor(accountId, workout, busy, { updated ->
            onChange(
                draft.copy(workouts = draft.workouts.replace(checkNotNull(index), updated)),
            )
        }, {
            workoutIndex =
                null
        })
    } else {
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (draft.id == null) "Nova ficha" else "Editar ficha", style = MaterialTheme.typography.headlineLarge)
            TrainingField("Nome da ficha", draft.name, { onChange(draft.copy(name = it)) }, enabled = !busy)
            TrainingField("Descrição (opcional)", draft.description, {
                onChange(draft.copy(description = it))
            }, maxLength = 4000, multiline = true, enabled = !busy)
            Text("Treinos", style = MaterialTheme.typography.titleLarge)
            draft.workouts.forEachIndexed { position, item ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(item.name.ifBlank { "Treino sem nome" }, style = MaterialTheme.typography.titleMedium)
                        Text("${item.exercises.size} exercício(s)", style = MaterialTheme.typography.bodySmall)
                        TextButton(enabled = !busy, onClick = { workoutIndex = position }) { Text("Editar treino") }
                        if (!busy) {
                            OrderButtons(
                                position,
                                draft.workouts.size,
                                { to -> onChange(draft.copy(workouts = draft.workouts.move(position, to))) },
                                { onChange(draft.copy(workouts = draft.workouts.filterIndexed { at, _ -> at != position })) },
                            )
                        }
                    }
                }
            }
            Button(enabled = !busy, onClick = {
                onChange(draft.copy(workouts = draft.workouts + WorkoutDraft(name = "Treino ${draft.workouts.size + 1}")))
                workoutIndex = draft.workouts.size
            }) { Text("Adicionar treino") }
            if (draft.workouts.none {
                    it.cardio?.let { activity ->
                        activity.duration.toIntOrNull()?.let { seconds -> seconds > 0 } == true &&
                            activity.distance.toIntOrNull()?.let { meters -> meters > 0 } == true
                    } ==
                        true
                }
            ) {
                Text(
                    "Planeje cardio em pelo menos um treino para liberar a execução da ficha.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            TrainingError(error)
            if (busy) TrainingProgress()
            Button(enabled = !busy, onClick = {
                focus.clearFocus()
                onSave()
            }, modifier = Modifier.fillMaxWidth()) { Text("Salvar ficha") }
            TextButton(enabled = !busy, onClick = { confirmDiscard = true }) { Text("Cancelar edição") }
        }
    }
    if (confirmDiscard) {
        ConfirmTrainingAction("Descartar alterações?", "As alterações desta edição serão descartadas.", "Descartar", {
            confirmDiscard = false
            onDiscard()
        }, { confirmDiscard = false })
    }
}

@Composable
private fun WorkoutEditor(
    accountId: String,
    workout: WorkoutDraft,
    busy: Boolean,
    onChange: (WorkoutDraft) -> Unit,
    onBack: () -> Unit,
) {
    val focus = LocalFocusManager.current
    var picker by remember { mutableStateOf<PickerTarget?>(null) }
    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) { Text("Voltar à ficha") }
        Text("Editar treino", style = MaterialTheme.typography.headlineLarge)
        TrainingField("Nome do treino", workout.name, { onChange(workout.copy(name = it)) }, enabled = !busy)
        TrainingField("Descanso entre séries (s)", workout.restSets, {
            onChange(workout.copy(restSets = it))
        }, numeric = true, maxLength = 3, enabled = !busy)
        TrainingField("Descanso entre exercícios (s)", workout.restExercises, {
            onChange(workout.copy(restExercises = it))
        }, numeric = true, maxLength = 3, enabled = !busy)
        Text("Aquecimento (opcional)", style = MaterialTheme.typography.titleLarge)
        workout.warmup?.let { warmup ->
            ActivityFields(warmup, false, { onChange(workout.copy(warmup = it)) }, { onChange(workout.copy(warmup = null)) }, {
                picker =
                    PickerTarget.Warmup
            })
        } ?: TextButton(onClick = { picker = PickerTarget.Warmup }) { Text("Selecionar aquecimento") }
        Text("Exercícios de musculação", style = MaterialTheme.typography.titleLarge)
        workout.exercises.forEachIndexed { index, planned ->
            fun update(item: ExerciseDraft) = onChange(workout.copy(exercises = workout.exercises.replace(index, item)))
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(planned.exercise.name, style = MaterialTheme.typography.titleMedium)
                    if (!planned.exercise.active) Text("Exercício inativo, mantido neste treino", color = MaterialTheme.colorScheme.error)
                    TrainingField("Séries", planned.sets, { update(planned.copy(sets = it)) }, numeric = true, maxLength = 10)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TrainingField("Rep. mínimas", planned.minReps, {
                            update(planned.copy(minReps = it))
                        }, modifier = Modifier.weight(1f), numeric = true, maxLength = 10)
                        TrainingField("Rep. máximas", planned.maxReps, {
                            update(planned.copy(maxReps = it))
                        }, modifier = Modifier.weight(1f), numeric = true, maxLength = 10)
                    }
                    OrderButtons(
                        index,
                        workout.exercises.size,
                        { to -> onChange(workout.copy(exercises = workout.exercises.move(index, to))) },
                        { onChange(workout.copy(exercises = workout.exercises.filterIndexed { at, _ -> at != index })) },
                    )
                }
            }
        }
        Button(onClick = { picker = PickerTarget.Strength }) { Text("Adicionar exercício") }
        Text("Cardio final", style = MaterialTheme.typography.titleLarge)
        workout.cardio?.let { cardio ->
            ActivityFields(cardio, true, { onChange(workout.copy(cardio = it)) }, { onChange(workout.copy(cardio = null)) }, {
                picker =
                    PickerTarget.Cardio
            })
        } ?: TextButton(onClick = { picker = PickerTarget.Cardio }) { Text("Selecionar cardio") }
        Button(onClick = {
            focus.clearFocus()
            onBack()
        }, modifier = Modifier.fillMaxWidth()) { Text("Concluir edição do treino") }
    }
    picker?.let { target ->
        ExercisePicker(accountId, if (target == PickerTarget.Strength) ExerciseCategory.Strength else ExerciseCategory.Cardio, { exercise ->
            onChange(
                when (target) {
                    PickerTarget.Strength -> workout.copy(exercises = workout.exercises + ExerciseDraft(exercise))
                    PickerTarget.Cardio -> workout.copy(cardio = workout.cardio?.copy(exercise = exercise) ?: ActivityDraft(exercise))
                    PickerTarget.Warmup -> workout.copy(warmup = workout.warmup?.copy(exercise = exercise) ?: ActivityDraft(exercise))
                },
            )
            picker = null
        }, { picker = null })
    }
}

@Composable
private fun ActivityFields(
    activity: ActivityDraft,
    cardio: Boolean,
    onChange: (ActivityDraft) -> Unit,
    onRemove: () -> Unit,
    onReplace: () -> Unit,
) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(activity.exercise.name, style = MaterialTheme.typography.titleMedium)
            TrainingField(if (cardio) "Duração (segundos)" else "Duração (segundos, até 600)", activity.duration, {
                onChange(activity.copy(duration = it))
            }, numeric = true, maxLength = 10)
            if (cardio) {
                TrainingField("Distância (metros)", activity.distance, {
                    onChange(activity.copy(distance = it))
                }, numeric = true, maxLength = 10)
            }
            Row {
                TextButton(onClick = onReplace) { Text("Trocar exercício") }
                TextButton(onClick = onRemove) { Text("Remover") }
            }
        }
    }
}
