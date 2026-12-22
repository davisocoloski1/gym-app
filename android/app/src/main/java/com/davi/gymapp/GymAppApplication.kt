package com.davi.gymapp

import android.app.Application
import com.davi.gymapp.auth.data.AuthRepository
import com.davi.gymapp.auth.data.AuthState
import com.davi.gymapp.reminder.data.DailyReminder
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class GymAppApplication : Application() {
    @Inject lateinit var auth: AuthRepository
    @Inject lateinit var reminder: DailyReminder

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            auth.state.collect { state ->
                if (state != AuthState.Loading) {
                    try { reminder.reconcile() }
                    catch (error: CancellationException) { throw error }
                    catch (_: Exception) { android.util.Log.w("DailyReminder", "Unable to update reminder for account") }
                }
            }
        }
    }
}
