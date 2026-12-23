package com.davi.gymapp.auth.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.davi.gymapp.R
import com.davi.gymapp.core.theme.ThemePreference

@Composable
fun SettingsScreen(
    state: AuthUiState,
    theme: ThemePreference,
    onThemeChange: (ThemePreference) -> Unit,
    onReminder: () -> Unit,
    onMessages: () -> Unit,
    onLogout: () -> Unit,
) {
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Configurações", style = MaterialTheme.typography.headlineLarge)
        Text("Tema", style = MaterialTheme.typography.titleLarge)
        ThemePreference.entries.forEach { option ->
            Row(Modifier.fillMaxWidth().clickable { onThemeChange(option) }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = theme == option, onClick = { onThemeChange(option) })
                Text(option.label)
            }
        }
        OutlinedButton(onClick = onReminder, modifier = Modifier.fillMaxWidth()) { Text("Lembrete de treino") }
        OutlinedButton(onClick = onMessages, modifier = Modifier.fillMaxWidth()) { Text("Mensagens motivacionais personalizadas") }
        state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        Button(onClick = { confirmLogout = true }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (state.loggingOut) R.string.auth_logging_out else R.string.auth_logout))
        }
    }
    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text(stringResource(R.string.auth_logout_question)) },
            text = { Text(stringResource(R.string.auth_logout_description)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    onLogout()
                }) { Text(stringResource(R.string.auth_confirm_logout)) }
            },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text(stringResource(R.string.auth_cancel)) } },
        )
    }
}
