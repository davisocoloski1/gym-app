package com.davi.gymapp

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.davi.gymapp.core.navigation.GymApp
import com.davi.gymapp.core.theme.GymAppTheme
import com.davi.gymapp.core.theme.ThemePreference
import com.davi.gymapp.execution.data.WorkoutNotificationRequest
import com.davi.gymapp.reminder.data.DailyReminder
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private var homeRequest by mutableIntStateOf(0)
    private var workoutRequest by mutableStateOf<WorkoutNotificationRequest?>(null)
    private var themePreference by mutableStateOf(ThemePreference.System)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("appearance", MODE_PRIVATE)
        themePreference = ThemePreference.entries.firstOrNull { it.name == preferences.getString("theme", null) } ?: ThemePreference.System
        if (savedInstanceState == null || savedInstanceState.getBoolean("workout-request-pending")) handleIntent(intent)
        enableEdgeToEdge()
        setContent {
            val dark =
                when (themePreference) {
                    ThemePreference.System -> isSystemInDarkTheme()
                    ThemePreference.Light -> false
                    ThemePreference.Dark -> true
                }
            GymAppTheme(darkTheme = dark) {
                GymApp(
                    homeRequest = homeRequest,
                    workoutRequest = workoutRequest,
                    onWorkoutRequestConsumed = { workoutRequest = null },
                    themePreference = themePreference,
                    onThemeChange = {
                        preferences.edit().putString("theme", it.name).apply()
                        themePreference = it
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("workout-request-pending", workoutRequest != null)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        (application as GymAppApplication).refreshWorkoutNotification()
        (application as GymAppApplication).refreshMotivationalMessages()
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == DailyReminder.OPEN_HOME_ACTION) homeRequest++
        workoutRequest = WorkoutNotificationRequest.from(intent)
    }
}
