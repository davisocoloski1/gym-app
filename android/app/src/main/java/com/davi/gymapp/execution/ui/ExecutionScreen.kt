package com.davi.gymapp.execution.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.davi.gymapp.execution.data.RecordedActivity
import com.davi.gymapp.execution.data.AdministrativeDecision
import com.davi.gymapp.execution.data.RecordedSet
import com.davi.gymapp.execution.data.RestKind
import com.davi.gymapp.execution.data.ProofKind
import com.davi.gymapp.execution.data.PhotoProof
import com.davi.gymapp.execution.data.ValidationStatus
import com.davi.gymapp.execution.data.MAX_PHOTO_CAPTURES
import com.davi.gymapp.execution.data.WorkoutSession
import com.davi.gymapp.execution.data.WorkoutNotificationRequest
import com.davi.gymapp.execution.data.notificationTarget
import com.davi.gymapp.training.data.EquipmentType
import com.davi.gymapp.training.data.PlannedExercise
import com.davi.gymapp.training.ui.TrainingError
import com.davi.gymapp.training.ui.TrainingProgress
import java.util.Locale

@Composable
fun ExecutionScreen(
    accountId: String,
    state: ExecutionUiState,
    now: Long,
    exactAvailable: Boolean,
    viewModel: ExecutionViewModel,
    onBack: () -> Unit,
    reauthenticationRequired: Boolean = false,
    notificationRequest: WorkoutNotificationRequest? = null,
    onNotificationRequestConsumed: () -> Unit = {},
) {
    val screenModifier = if (reauthenticationRequired) Modifier.fillMaxSize().safeDrawingPadding() else Modifier.fillMaxSize()
    val session = state.overview.active
    if (session == null) {
        Column(screenModifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!state.loaded || state.busy) TrainingProgress() else Text("Nenhum treino em andamento.")
            TrainingError(state.error)
            TextButton(onClick = onBack) { Text(if (reauthenticationRequired) "Entrar novamente" else "Voltar ao início") }
        }
        return
    }

    var confirmCancel by remember(session.id) { mutableStateOf(false) }
    var showProofs by remember(session.id) { mutableStateOf(false) }
    var cameraKind by rememberSaveable(session.id) { mutableStateOf<ProofKind?>(null) }
    var cameraExercise by rememberSaveable(session.id) { mutableStateOf<String?>(null) }
    var restSettings by remember(session.id) { mutableStateOf<RestKind?>(null) }
    var administrativeTarget by remember(session.id) { mutableStateOf<Pair<ProofKind, String?>?>(null) }
    var completionDialog by remember(session.id) { mutableStateOf<Boolean?>(null) }
    var directExercise by rememberSaveable(session.id) { mutableStateOf<String?>(null) }
    var directActivity by rememberSaveable(session.id) { mutableStateOf<Boolean?>(null) }
    val canAdminister = state.overview.canAdminister
    val enabled = !state.busy
    val waitingForAnalysis = session.canFinish && state.networkAvailable && !reauthenticationRequired && session.awaitingInitialAnalysis
    fun openCamera(kind: ProofKind, id: String?) {
        viewModel.clearError()
        cameraExercise = id
        cameraKind = kind
    }
    LaunchedEffect(notificationRequest, state.busy) {
        val request = notificationRequest ?: return@LaunchedEffect
        if (state.busy) return@LaunchedEffect
        if (request.matchesTarget(session) && session.rest?.let { !it.finished && it.remainingAt(now) > 0 } != true) {
            when (request.action) {
                "set" -> directExercise = request.exerciseId
                "warmup" -> directActivity = true
                "cardio" -> directActivity = false
                "photo" -> session.notificationTarget().proofKind?.let { openCamera(it, request.exerciseId) }
            }
        }
        onNotificationRequestConsumed()
    }
    directExercise?.let { id ->
        session.workout.exercises.firstOrNull { it.id == id }?.let { planned ->
            RecordedSetDialog(planned, session.sets[id].orEmpty(), null,
                onSave = { directExercise = null; viewModel.recordSet(accountId, id, null, it) },
                onRemove = null,
                onDismiss = { directExercise = null },
            )
        }
    }
    directActivity?.let { warmup ->
        ActivityDialog(if (warmup) session.warmup else session.cardio, warmup,
            onSave = { directActivity = null; viewModel.recordActivity(accountId, warmup, it) },
            onDismiss = { directActivity = null },
        )
    }
    Column(screenModifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(session.workout.name, style = MaterialTheme.typography.headlineSmall)
                Text(session.plan.name, style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = onBack) { Text(if (reauthenticationRequired) "Entrar" else "Início") }
        }
        if (reauthenticationRequired) {
            Text("Sua sessão expirou. Você pode continuar este treino e entrar novamente depois.", style = MaterialTheme.typography.bodyMedium)
        }
        val total = session.workout.exercises.size
        LinearProgressIndicator(
            progress = { if (total == 0) 0f else session.completedExercises.toFloat() / total },
            modifier = Modifier.fillMaxWidth(),
        )
        Text("${session.completedExercises}/$total exercícios • mínimo ${session.requiredExercises}", style = MaterialTheme.typography.bodyMedium)
        if (canAdminister) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = session.administrativeMode, onCheckedChange = { viewModel.setAdministrativeMode(accountId, it) }, enabled = enabled)
                Text("Treino sem validação fotográfica")
            }
        }
        TrainingError(state.error)
        session.rest?.let {
            RestCard(
                session = session,
                now = now,
                enabled = enabled,
                onPause = { viewModel.pauseRest(accountId) },
                onResume = { viewModel.resumeRest(accountId) },
                onRestart = { viewModel.restartRest(accountId) },
                onSkip = { viewModel.skipRest(accountId) },
            )
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                RestSettingsCard(session, exactAvailable, enabled) { restSettings = it }
            }
            session.workout.warmup?.let { planned ->
                item {
                    ActivityCard(
                        title = "Aquecimento • ${planned.exercise.name}",
                        target = "${durationLabel(planned.durationSeconds ?: 0)} planejados • até 10 min",
                        actual = session.warmup,
                        warmup = true,
                        enabled = enabled && (session.warmup != null || (!session.hasStrengthResults && session.cardio == null)),
                        onSave = { viewModel.recordActivity(accountId, true, it) },
                    )
                }
            }
            items(session.workout.exercises.sortedBy { it.position }, key = { it.id }) { planned ->
                ExerciseCard(
                    planned = planned,
                    sets = session.sets[planned.id].orEmpty(),
                    complete = session.isExerciseComplete(planned.id),
                    enabled = enabled,
                    canAdd = session.cardio == null,
                    onSave = { index, value -> viewModel.recordSet(accountId, planned.id, index, value) },
                    onRemove = { index -> viewModel.removeSet(accountId, planned.id, index) },
                    proofContent = {
                        ProofStatus(session, ProofKind.Exercise, planned.id, enabled,
                            onCapture = { openCamera(ProofKind.Exercise, planned.id) },
                            onRetry = { viewModel.retrySync(accountId) },
                            onAdmin = if (canAdminister) ({ administrativeTarget = ProofKind.Exercise to planned.id }) else null)
                    },
                )
            }
            session.workout.cardio?.let { planned ->
                item {
                    ActivityCard(
                        title = "Cardio final • ${planned.exercise.name}",
                        target = "Meta: ${durationLabel(planned.durationSeconds ?: 0)} e ${planned.distanceMeters ?: 0} m",
                        actual = session.cardio,
                        warmup = false,
                        enabled = enabled && (session.strengthGoalAccepted || session.cardio != null || canAdminister),
                        onSave = { viewModel.recordActivity(accountId, false, it) },
                    )
                    Text(
                        if (session.cardioComplete) "Meta de cardio atingida" else "Meta de cardio pendente",
                        color = if (session.cardioComplete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (session.cardioGoalAccepted || canAdminister) {
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp)) {
                                ProofStatus(session, ProofKind.Cardio, null, enabled,
                                    onCapture = { openCamera(ProofKind.Cardio, null) }, onRetry = { viewModel.retrySync(accountId) },
                                    onAdmin = if (canAdminister) ({ administrativeTarget = ProofKind.Cardio to null }) else null)
                            }
                        }
                    }
                }
            }
            item {
                if (session.selectedPhoto(ProofKind.Gym, null) != null || canAdminister) {
                    ProofStatus(session, ProofKind.Gym, null, enabled,
                        onCapture = { openCamera(ProofKind.Gym, null) }, onRetry = { viewModel.retrySync(accountId) },
                        onAdmin = if (canAdminister) ({ administrativeTarget = ProofKind.Gym to null }) else null)
                }
                Button(
                    onClick = {
                        when {
                            session.canFinish -> viewModel.finish(accountId, onBack)
                            session.canCapture(ProofKind.Gym, null) -> openCamera(ProofKind.Gym, null)
                            else -> showProofs = true
                        }
                    },
                    enabled = enabled && session.physicalComplete && !waitingForAnalysis,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (waitingForAnalysis) "Aguardando análise…" else "Finalizar treino") }
                if (canAdminister) {
                    OutlinedButton(onClick = { completionDialog = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                        Text("Finalizar sem validação")
                    }
                    if (!session.strengthComplete || !session.cardioComplete) {
                        TextButton(onClick = { completionDialog = false }, enabled = enabled) { Text("Ajustar exceções das metas") }
                    }
                }
                if (!session.physicalComplete) {
                    Text("Atinja o mínimo de musculação e a meta de cardio planejada para finalizar.", style = MaterialTheme.typography.bodySmall)
                } else if (!session.proofsComplete) {
                    Text("Conclua as comprovações dos exercícios, do cardio e da academia.", style = MaterialTheme.typography.bodySmall)
                }
                if (session.canCancel) {
                    TextButton(onClick = { confirmCancel = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                        Text("Cancelar treino", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
    administrativeTarget?.let { (kind, id) ->
        AdministrativeProofDialog(session, kind, id, onDismiss = { administrativeTarget = null }) { decision, reason ->
            administrativeTarget = null
            viewModel.decideProof(accountId, kind, id, decision, reason)
        }
    }
    completionDialog?.let { waive ->
        AdministrativeCompletionDialog(session, waive, onDismiss = { completionDialog = null }) { strength, cardio, reason ->
            completionDialog = null
            viewModel.completionExceptions(accountId, strength, cardio, waive, reason, onBack)
        }
    }
    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("Cancelar treino?") },
            text = { Text("Os registros desta sessão serão descartados e o treino não contará como concluído.") },
            confirmButton = {
                TextButton(onClick = { confirmCancel = false; viewModel.cancel(accountId, onBack) }) { Text("Descartar treino") }
            },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Continuar treino") } },
        )
    }
    if (showProofs) {
        AlertDialog(
            onDismissRequest = { showProofs = false },
            title = { Text("Comprovação fotográfica") },
            text = {
                Text("Faltam: " + session.requiredProofs.filterNot { (kind, id) -> session.proofAccepted(kind, id) }.joinToString(", ") { (kind, id) ->
                    when (kind) {
                        ProofKind.Exercise -> session.workout.exercises.first { it.id == id }.exercise.name
                        ProofKind.Cardio -> "cardio final"
                        ProofKind.Gym -> "foto geral da academia"
                    }
                })
            },
            confirmButton = { TextButton(onClick = { showProofs = false }) { Text("Continuar") } },
        )
    }
    restSettings?.let { kind ->
        RestDurationDialog(
            kind,
            if (kind == RestKind.Sets) session.restSetsSeconds else session.restExercisesSeconds,
            onSave = { seconds -> restSettings = null; viewModel.configureRest(accountId, kind, seconds) },
            onDismiss = { restSettings = null },
        )
    }
    cameraKind?.let { kind ->
        val exercise = session.workout.exercises.firstOrNull { it.id == cameraExercise }?.exercise
        val title = when (kind) {
            ProofKind.Exercise -> exercise?.name ?: "Foto do exercício"
            ProofKind.Cardio -> "Foto do cardio final"
            ProofKind.Gym -> "Foto geral da academia"
        }
        val instruction = when {
            kind == ProofKind.Gym -> "Enquadre o interior da academia."
            exercise?.equipmentType == EquipmentType.FreeWeight -> "Fotografe os pesos usados. A foto de dois halteres é aceita."
            else -> "Enquadre o aparelho utilizado."
        }
        ProofCamera(session.id, title, instruction, viewModel.photoFiles, state.busy, state.error,
            onConfirm = { id, at ->
                viewModel.confirmPhoto(accountId, session.id, PhotoProof(id, kind, cameraExercise, at)) {
                    cameraKind = null
                    cameraExercise = null
                }
            },
            onDismiss = { cameraKind = null; cameraExercise = null; viewModel.clearError() },
        )
    }
}

@Composable
private fun ExerciseCard(
    planned: PlannedExercise,
    sets: List<RecordedSet>,
    complete: Boolean,
    enabled: Boolean,
    canAdd: Boolean,
    onSave: (Int?, RecordedSet) -> Unit,
    onRemove: (Int) -> Unit,
    proofContent: @Composable () -> Unit,
) {
    var editing by remember { mutableStateOf<Int?>(null) }
    var dialog by remember { mutableStateOf(false) }
    val plannedSets = planned.sets ?: 0
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(planned.exercise.name, style = MaterialTheme.typography.titleMedium)
            Text("${sets.size}/$plannedSets séries • ${planned.minReps}–${planned.maxReps} repetições planejadas")
            if (complete) Text("Exercício concluído", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            sets.forEachIndexed { index, set ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val load = "${set.weightKg.replace('.', ',')} kg ${loadModeLabel(set.weightPerSide)}"
                    Text("${index + 1}${if (index >= plannedSets) " (extra)" else ""} • ${set.repetitions} reps • $load",
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = { editing = index; dialog = true }, enabled = enabled) { Text("Editar") }
                }
            }
            OutlinedButton(onClick = { editing = null; dialog = true }, enabled = enabled && canAdd, modifier = Modifier.fillMaxWidth()) {
                Text(if (complete) "Adicionar série extra" else "Registrar série ${sets.size + 1}")
            }
            if (complete) proofContent()
        }
    }
    if (dialog) {
        RecordedSetDialog(planned, sets, editing,
            onSave = { value -> dialog = false; onSave(editing, value) },
            onRemove = editing?.let { index -> { dialog = false; onRemove(index) } },
            onDismiss = { dialog = false },
        )
    }
}

