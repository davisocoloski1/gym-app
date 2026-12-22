package com.davi.gymapp

import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.davi.gymapp.core.navigation.GymApp
import com.davi.gymapp.core.theme.GymAppTheme
import com.davi.gymapp.reminder.data.DailyReminder
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private var homeRequest by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action == DailyReminder.OPEN_HOME_ACTION) homeRequest++
        enableEdgeToEdge()
        setContent {
            GymAppTheme {
                GymApp(homeRequest = homeRequest)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == DailyReminder.OPEN_HOME_ACTION) homeRequest++
    }
}
