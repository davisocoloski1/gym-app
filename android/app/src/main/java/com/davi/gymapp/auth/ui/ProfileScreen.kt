package com.davi.gymapp.auth.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.davi.gymapp.R
import com.davi.gymapp.auth.data.Account

@Composable
fun ProfileScreen(
    account: Account,
    state: AuthUiState,
    onLogout: () -> Unit,
    onManageCatalog: () -> Unit,
    onManageTemplates: () -> Unit,
    measurementsContent: @Composable () -> Unit = {},
    reminderContent: @Composable () -> Unit = {},
) {
    var confirmLogout by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.profile_title), style = MaterialTheme.typography.headlineLarge)
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(account.name, style = MaterialTheme.typography.titleLarge)
                Text(account.email, style = MaterialTheme.typography.bodyMedium)
                if (account.role == "admin") Text(stringResource(R.string.auth_admin_profile), style = MaterialTheme.typography.labelLarge)
            }
        }
        measurementsContent()
        reminderContent()
        if (account.role == "admin") {
            Text("Administração", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = onManageCatalog, modifier = Modifier.fillMaxWidth()) { Text("Gerenciar catálogo") }
            OutlinedButton(onClick = onManageTemplates, modifier = Modifier.fillMaxWidth()) { Text("Gerenciar fichas padrão") }
        }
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
