package com.davi.gymapp.history.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.davi.gymapp.training.ui.TrainingError
import com.davi.gymapp.training.ui.TrainingProgress
import java.time.LocalDate

@Composable
fun MeasurementProfile(account: String, viewModel: HistoryViewModel, onHistory: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var dialog by rememberSaveable(account) { mutableStateOf(false) }
    LaunchedEffect(account) { viewModel.bind(account); viewModel.loadLatest() }
    if (state.account != account) return
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Medidas corporais", style = MaterialTheme.typography.titleLarge)
            if (state.latestLoading) TrainingProgress()
            TrainingError(state.latestError, viewModel::loadLatest)
            val weight = state.latest.weight
            val height = state.latest.height
            Text("Peso: ${weight?.weightKg?.let { "${formatDecimal(it)} kg" } ?: "Sem registro"}")
            weight?.let { Text(formatInstant(it.measuredAt), style = MaterialTheme.typography.bodySmall) }
            Text("Altura: ${height?.heightCm?.let { "${formatDecimal(it)} cm" } ?: "Sem registro"}")
            height?.let { Text(formatInstant(it.measuredAt), style = MaterialTheme.typography.bodySmall) }
            if (state.pendingMeasurement != null) {
                Text("Uma medição aguarda confirmação do servidor. Tente novamente para preservar o mesmo registro.", style = MaterialTheme.typography.bodySmall)
                TrainingError(state.measurementError)
                Button(onClick = { viewModel.retryMeasurement() }, enabled = !state.measurementSaving, modifier = Modifier.fillMaxWidth()) { Text("Tentar salvar novamente") }
            } else {
                Button(onClick = { viewModel.clearMeasurementError(); dialog = true }, enabled = state.pendingMeasurementLoaded && !state.measurementSaving, modifier = Modifier.fillMaxWidth()) { Text("Registrar medidas") }
            }
            TextButton(onClick = onHistory) { Text("Ver evolução corporal") }
        }
    }
    if (dialog) {
        MeasurementDialog(state, viewModel, onDismiss = { dialog = false; viewModel.clearMeasurementError() })
    }
}

@Composable
private fun MeasurementDialog(state: HistoryUiState, viewModel: HistoryViewModel, onDismiss: () -> Unit) {
    var weight by rememberSaveable { mutableStateOf("") }
    var height by rememberSaveable { mutableStateOf("") }
    var dateText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var calendar by remember { mutableStateOf(false) }
    val date = LocalDate.parse(dateText)
    val locked = state.pendingMeasurement != null || state.measurementSaving
    AlertDialog(
        onDismissRequest = { if (!state.measurementSaving) onDismiss() },
        title = { Text("Registrar medidas") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Informe uma ou ambas as medidas.")
                OutlinedTextField(weight, { if (it.length <= 12) weight = it }, label = { Text("Peso (kg)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), enabled = !locked, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(height, { if (it.length <= 12) height = it }, label = { Text("Altura (cm)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), enabled = !locked, modifier = Modifier.fillMaxWidth())
                OutlinedButton(onClick = { calendar = true }, enabled = !locked, modifier = Modifier.fillMaxWidth()) { Text("Data: ${formatDate(date)}") }
                TrainingError(state.measurementError)
                if (state.pendingMeasurement != null) Text("O registro está salvo para reenvio. Tente novamente com os mesmos dados.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (state.pendingMeasurement != null) viewModel.retryMeasurement(onDismiss)
                else viewModel.saveMeasurement(weight, height, date, onDismiss)
            }, enabled = !state.measurementSaving && (state.pendingMeasurement != null || weight.isNotBlank() || height.isNotBlank())) {
                Text(if (state.measurementSaving) "Salvando…" else if (state.pendingMeasurement != null) "Tentar novamente" else "Salvar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !state.measurementSaving) { Text("Fechar") } },
    )
    if (calendar) CalendarDialog(date, LocalDate.now(), onDismiss = { calendar = false }) { selected -> dateText = selected.toString(); calendar = false }
}
