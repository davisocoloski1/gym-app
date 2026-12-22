package com.davi.gymapp.training.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.davi.gymapp.training.data.EquipmentType
import com.davi.gymapp.training.data.ExerciseCategory
import com.davi.gymapp.training.data.WorkoutPlan

internal fun EquipmentType.label() =
    when (this) {
        EquipmentType.Machine -> "Máquina"
        EquipmentType.FreeWeight -> "Pesos livres"
        EquipmentType.Bodyweight -> "Peso corporal"
        EquipmentType.Other -> "Outro"
    }

internal fun ExerciseCategory.label() =
    when (this) {
        ExerciseCategory.Strength -> "Musculação"
        ExerciseCategory.Cardio -> "Cardio"
    }

@Composable
internal fun TrainingError(
    message: String?,
    retry: (() -> Unit)? = null,
) {
    if (message != null) {
        Column {
            Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            if (retry != null) TextButton(onClick = retry) { Text("Tentar novamente") }
        }
    }
}

@Composable
internal fun TrainingProgress() {
    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
internal fun TrainingField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    maxLength: Int = 120,
    numeric: Boolean = false,
    multiline: Boolean = false,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= maxLength) onChange(it) },
        label = { Text(label) },
        singleLine = !multiline,
        minLines = if (multiline) 2 else 1,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
    )
}

@Composable
internal fun <T> TrainingChoices(
    label: String,
    value: String,
    items: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text("$label: $value") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 360.dp)) {
            items.forEach { (item, title) ->
                DropdownMenuItem(text = { Text(title) }, onClick = {
                    expanded = false
                    onSelect(item)
                })
            }
        }
    }
}

@Composable
internal fun OrderButtons(
    index: Int,
    size: Int,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onMove(index - 1) }, enabled = index > 0) { Text("Subir") }
        TextButton(onClick = { onMove(index + 1) }, enabled = index < size - 1) { Text("Descer") }
        TextButton(onClick = onRemove) { Text("Remover") }
    }
}

@Composable
internal fun ConfirmTrainingAction(
    title: String,
    description: String,
    action: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(description) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(action) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
internal fun PlanStatus(plan: WorkoutPlan) {
    if (plan.active) Text("Ficha ativa", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    if (!plan.complete) {
        Text(
            if (!plan.hasCardio) "Ficha incompleta: planeje cardio em pelo menos um treino." else "Ficha incompleta: revise os treinos.",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