@Composable
private fun RecordedSetDialog(
    planned: PlannedExercise,
    sets: List<RecordedSet>,
    index: Int?,
    onSave: (RecordedSet) -> Unit,
    onRemove: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val initial = index?.let { sets.getOrNull(it) } ?: sets.lastOrNull()
    SetDialog(
        initialReps = initial?.repetitions?.toString() ?: planned.minReps.toString(),
        initialWeight = initial?.weightKg?.replace('.', ',') ?: if (planned.exercise.equipmentType == EquipmentType.Bodyweight) "0" else "",
        initialPerSide = if (index != null) initial?.weightPerSide else initial?.weightPerSide ?: false,
        editing = index != null,
        onSave = onSave,
        onRemove = onRemove,
        onDismiss = onDismiss,
    )
}

@Composable
private fun ProofStatus(
    session: WorkoutSession,
    kind: ProofKind,
    exerciseId: String?,
    enabled: Boolean,
    onCapture: () -> Unit,
    onRetry: () -> Unit,
    onAdmin: (() -> Unit)? = null,
) {
    val photo = session.selectedPhoto(kind, exerciseId)
    val attempts = session.photoCount(kind, exerciseId)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(if (kind == ProofKind.Gym) "Foto da academia" else "Comprovação fotográfica", style = MaterialTheme.typography.labelLarge)
        val status = when (photo?.status) {
            null -> if (session.administrativeMode || session.intervention(kind, exerciseId) != null) "Sem captura" else "Foto obrigatória"
            ValidationStatus.Pending -> if (photo.blocked) "Falha no envio da foto" else "Validação pendente"
            ValidationStatus.Approved -> "Foto aprovada"
            ValidationStatus.Inconclusive -> "Validação inconclusiva"
            ValidationStatus.Rejected -> "Foto reprovada"
            ValidationStatus.Administrative -> "Intervenção administrativa"
        }
        Text("$status • $attempts/$MAX_PHOTO_CAPTURES capturas", style = MaterialTheme.typography.bodyMedium,
            color = if (photo?.status == ValidationStatus.Approved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        (photo?.error ?: photo?.reason)?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        session.intervention(kind, exerciseId)?.let { Text(it.decision.label, color = MaterialTheme.colorScheme.primary) }
        if (session.administrativeMode) Text("Comprovação dispensada no modo administrativo", style = MaterialTheme.typography.bodySmall)
        if (onAdmin != null && !session.administrativeMode) TextButton(onClick = onAdmin, enabled = enabled) { Text("Intervenção administrativa") }
        if (session.canCapture(kind, exerciseId)) {
            Button(onClick = onCapture, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text(if (attempts == 0) "Fotografar" else "Capturar nova foto") }
        } else if (photo?.status == ValidationStatus.Pending && photo.error != null && session.needsAnalysis(photo.proof)) {
            TextButton(onClick = onRetry, enabled = enabled) { Text("Tentar envio novamente") }
        } else if (attempts >= MAX_PHOTO_CAPTURES && photo?.status != ValidationStatus.Approved && photo?.status != ValidationStatus.Pending) {
            Text("Limite de capturas atingido. O resultado será mantido.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun AdministrativeProofDialog(session: WorkoutSession, kind: ProofKind, id: String?, onDismiss: () -> Unit, onDecision: (AdministrativeDecision?, String?) -> Unit) {
    val current = session.intervention(kind, id)
    var reason by remember { mutableStateOf(current?.reason.orEmpty()) }
    val result = session.selectedPhoto(kind, id)?.status
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Intervenção na comprovação") },
        text = {
            Column {
                OutlinedTextField(reason, { if (it.length <= 300) reason = it }, label = { Text("Motivo (opcional)") })
                TextButton(onClick = { onDecision(AdministrativeDecision.Waived, reason) }) { Text("Dispensar comprovação") }
                if (result in setOf(ValidationStatus.Rejected, ValidationStatus.Inconclusive)) {
                    TextButton(onClick = { onDecision(AdministrativeDecision.AcceptResult, reason) }) { Text("Prosseguir com resultado da IA") }
                    TextButton(onClick = { onDecision(AdministrativeDecision.ManualApproval, reason) }) { Text("Aprovar manualmente") }
                }
                if (current != null) TextButton(onClick = { onDecision(null, null) }) { Text("Remover intervenção") }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
    )
}

@Composable
private fun AdministrativeCompletionDialog(session: WorkoutSession, waivePhotos: Boolean, onDismiss: () -> Unit, onConfirm: (Boolean, Boolean, String?) -> Unit) {
    var strength by remember { mutableStateOf(session.strengthGoalAccepted && !session.strengthComplete) }
    var cardio by remember { mutableStateOf(session.cardioGoalAccepted && !session.cardioComplete) }
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (waivePhotos) "Finalizar sem validação?" else "Exceções das metas") },
        text = {
            Column {
                if (waivePhotos) Text("As comprovações restantes serão dispensadas. Os registros efetivos e resultados da IA serão preservados.")
                if (!session.strengthComplete) Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(strength, { strength = it }); Text("Aceitar musculação incompleta")
                }
                if (!session.cardioComplete) Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(cardio, { cardio = it }); Text("Aceitar cardio incompleto")
                }
                OutlinedTextField(reason, { if (it.length <= 300) reason = it }, label = { Text("Motivo (opcional)") })
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(strength, cardio, reason) }, enabled = !waivePhotos || ((session.strengthComplete || strength) && (session.cardioComplete || cardio))) {
                Text(if (waivePhotos) "Finalizar treino" else "Aplicar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun SetDialog(
    initialReps: String,
    initialWeight: String,
    initialPerSide: Boolean?,
    editing: Boolean,
    onSave: (RecordedSet) -> Unit,
    onRemove: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var reps by remember { mutableStateOf(initialReps) }
    var weight by remember { mutableStateOf(initialWeight) }
    var perSide by rememberSaveable { mutableStateOf(initialPerSide) }
    val value = RecordedSet.fromInput(reps, weight, perSide)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing) "Editar série" else "Registrar série") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Repetições", reps, { reps = it })
                NumberField("Carga (kg)", weight, { weight = it }, decimal = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = perSide == true, onCheckedChange = { perSide = it })
                    Text("Carga por lado")
                }
                if (perSide == null) {
                    Text("Modalidade antiga desconhecida.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { perSide = false }) { Text("Definir carga total") }
                } else {
                    val description = if (perSide == true) {
                        "Peso de cada lado ou halter."
                    } else {
                        "Carga total do equipamento, incluindo o peso da barra quando aplicável."
                    }
                    Text(description, style = MaterialTheme.typography.bodySmall)
                }
                Text("Em exercícios unilaterais, informe as repetições por lado.", style = MaterialTheme.typography.bodySmall)
                if (onRemove != null) TextButton(onClick = onRemove) { Text("Remover série", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = { value?.let(onSave) }, enabled = value != null) { Text("Salvar série") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

internal fun loadModeLabel(perSide: Boolean?): String = when (perSide) {
    true -> "por lado"
    false -> "total"
    null -> "(modalidade desconhecida)"
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit, decimal: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= 15) onChange(it) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ActivityCard(
    title: String,
    target: String,
    actual: RecordedActivity?,
    warmup: Boolean,
    enabled: Boolean,
    onSave: (RecordedActivity?) -> Unit,
) {
    var dialog by remember { mutableStateOf(false) }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(target, style = MaterialTheme.typography.bodyMedium)
            if (actual != null) Text("Registrado: ${durationLabel(actual.durationSeconds)}${actual.distanceMeters?.let { " • $it m" }.orEmpty()}")
            OutlinedButton(onClick = { dialog = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(if (actual == null) "Registrar atividade" else "Editar registro")
            }
        }
    }
    if (dialog) {
        ActivityDialog(actual, warmup, onSave = { dialog = false; onSave(it) }, onDismiss = { dialog = false })
    }
}

@Composable
private fun ActivityDialog(
    actual: RecordedActivity?,
    warmup: Boolean,
    onSave: (RecordedActivity?) -> Unit,
    onDismiss: () -> Unit,
) {
    var duration by remember { mutableStateOf(actual?.durationSeconds?.toString().orEmpty()) }
    var distance by remember { mutableStateOf(actual?.distanceMeters?.toString().orEmpty()) }
    val seconds = duration.toIntOrNull()?.takeIf { it > 0 && (!warmup || it <= 600) }
    val meters = distance.toIntOrNull()?.takeIf { it >= 0 }
    val valid = seconds != null && (meters != null || (warmup && distance.isBlank()))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (warmup) "Registrar aquecimento" else "Registrar cardio") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(if (warmup) "Duração (s, até 600)" else "Duração (segundos)", duration, { duration = it })
                NumberField(if (warmup) "Distância (m, opcional)" else "Distância (metros)", distance, { distance = it })
                if (actual != null) TextButton(onClick = { onSave(null) }) { Text("Remover registro") }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (seconds != null) { onSave(RecordedActivity(seconds, meters)) } }, enabled = valid) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun RestCard(session: WorkoutSession, now: Long, enabled: Boolean, onPause: () -> Unit, onResume: () -> Unit, onRestart: () -> Unit, onSkip: () -> Unit) {
    val rest = session.rest ?: return
    val remaining = (rest.remainingAt(now) + 999) / 1000
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (rest.finished) "Descanso concluído" else if (rest.kind == RestKind.Sets) "Descanso entre séries" else "Descanso entre exercícios")
                Text(durationLabel(remaining.toInt()), style = MaterialTheme.typography.headlineMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (!rest.finished) {
                    if (rest.deadlineMillis == null) TextButton(onClick = onResume, enabled = enabled) { Text("Retomar") }
                    else TextButton(onClick = onPause, enabled = enabled) { Text("Pausar") }
                }
                TextButton(onClick = onRestart, enabled = enabled) { Text("Reiniciar") }
                TextButton(onClick = onSkip, enabled = enabled) { Text(if (rest.finished) "Fechar" else "Pular") }
            }
        }
    }
}

