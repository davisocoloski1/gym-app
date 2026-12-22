package com.davi.gymapp.home.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.davi.gymapp.BuildConfig
import com.davi.gymapp.R
import com.davi.gymapp.execution.ui.ExecutionUiState
import com.davi.gymapp.training.ui.PlanStatus
import com.davi.gymapp.training.ui.PlansUiState
import com.davi.gymapp.training.ui.PlansViewModel
import com.davi.gymapp.training.ui.TrainingChoices
import com.davi.gymapp.training.ui.TrainingError
import com.davi.gymapp.training.ui.TrainingProgress
import com.davi.gymapp.training.ui.WorkoutSummary

@Composable
fun HomeRoute(
    accountId: String,
    plansViewModel: PlansViewModel,
    onViewPlans: () -> Unit,
    execution: ExecutionUiState,
    now: Long,
    onStartWorkout: (String) -> Unit,
    onResumeWorkout: () -> Unit,
    onRetrySync: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    var permissionRequested by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                viewModel.checkConnection()
                plansViewModel.loadActive(accountId)
            } else {
                viewModel.localNetworkPermissionRequired()
                plansViewModel.loadActive(accountId, fetchRemote = false)
            }
        }

    fun checkConnection(requestPermission: Boolean) {
        if (BuildConfig.DEBUG &&
            Build.VERSION.SDK_INT >= 37 &&
            BuildConfig.API_BASE_URL.startsWith("http://") &&
            context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.localNetworkPermissionRequired()
            plansViewModel.loadActive(accountId, fetchRemote = false)
            if (requestPermission) permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        } else {
            viewModel.checkConnection()
            plansViewModel.loadActive(accountId)
        }
    }
    LaunchedEffect(Unit) {
        val requestPermission = !permissionRequested
        permissionRequested = true
        checkConnection(requestPermission)
    }
    val connectionStatus by viewModel.uiState.collectAsStateWithLifecycle()
    val plansState by plansViewModel.state.collectAsStateWithLifecycle()
    HomeScreen(
        connectionStatus = connectionStatus,
        onCheckConnection = { checkConnection(true) },
        onViewPlans = onViewPlans,
        plans = plansState,
        onSelectWorkout = plansViewModel::selectWorkout,
        onRetryPlan = { checkConnection(true) },
        execution = execution,
        now = now,
        onStartWorkout = onStartWorkout,
        onResumeWorkout = onResumeWorkout,
        onRetrySync = onRetrySync,
    )
}

@Composable
fun HomeScreen(
    connectionStatus: ConnectionStatus,
    onCheckConnection: () -> Unit,
    onViewPlans: () -> Unit,
    plans: PlansUiState = PlansUiState(),
    onSelectWorkout: (String) -> Unit = {},
    onRetryPlan: () -> Unit = {},
    execution: ExecutionUiState = ExecutionUiState(),
    now: Long = 0,
    onStartWorkout: (String) -> Unit = {},
    onResumeWorkout: () -> Unit = {},
    onRetrySync: () -> Unit = {},
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(stringResource(R.string.home_title), style = MaterialTheme.typography.headlineLarge)
        val inProgress = execution.overview.active
        val completedToday = execution.completedToday(now)
        if (inProgress != null) {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Treino em andamento", style = MaterialTheme.typography.titleLarge)
                    Text(inProgress.workout.name)
                    Text("${inProgress.completedExercises} de ${inProgress.workout.exercises.size} exercícios concluídos")
                    Button(onClick = onResumeWorkout, modifier = Modifier.fillMaxWidth()) { Text("Continuar treino") }
                }
            }
        } else if (completedToday) {
            Text("Treino de hoje concluído. Um novo ciclo começa às 03:00.", color = MaterialTheme.colorScheme.primary)
        }
        if (execution.overview.pendingCount > 0) {
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sincronização", style = MaterialTheme.typography.titleMedium)
                    execution.overview.pendingSessions.forEach { pending ->
                        Text("${pending.name} • ${pending.date}")
                        Text(pending.error ?: if (pending.uploaded) "Treino salvo no servidor, validações pendentes" else "Aguardando envio", style = MaterialTheme.typography.bodySmall,
                            color = if (pending.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onRetrySync, enabled = !execution.busy) { Text("Tentar sincronizar novamente") }
                }
            }
        }
        if (execution.synchronizedToday(now)) {
            Text("Treino sincronizado.", color = MaterialTheme.colorScheme.primary)
        } else if (execution.overview.synchronizedDays.isNotEmpty()) {
            Text("Último dia sincronizado: ${execution.overview.synchronizedDays.maxOrNull()}", style = MaterialTheme.typography.bodySmall)
        }
        TrainingError(execution.error)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.next_workout), style = MaterialTheme.typography.labelLarge)
                if (plans.activeLoading) TrainingProgress()
                TrainingError(plans.activeError, onRetryPlan)
                val active = plans.active
                if (active == null) {
                    if (!plans.activeLoading && plans.activeError == null) {
                        Text(stringResource(R.string.no_workout), style = MaterialTheme.typography.headlineSmall)
                        Text(stringResource(R.string.workout_hint), style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    Text(active.name, style = MaterialTheme.typography.headlineSmall)
                    PlanStatus(active)
                    val selected =
                        active.workouts.find { it.id == (plans.selectedWorkoutId ?: active.nextWorkoutId) }
                            ?: active.workouts.minByOrNull { it.position }
                    if (selected != null) {
                        TrainingChoices(
                            "Treino selecionado",
                            selected.name,
                            active.workouts.sortedBy { it.position }.map { it.id to it.name },
                            onSelectWorkout,
                        )
                        WorkoutSummary(selected)
                        if (inProgress == null && !completedToday) {
                            Button(
                                onClick = { onStartWorkout(selected.id) },
                                enabled = execution.loaded && !execution.busy && !plans.activeLoading &&
                                    active.hasCardio && selected.complete && !active.signedPlan.isNullOrBlank(),
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Iniciar treino") }
                        }
                    } else {
                        Text("Nenhum treino planejado.")
                    }
                }
                Button(onClick = onViewPlans) { Text(stringResource(R.string.view_plans)) }
            }
        }
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.connection_title), style = MaterialTheme.typography.titleMedium)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (connectionStatus == ConnectionStatus.Checking) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        val color =
                            if (connectionStatus == ConnectionStatus.Available) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        Box(Modifier.size(10.dp).background(color, CircleShape))
                    }
                    Text(
                        text =
                            stringResource(
                                when (connectionStatus) {
                                    ConnectionStatus.Checking -> R.string.connection_checking
                                    ConnectionStatus.Available -> R.string.connection_available
                                    ConnectionStatus.Unavailable -> R.string.connection_unavailable
                                    ConnectionStatus.PermissionRequired -> R.string.connection_permission_required
                                },
                            ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                TextButton(
                    onClick = onCheckConnection,
                    enabled = connectionStatus != ConnectionStatus.Checking,
                ) {
                    Text(stringResource(R.string.connection_retry))
                }
            }
        }
    }
}
