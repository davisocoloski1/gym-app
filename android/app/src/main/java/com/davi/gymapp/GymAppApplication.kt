package com.davi.gymapp

import android.app.Application
import com.davi.gymapp.auth.data.AuthRepository
import com.davi.gymapp.auth.data.AuthState
import com.davi.gymapp.execution.data.ExecutionRepository
import com.davi.gymapp.execution.data.WorkoutNotification
import com.davi.gymapp.reminder.data.DailyReminder
import com.davi.gymapp.reminder.data.MotivationalMessagesRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class GymAppApplication : Application() {
    @Inject lateinit var auth: AuthRepository

    @Inject lateinit var reminder: DailyReminder

    @Inject lateinit var execution: ExecutionRepository

    @Inject lateinit var workoutNotification: WorkoutNotification

    @Inject lateinit var motivationalMessages: MotivationalMessagesRepository
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val notificationRefresh = MutableStateFlow(0)

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch {
            auth.state.collect { state ->
                if (state != AuthState.Loading) reconcileReminder()
            }
        }
        applicationScope.launch {
            auth.state.collectLatest {
                val account = auth.localReminderOwner()
                workoutNotification.show(null)
                try {
                    execution.restoreAlarms()
                } catch (
                    error: CancellationException,
                ) {
                    throw error
                } catch (_: Exception) {
                    android.util.Log.w("WorkoutNotification", "Unable to restore rest alarms")
                }
                if (account != null) {
                    var completedDays: Set<String>? = null
                    combine(execution.observe(account), notificationRefresh) { overview, _ -> overview }.collect { overview ->
                        if (auth.localReminderOwner() == account) {
                            workoutNotification.show(overview.active)
                            if (overview.completedDays != completedDays) {
                                completedDays = overview.completedDays
                                reconcileReminder()
                            }
                        }
                    }
                }
            }
        }
        applicationScope.launch {
            auth.state.collectLatest { state ->
                if (state is AuthState.SignedIn) refreshMessages(state.account.id)
            }
        }
    }

    fun refreshWorkoutNotification() {
        notificationRefresh.update { it + 1 }
    }

    fun refreshMotivationalMessages() =
        applicationScope.launch {
            (auth.state.value as? AuthState.SignedIn)?.let { refreshMessages(it.account.id) }
        }

    private suspend fun refreshMessages(account: String) {
        try {
            motivationalMessages.refresh(account)
        } catch (
            error: CancellationException,
        ) {
            throw error
        } catch (_: Exception) {
            // Retain the confirmed offline copy.
        }
    }

    private suspend fun reconcileReminder() {
        try {
            reminder.reconcile()
        } catch (
            error: CancellationException,
        ) {
            throw error
        } catch (_: Exception) {
            android.util.Log.w("DailyReminder", "Unable to update reminder for account")
        }
    }
}
