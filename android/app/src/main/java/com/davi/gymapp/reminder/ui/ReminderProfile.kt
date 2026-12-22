package com.davi.gymapp.reminder.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.davi.gymapp.training.ui.TrainingError

@Composable
fun ReminderPermissionPrompt(account: String, viewModel: ReminderViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.refresh() }
    LaunchedEffect(account, state.settings.shouldPrompt) {
        if (Build.VERSION.SDK_INT >= 33 && state.settings.accountId == account && state.settings.shouldPrompt) {
            viewModel.claimPermissionPrompt(account) { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
}

@Composable
fun ReminderProfile(account: String, viewModel: ReminderViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings = state.settings
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.refresh() }
    if (settings.accountId != account) {
        TrainingError(state.error, viewModel::refresh)
        return
    }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Lembretes de treino", style = MaterialTheme.typography.titleLarge)
                    Text("Diariamente às 03:00", style = MaterialTheme.typography.bodyMedium)
                }
                Switch(checked = settings.enabled, onCheckedChange = { viewModel.setEnabled(account, it) }, enabled = !state.busy)
            }
            TrainingError(state.error, viewModel::refresh)
            if (settings.enabled) {
                if (!settings.notificationsAllowed) {
                    Text("As notificações estão bloqueadas nas configurações do aparelho.", style = MaterialTheme.typography.bodySmall)
                    if (Build.VERSION.SDK_INT >= 33 && !settings.runtimeGranted) {
                        TextButton(onClick = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Permitir notificações") }
                    }
                    TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }) { Text("Configurações de notificações") }
                }
                if (!settings.exactAvailable) {
                    Text("Sem alarmes exatos, o Android pode entregar o lembrete depois das 03:00.", style = MaterialTheme.typography.bodySmall)
                    if (Build.VERSION.SDK_INT >= 31) TextButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                    }) { Text("Permitir horários exatos") }
                }
                if (settings.notificationsAllowed && settings.exactAvailable) Text("Lembrete diário habilitado.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
