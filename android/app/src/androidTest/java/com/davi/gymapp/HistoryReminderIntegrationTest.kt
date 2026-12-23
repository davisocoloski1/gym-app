package com.davi.gymapp

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.davi.gymapp.auth.data.Account
import com.davi.gymapp.auth.data.AuthApi
import com.davi.gymapp.auth.data.AuthRepository
import com.davi.gymapp.auth.data.SessionStore
import com.davi.gymapp.auth.data.SessionTokens
import com.davi.gymapp.auth.data.StoredSession
import com.davi.gymapp.core.network.GymApi
import com.davi.gymapp.execution.data.ExecutionDatabase
import com.davi.gymapp.execution.data.ExecutionRepository
import com.davi.gymapp.execution.data.CompletedDayEntity
import com.davi.gymapp.execution.data.trainingDate
import com.davi.gymapp.execution.data.PhotoFiles
import com.davi.gymapp.execution.data.RecordedSet
import com.davi.gymapp.execution.data.RestAlarm
import com.davi.gymapp.execution.data.WorkoutSession
import com.davi.gymapp.execution.data.WorkoutSessionEntity
import com.davi.gymapp.history.data.BodyMeasurement
import com.davi.gymapp.history.data.HistoryApi
import com.davi.gymapp.history.data.HistoryPeriod
import com.davi.gymapp.history.data.HistoryRepository
import com.davi.gymapp.history.data.LatestMeasurements
import com.davi.gymapp.history.data.RemoteSessionDetail
import com.davi.gymapp.history.data.historyDetail
import com.davi.gymapp.history.data.historySummary
import com.davi.gymapp.history.data.mergeSessions
import com.davi.gymapp.reminder.data.DailyReminder
import com.davi.gymapp.reminder.data.DailyReminderReceiver
import com.davi.gymapp.reminder.data.MotivationalMessage
import com.davi.gymapp.reminder.data.MotivationalMessages
import com.davi.gymapp.reminder.data.MotivationalMessagesApi
import com.davi.gymapp.reminder.data.MotivationalMessagesRepository
import com.davi.gymapp.training.data.EquipmentType
import com.davi.gymapp.training.data.Exercise
import com.davi.gymapp.training.data.ExerciseCategory
import com.davi.gymapp.training.data.MuscleGroup
import com.davi.gymapp.training.data.Page
import com.davi.gymapp.training.data.PlannedExercise
import com.davi.gymapp.training.data.TrainingApi
import com.davi.gymapp.training.data.TrainingRepository
import com.davi.gymapp.training.data.Workout
import com.davi.gymapp.training.data.WorkoutPlan
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class HistoryReminderIntegrationTest {
    @Test
    fun historyMeasurementRetryAndReminderLogout() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val testId = UUID.randomUUID().toString()
        val directory = File(context.noBackupFilesDir, "history-$testId").apply { mkdirs() }
        val isolated = object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String, mode: Int) = context.getSharedPreferences("$testId-$name", mode)
            override fun getNoBackupFilesDir() = directory
        }
        val dbName = "history-$testId.db"
        val db = Room.databaseBuilder(context, ExecutionDatabase::class.java, dbName).build()
        val clock = Clock.systemUTC()
        val account = Account("owner", "Teste", "owner@example.com", "user")
        val store = object : SessionStore {
            private var current: StoredSession? = StoredSession("key", SessionTokens("access", "refresh", clock.millis() + 60_000, clock.millis() + 600_000), account)
            override fun read() = current
            override fun write(session: StoredSession?) { current = session }
        }
        val exercise = Exercise("e", "Supino", MuscleGroup("g", "Peito", true), emptyList(), EquipmentType.Machine, ExerciseCategory.Strength, active = true)
        val workout = Workout("w", "Treino A", 0, 0, 0, true, listOf(PlannedExercise("p", 0, exercise, 1, 8, 12)), null, null)
        val plan = WorkoutPlan("plan", "Ficha", null, false, true, true, true, "w", listOf(workout), "signed")
        val session = WorkoutSession(UUID.randomUUID().toString(), account.id, plan, "w", "2026-12-21T12:00:00Z", "UTC", "2026-12-21", 0, 0,
            sets = mapOf("p" to listOf(RecordedSet(10, "25"))), finishedAt = "2026-12-21T12:20:00Z")
        val detail = session.historyDetail()
        val remote = detail.summary.copy(localPending = false, syncComplete = true)
        val remoteDetail = RemoteSessionDetail(session.id, "w", session.startedAt, session.finishedAt!!, session.trainingDate, session.timezone, plan,
            100.0, validation = remote.validation, syncComplete = true, exercises = detail.exercises, proofs = detail.proofs)
        val json = Json { ignoreUnknownKeys = true }
        var submitted: String? = null
        var measurement: BodyMeasurement? = null
        var count = 0
        var savedMessages = MotivationalMessages(emptyList())
        val existingHeight = BodyMeasurement("height", "2026-12-20T12:00:00Z", heightCm = "180.00")
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val path = request.url.encodedPath
            val body = when {
                path.endsWith("/users/me") -> json.encodeToString(account)
                path.endsWith("/auth/logout") -> "{}"
                path.endsWith("/motivational-messages") && request.method == "PUT" -> {
                    val buffer = Buffer()
                    requireNotNull(request.body).writeTo(buffer)
                    savedMessages = json.decodeFromString(buffer.readUtf8())
                    json.encodeToString(savedMessages)
                }
                path.endsWith("/motivational-messages") -> json.encodeToString(savedMessages)
                path.endsWith("/sessions") -> {
                    assertEquals("2026-12-21", request.url.queryParameter("date_from"))
                    json.encodeToString(Page(listOf(remote), 1, 30, 0))
                }
                path.endsWith("/sessions/${session.id}") -> json.encodeToString(remoteDetail)
                path.endsWith("/body-measurements/latest") -> json.encodeToString(LatestMeasurements(measurement, existingHeight))
                path.endsWith("/body-measurements") && request.method == "POST" -> {
                    val buffer = Buffer()
                    requireNotNull(request.body).writeTo(buffer)
                    val payload = buffer.readUtf8()
                    if (submitted != null) assertEquals(submitted, payload) else submitted = payload
                    measurement = json.decodeFromString<BodyMeasurement>(payload)
                    if (++count == 1) throw IOException("response lost")
                    json.encodeToString(measurement)
                }
                else -> error("Unexpected route $path")
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("mock")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val retrofit = Retrofit.Builder().baseUrl("https://example.invalid/api/v1/").client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType())).build()
        val auth = AuthRepository(retrofit.create(AuthApi::class.java), retrofit.create(GymApi::class.java), store, clock).also { it.restore() }
        val training = TrainingRepository(retrofit.create(TrainingApi::class.java), auth)
        val execution = ExecutionRepository(db, training, auth, clock, RestAlarm(context), PhotoFiles(isolated))
        val history = HistoryRepository(isolated, retrofit.create(HistoryApi::class.java), auth, training, execution)
        val messages = MotivationalMessagesRepository(
            isolated, retrofit.create(MotivationalMessagesApi::class.java), auth,
        )
        val reminder = DailyReminder(isolated, auth, clock, execution, messages)
        try {
            db.executionDao().putSession(WorkoutSessionEntity(session.id, session.accountId, plan.id, session.trainingDate,
                Instant.parse(session.startedAt).toEpochMilli(), Instant.parse(session.finishedAt).toEpochMilli(), json.encodeToString(session)))
            val period = HistoryPeriod(LocalDate.parse("2026-12-21"), LocalDate.parse("2026-12-21"))
            val pending = history.pendingSessions(account.id).first()
            assertEquals(1, pending.size)
            assertTrue(history.pendingSessions("other").first().isEmpty())
            val page = history.sessions(account.id, period, 0)
            assertEquals(1, mergeSessions(page.items, pending, period).size)
            assertEquals("Supino", history.detail(account.id, session.id).workout.exercises.single().exercise.name)
            val request = BodyMeasurement(UUID.randomUUID().toString(), "2026-12-21T12:00:00Z", weightKg = "72.50")
            try { history.saveMeasurement(account.id, request); error("Expected lost response") } catch (_: IOException) { }
            assertEquals(request, history.pendingMeasurement(account.id))
            assertNull(history.pendingMeasurement("other"))
            assertEquals(request, history.saveMeasurement(account.id, null))
            assertEquals(2, count)
            assertNull(history.pendingMeasurement(account.id))
            val latest = history.latestMeasurements(account.id)
            assertEquals(request, latest.weight)
            assertEquals(existingHeight, latest.height)

            val settings = reminder.reconcile()
            assertEquals(account.id, settings.accountId)
            assertTrue(settings.enabled)
            val alarmIntent = Intent(context, DailyReminderReceiver::class.java).setAction("com.davi.gymapp.DAILY_REMINDER")
            fun scheduled() = PendingIntent.getBroadcast(context, 0, alarmIntent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            assertNotNull(scheduled())
            val channel = requireNotNull(context.getSystemService(NotificationManager::class.java)).getNotificationChannel("daily_workout_reminder")
            assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
            assertNull(channel.sound)
            assertFalse(channel.shouldVibrate())
            val personalized = listOf(MotivationalMessage("one", "Vamos treinar!"), MotivationalMessage("two", "Força!"))
            assertEquals(personalized, messages.save(account.id, personalized))
            assertEquals(personalized, messages.refresh(account.id))
            assertEquals(personalized, messages.cached(account.id))
            assertTrue(messages.cached("other").isEmpty())
            if (settings.notificationsAllowed) {
                val manager = requireNotNull(context.getSystemService(NotificationManager::class.java))
                val day = trainingDate(clock.instant(), ZoneId.systemDefault())
                isolated.getSharedPreferences("daily-reminder", Context.MODE_PRIVATE).edit().putString("scheduled-day", day).commit()
                reminder.reconcile()
                val posted = manager.activeNotifications.first { it.id == 301 }.notification
                assertEquals("Vamos treinar!", posted.extras.getCharSequence("android.text").toString())
                assertTrue(posted.actions.isNullOrEmpty())
                reminder.dismiss(account.id, day, explicit = true)
                assertTrue(manager.activeNotifications.any { it.id == 301 })
                db.executionDao().putCompletedDay(CompletedDayEntity(account.id, day, session.id))
                reminder.reconcile()
                assertEquals("Dispensar", manager.activeNotifications.first { it.id == 301 }.notification.actions.single().title)
                reminder.dismiss(account.id, day, explicit = true)
                reminder.reconcile()
                assertTrue(manager.activeNotifications.none { it.id == 301 })
            }
            assertFalse(reminder.setEnabled(account.id, false).enabled)
            assertNull(scheduled())
            assertTrue(reminder.setEnabled(account.id, true).enabled)
            assertNotNull(scheduled())
            auth.logout()
            assertNull(reminder.reconcile().accountId)
            assertNull(scheduled())
        } finally {
            reminder.setEnabled(account.id, false)
            db.close()
            context.deleteDatabase(dbName)
            context.deleteSharedPreferences("$testId-pending-measurements")
            context.deleteSharedPreferences("$testId-daily-reminder")
            context.deleteSharedPreferences("$testId-motivational-messages")
            directory.deleteRecursively()
        }
    }
}
