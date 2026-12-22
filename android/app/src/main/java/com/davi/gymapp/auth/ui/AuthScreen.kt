package com.davi.gymapp.auth.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.davi.gymapp.BuildConfig
import com.davi.gymapp.R
import com.davi.gymapp.auth.data.AuthIssue

@Composable
fun AuthScreen(
    state: AuthUiState,
    sessionIssue: AuthIssue?,
    onSubmit: (String, String, String, String) -> Unit,
    onModeChange: (Boolean) -> Unit,
    onRestore: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    val password = remember(state.registering) { TextFieldState() }
    val confirmation = remember(state.registering) { TextFieldState() }
    val context = LocalContext.current

    fun localPermissionGranted(): Boolean =
        !BuildConfig.DEBUG ||
            Build.VERSION.SDK_INT < 37 ||
            !BuildConfig.API_BASE_URL.startsWith("http://") ||
            context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
    var permissionGranted by remember { mutableStateOf(localPermissionGranted()) }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            permissionGranted = it
            if (it) onRestore()
        }

    fun requestLocalPermission() {
        if (Build.VERSION.SDK_INT >= 37) permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
    }
    LaunchedEffect(Unit) {
        if (!permissionGranted) requestLocalPermission()
    }
    Scaffold { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = 440.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
                Text(
                    stringResource(if (state.registering) R.string.auth_register_title else R.string.auth_login_title),
                    style = MaterialTheme.typography.headlineLarge,
                )
                if (state.registering) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.auth_name)) },
                        singleLine = true,
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(stringResource(R.string.auth_email)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedSecureTextField(
                    state = password,
                    label = { Text(stringResource(R.string.auth_password)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    textObfuscationMode = TextObfuscationMode.Hidden,
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.registering) {
                    Text(stringResource(R.string.auth_password_policy), style = MaterialTheme.typography.bodySmall)
                    OutlinedSecureTextField(
                        state = confirmation,
                        label = { Text(stringResource(R.string.auth_confirm_password)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        textObfuscationMode = TextObfuscationMode.Hidden,
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (state.registrationCompleted) {
                    Text(stringResource(R.string.auth_registration_completed), style = MaterialTheme.typography.bodyMedium)
                }
                if (state.registering) {
                    Text(stringResource(R.string.photo_privacy_notice), style = MaterialTheme.typography.bodySmall)
                }
                val error = state.error ?: sessionIssue?.messageResource()
                if (error != null) Text(stringResource(error), color = MaterialTheme.colorScheme.error)
                if (!permissionGranted) {
                    Text(stringResource(R.string.connection_permission_required), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { requestLocalPermission() }) {
                        Text(stringResource(R.string.auth_network_permission))
                    }
                }
                Button(
                    onClick = {
                        permissionGranted = localPermissionGranted()
                        if (permissionGranted) {
                            onSubmit(name, email, password.text.toString(), confirmation.text.toString())
                        } else {
                            requestLocalPermission()
                        }
                    },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(if (state.registering) R.string.auth_register_action else R.string.auth_login_action))
                }
                if (state.busy) CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                if (!state.registering && sessionIssue in listOf(AuthIssue.Connection, AuthIssue.Server, AuthIssue.RateLimited)) {
                    TextButton(onClick = onRestore, enabled = !state.busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(stringResource(R.string.auth_restore_action))
                    }
                }
                TextButton(
                    onClick = { onModeChange(!state.registering) },
                    enabled = !state.busy,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(stringResource(if (state.registering) R.string.auth_back_to_login else R.string.auth_create_account))
                }
            }
        }
    }
}
