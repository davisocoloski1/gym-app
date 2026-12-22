package com.davi.gymapp.execution.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RestAlarm @Inject constructor(@ApplicationContext private val context: Context) {
    private val manager = requireNotNull(context.getSystemService(AlarmManager::class.java))

    fun exactAvailable(): Boolean = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()

    fun update(session: WorkoutSession) {
        val rest = session.rest
        val deadline = rest?.deadlineMillis
        if (deadline == null) {
            cancel(session.id)
            return
        }
        val operation = pendingIntent(session.id, session.accountId, rest.id)
        try {
            if (exactAvailable()) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, deadline, operation)
                return
            }
        } catch (_: SecurityException) {
            // Permission can be revoked between the check and scheduling.
        }
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, deadline, operation)
    }

    fun cancel(sessionId: String) {
        val operation = PendingIntent.getBroadcast(
            context,
            0,
            alarmIntent(sessionId),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        manager.cancel(operation)
        operation.cancel()
    }

    private fun alarmIntent(sessionId: String) = Intent(context, RestAlarmReceiver::class.java).apply {
        action = ACTION_REST
        data = Uri.parse("gymapp://rest/$sessionId")
    }

    private fun pendingIntent(sessionId: String, accountId: String, timerId: String): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            alarmIntent(sessionId).apply {
                putExtra("account", accountId)
                putExtra("session", sessionId)
                putExtra("timer", timerId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    @Suppress("DEPRECATION")
    fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            context.getSystemService(Vibrator::class.java)
        } ?: return
        if (!vibrator.hasVibrator()) return
        val effect = VibrationEffect.createOneShot(2000, VibrationEffect.DEFAULT_AMPLITUDE)
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_ALARM).build())
        } else {
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    companion object {
        const val ACTION_REST = "com.davi.gymapp.execution.REST_FINISHED"
    }
}

@AndroidEntryPoint
class RestAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var repository: ExecutionRepository

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    RestAlarm.ACTION_REST -> {
                        val account = intent.getStringExtra("account") ?: return@launch
                        val session = intent.getStringExtra("session") ?: return@launch
                        val timer = intent.getStringExtra("timer") ?: return@launch
                        repository.expireRest(account, session, timer)
                    }
                    Intent.ACTION_BOOT_COMPLETED, AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED ->
                        repository.restoreAlarms()
                }
            } finally {
                pending.finish()
            }
        }
    }
}
