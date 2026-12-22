package com.davi.gymapp.reminder.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.davi.gymapp.MainActivity
import com.davi.gymapp.R
import com.davi.gymapp.auth.data.AuthRepository
import com.davi.gymapp.execution.data.trainingDate
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

data class ReminderSchedule(val day: LocalDate, val trigger: Instant)

fun nextReminder(now: Instant, zone: ZoneId): ReminderSchedule {
    val today = now.atZone(zone).toLocalDate()
    val boundary = today.atTime(3, 0).atZone(zone).toInstant()
    val day = if (now.isBefore(boundary)) today else today.plusDays(1)
    return ReminderSchedule(day, day.atTime(3, 0).atZone(zone).toInstant())
}

private val messages = listOf(
    "Um treino de cada vez. Reserve um momento para cuidar de você hoje.",
    "Seu próximo treino está esperando. Faça o seu melhor de hoje.",
    "Consistência se constrói aos poucos. Aproveite o dia para se movimentar.",
    "Cada série conta. Continue cuidando da sua rotina de treinos.",
    "Um novo dia, uma oportunidade de manter seu compromisso com o treino.",
    "Encontre seu ritmo e faça o progresso acontecer hoje.",
    "Seu esforço de hoje faz parte da sua evolução. Vamos treinar?",
)

fun reminderMessage(day: LocalDate): String = messages[Math.floorMod(day.toEpochDay(), messages.size.toLong()).toInt()]

data class ReminderSettings(
    val accountId: String? = null,
    val enabled: Boolean = true,
    val notificationsAllowed: Boolean = false,
    val runtimeGranted: Boolean = false,
    val exactAvailable: Boolean = false,
    val shouldPrompt: Boolean = false,
)

@Singleton
class DailyReminder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val auth: AuthRepository,
    private val clock: Clock,
) {
    private val preferences = context.getSharedPreferences("daily-reminder", Context.MODE_PRIVATE)
    private val alarms = requireNotNull(context.getSystemService(AlarmManager::class.java))
    private val notifications = requireNotNull(context.getSystemService(NotificationManager::class.java))
    private val mutex = Mutex()

    suspend fun reconcile(): ReminderSettings = withContext(Dispatchers.IO) {
        mutex.withLock { reconcileLocked(auth.localReminderOwner()) }
    }

    suspend fun setEnabled(accountId: String, enabled: Boolean): ReminderSettings = withContext(Dispatchers.IO) {
        mutex.withLock {
            val owner = auth.localReminderOwner()
            if (owner == accountId) preferences.edit().putBoolean("enabled-$accountId", enabled).commit()
            reconcileLocked(owner)
        }
    }

    suspend fun claimPermissionPrompt(accountId: String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val owner = auth.localReminderOwner()
            if (owner != accountId || !settings(owner).shouldPrompt) return@withLock false
            preferences.edit().putBoolean(PROMPTED, true).commit()
        }
    }

    private fun reconcileLocked(owner: String?): ReminderSettings {
        createChannel()
        val former = preferences.getString(OWNER, null)
        if (former != owner) {
            cancelAlarm()
            notifications.cancel(NOTIFICATION_ID)
            preferences.edit().putString(OWNER, owner).remove(SCHEDULED).remove(MISSED).commit()
        }
        val state = settings(owner)
        if (owner == null || !state.enabled) {
            cancelAlarm()
            notifications.cancel(NOTIFICATION_ID)
            preferences.edit().remove(SCHEDULED).remove(MISSED).commit()
            return state
        }

        val now = clock.instant()
        val zone = ZoneId.systemDefault()
        val day = trainingDate(now, zone)
        val scheduled = preferences.getString(SCHEDULED, null)
        val due = scheduled?.let { it <= day } == true || preferences.getString(MISSED, null) == day
        val delivered = preferences.getStringSet("delivered-$owner", emptySet()).orEmpty()
        if (due && day !in delivered) {
            if (state.notificationsAllowed && notify(LocalDate.parse(day))) {
                val recent = (delivered + day).sortedDescending().take(14).toSet()
                preferences.edit().putStringSet("delivered-$owner", recent).remove(MISSED).commit()
            } else preferences.edit().putString(MISSED, day).commit()
        }
        val schedule = nextReminder(now, zone)
        preferences.edit().putString(SCHEDULED, schedule.day.toString()).commit()
        scheduleAlarm(schedule.trigger.toEpochMilli())
        return state
    }

    private fun settings(owner: String?): ReminderSettings {
        val runtimeGranted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val enabled = owner == null || preferences.getBoolean("enabled-$owner", true)
        val allowed = runtimeGranted && notifications.areNotificationsEnabled() && notifications.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
        return ReminderSettings(owner, enabled, allowed, runtimeGranted, exactAvailable(),
            owner != null && enabled && !runtimeGranted && !preferences.getBoolean(PROMPTED, false))
    }

    private fun createChannel() {
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, "Lembretes de treino", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Lembrete motivacional diário às 03:00"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(true)
        })
    }

    private fun exactAvailable(): Boolean = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

    private fun alarmIntent() = Intent(context, DailyReminderReceiver::class.java).setAction(ALARM_ACTION)

    private fun scheduleAlarm(at: Long) {
        val pending = PendingIntent.getBroadcast(context, 0, alarmIntent(), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        try {
            if (exactAvailable()) { alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending); return }
        } catch (_: SecurityException) {
            // Permission can change between the check and scheduling.
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
    }

    private fun cancelAlarm() {
        val pending = PendingIntent.getBroadcast(context, 0, alarmIntent(), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE) ?: return
        alarms.cancel(pending)
        pending.cancel()
    }

    private fun notify(day: LocalDate): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val openHome = Intent(context, MainActivity::class.java).setAction(OPEN_HOME_ACTION).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val content = PendingIntent.getActivity(context, 0, openHome, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_workout)
            .setContentTitle("Hora de cuidar do seu treino")
            .setContentText(reminderMessage(day))
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminderMessage(day)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(content)
            .setAutoCancel(false)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        return try { notifications.notify(NOTIFICATION_ID, notification); true }
        catch (_: SecurityException) { false }
    }

    companion object {
        const val OPEN_HOME_ACTION = "com.davi.gymapp.OPEN_HOME_FROM_REMINDER"
        private const val ALARM_ACTION = "com.davi.gymapp.DAILY_REMINDER"
        private const val CHANNEL = "daily_workout_reminder"
        private const val NOTIFICATION_ID = 301
        private const val OWNER = "owner"
        private const val SCHEDULED = "scheduled-day"
        private const val MISSED = "missed-day"
        private const val PROMPTED = "permission-prompted"
    }
}

@AndroidEntryPoint
class DailyReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var reminder: DailyReminder

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { reminder.reconcile() }
            catch (_: Exception) { android.util.Log.w("DailyReminder", "Unable to restore daily reminder") }
            finally { pending.finish() }
        }
    }
}