@Composable
private fun RestSettingsCard(session: WorkoutSession, exactAvailable: Boolean, enabled: Boolean, onConfigure: (RestKind) -> Unit) {
    val context = LocalContext.current
    Column {
        Text("Descansos", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { onConfigure(RestKind.Sets) }, enabled = enabled, modifier = Modifier.weight(1f)) {
                Text("Séries ${durationLabel(session.restSetsSeconds)}")
            }
            OutlinedButton(onClick = { onConfigure(RestKind.Exercises) }, enabled = enabled, modifier = Modifier.weight(1f)) {
                Text("Exercícios ${durationLabel(session.restExercisesSeconds)}")
            }
        }
        if (!exactAvailable) {
            Text("Permita alarmes exatos para receber a vibração no horário do descanso em segundo plano.", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
            }) { Text("Permitir alarmes exatos") }
        }
    }
}

@Composable
private fun RestDurationDialog(kind: RestKind, initial: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf(initial.toString()) }
    val duration = input.toIntOrNull()?.takeIf { it in 0..kind.limit }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (kind == RestKind.Sets) "Descanso entre séries" else "Descanso entre exercícios") },
        text = { NumberField("Duração (0 a ${kind.limit} segundos)", input, { input = it }) },
        confirmButton = { TextButton(onClick = { duration?.let(onSave) }, enabled = duration != null) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

private fun durationLabel(seconds: Int): String = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
