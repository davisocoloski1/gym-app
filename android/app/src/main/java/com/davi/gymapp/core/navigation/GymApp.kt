package com.davi.gymapp.core.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.davi.gymapp.R
import com.davi.gymapp.auth.data.Account
import com.davi.gymapp.auth.data.AuthState
import com.davi.gymapp.auth.ui.AuthScreen
import com.davi.gymapp.auth.ui.AuthUiState
import com.davi.gymapp.auth.ui.AuthViewModel
import com.davi.gymapp.auth.ui.ProfileScreen
import com.davi.gymapp.execution.ui.ExecutionScreen
import com.davi.gymapp.execution.ui.ExecutionUiState
import com.davi.gymapp.execution.ui.ExecutionViewModel
import com.davi.gymapp.home.ui.HomeRoute
import com.davi.gymapp.history.ui.HistoryScreen
import com.davi.gymapp.history.ui.HistoryTab
import com.davi.gymapp.history.ui.HistoryViewModel
import com.davi.gymapp.history.ui.MeasurementProfile
import com.davi.gymapp.reminder.ui.ReminderPermissionPrompt
import com.davi.gymapp.reminder.ui.ReminderProfile
import com.davi.gymapp.reminder.ui.ReminderViewModel
import com.davi.gymapp.training.ui.CatalogScreen
import com.davi.gymapp.training.ui.PlansScreen
import com.davi.gymapp.training.ui.PlansViewModel

@Composable
fun GymApp(viewModel: AuthViewModel = hiltViewModel(), executionViewModel: ExecutionViewModel = hiltViewModel(),
    reminderViewModel: ReminderViewModel = hiltViewModel(), homeRequest: Int = 0) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val execution by executionViewModel.state.collectAsStateWithLifecycle()
    val now by executionViewModel.now.collectAsStateWithLifecycle()
    val exactAvailable by executionViewModel.exactAvailable.collectAsStateWithLifecycle()
    val owner = when (val current = session) {
        AuthState.Loading -> null
        is AuthState.SignedIn -> current.account.id
        is AuthState.SignedOut -> current.previousUserId
    }
    LaunchedEffect(owner) { executionViewModel.bind(owner) }
    LaunchedEffect(session) { if (session != AuthState.Loading) reminderViewModel.refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { reminderViewModel.refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.onForeground()
        executionViewModel.onForeground()
        (session as? AuthState.SignedIn)?.account?.id?.let(executionViewModel::requestSync)
    }
    val ownedExecution = execution.takeIf { it.accountId == owner } ?: ExecutionUiState(accountId = owner)
    when (val current = session) {
        AuthState.Loading ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        is AuthState.SignedOut -> {
            var continueWorkout by rememberSaveable(current.previousUserId) { mutableStateOf(true) }
            val previous = current.previousUserId
            if (previous != null && !ownedExecution.loaded && ownedExecution.error == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (previous != null && ownedExecution.overview.active != null && continueWorkout) {
                ExecutionScreen(previous, ownedExecution, now, exactAvailable, executionViewModel, { continueWorkout = false }, true)
            } else {
                Column(Modifier.fillMaxSize()) {
                    if (previous != null && ownedExecution.overview.active != null) {
                        TextButton(onClick = { continueWorkout = true }, modifier = Modifier.statusBarsPadding()) { Text("Continuar treino em andamento") }
                    }
                    Box(Modifier.weight(1f)) {
                        AuthScreen(
                            state = uiState,
                            sessionIssue = current.issue,
                            onSubmit = viewModel::submit,
                            onModeChange = viewModel::showRegistration,
                            onRestore = viewModel::restore,
                        )
                    }
                }
            }
        }
        is AuthState.SignedIn ->
            key(current.sessionKey) {
                LaunchedEffect(current.sessionKey) { executionViewModel.requestSync(current.account.id) }
                ReminderPermissionPrompt(current.account.id, reminderViewModel)
                MainNavigation(current.account, current.sessionKey, uiState, viewModel::logout, ownedExecution, now, exactAvailable, executionViewModel, reminderViewModel, homeRequest)
            }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainNavigation(
    account: Account,
    sessionKey: String,
    authUiState: AuthUiState,
    onLogout: () -> Unit,
    execution: ExecutionUiState,
    now: Long,
    exactAvailable: Boolean,
    executionViewModel: ExecutionViewModel,
    reminderViewModel: ReminderViewModel,
    homeRequest: Int,
) {
    val backStack = rememberNavBackStack(Home)
    val plansViewModel = hiltViewModel<PlansViewModel>(key = "plans-$sessionKey")
    val historyViewModel = hiltViewModel<HistoryViewModel>(key = "history-$sessionKey")

    fun selectDestination(destination: NavKey) {
        if (backStack.lastOrNull() == destination) return
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        if (destination != Home) backStack.add(destination)
    }

    fun openSection(destination: NavKey) {
        if (backStack.lastOrNull() != destination) backStack.add(destination)
    }

    LaunchedEffect(homeRequest) { if (homeRequest > 0) selectDestination(Home) }

    val selectedTab =
        when (backStack.lastOrNull()) {
            Execution -> Home
            Catalog -> Plans
            AdminCatalog, AdminPlans -> Profile
            else -> backStack.lastOrNull()
        }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) },
        bottomBar = {
            NavigationBar {
                mainDestinations.forEach { destination ->
                    NavigationBarItem(
                        selected = selectedTab == destination.key,
                        onClick = { selectDestination(destination.key) },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        label = { Text(stringResource(destination.label)) },
                    )
                }
            }
        },
    ) { padding ->
        NavDisplay(
            modifier = Modifier.padding(padding).fillMaxSize(),
            backStack = backStack,
            onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
            entryDecorators =
                listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
            entryProvider =
                entryProvider {
                    entry<Home> {
                        HomeRoute(
                            account.id,
                            plansViewModel,
                            onViewPlans = { selectDestination(Plans) },
                            execution = execution,
                            now = now,
                            onStartWorkout = { id -> executionViewModel.start(account.id, id) { openSection(Execution) } },
                            onResumeWorkout = { openSection(Execution) },
                            onRetrySync = { executionViewModel.retrySync(account.id) },
                        )
                    }
                    entry<Execution> {
                        ExecutionScreen(account.id, execution, now, exactAvailable, executionViewModel, onBack = { selectDestination(Home) })
                    }
                    entry<Plans> { PlansScreen(account.id, false, plansViewModel, onCatalog = { openSection(Catalog) }) }
                    entry<Catalog> { CatalogScreen(account.id) }
                    entry<History> { HistoryScreen(account.id, historyViewModel) }
                    entry<Profile> {
                        ProfileScreen(
                            account,
                            authUiState,
                            onLogout,
                            onManageCatalog = { openSection(AdminCatalog) },
                            onManageTemplates = { openSection(AdminPlans) },
                            measurementsContent = { MeasurementProfile(account.id, historyViewModel) {
                                historyViewModel.openTab(HistoryTab.Body)
                                selectDestination(History)
                            } },
                            reminderContent = { ReminderProfile(account.id, reminderViewModel) },
                        )
                    }
                    entry<AdminCatalog> {
                        if (account.role == "admin") {
                            CatalogScreen(account.id, managed = true)
                        } else {
                            Text("Acesso restrito à administração.")
                        }
                    }
                    entry<AdminPlans> {
                        if (account.role == "admin") {
                            PlansScreen(account.id, true, hiltViewModel(), onCatalog = {})
                        } else {
                            Text("Acesso restrito à administração.")
                        }
                    }
                },
        )
    }
}

