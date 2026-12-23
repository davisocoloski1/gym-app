package com.davi.gymapp

import androidx.room.Room
import android.graphics.Bitmap
import android.app.NotificationManager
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
import com.davi.gymapp.execution.data.ExecutionFailure
import com.davi.gymapp.execution.data.ExecutionRepository
import com.davi.gymapp.execution.data.PhotoProof
import com.davi.gymapp.execution.data.PhotoFiles
import com.davi.gymapp.execution.data.ProofKind
import com.davi.gymapp.execution.data.RecordedSet
import com.davi.gymapp.execution.data.RecordedActivity
import com.davi.gymapp.execution.data.AdministrativeDecision
import com.davi.gymapp.execution.data.SessionUpload
import com.davi.gymapp.execution.data.RestAlarm
import com.davi.gymapp.execution.data.WorkoutNotification
import com.davi.gymapp.training.data.Cardio
import com.davi.gymapp.training.data.EquipmentType
import com.davi.gymapp.training.data.Exercise
import com.davi.gymapp.training.data.ExerciseCategory
import com.davi.gymapp.training.data.MuscleGroup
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ExecutionPersistenceTest {
    @Test
    fun resumesOfflineAcrossDatabaseReopeningAndSessionExpiry() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "test-execution-${UUID.randomUUID()}.db"
        val clock = MutableClock(Instant.now())
        val account = Account("owner", "Teste", "owner@example.com", "admin")
        val store = MemoryStore(authSession(account, clock))
        val group = MuscleGroup("g", "Grupo", true)
        val exercise = Exercise("e", "Exercício", group, emptyList(), EquipmentType.Machine, ExerciseCategory.Strength, active = true)
        val a = Workout("a", "A", 0, 60, 0, true, listOf(PlannedExercise("p", 0, exercise, 2, 8, 12)), null, null)
        val b = a.copy(id = "b", position = 1, cardio = Cardio(exercise.copy(category = ExerciseCategory.Cardio), 60, 100))
        val plan = WorkoutPlan("plan", "Ficha", null, false, true, true, true, "a", listOf(a, b), "test-signed-plan")
        val json = Json { ignoreUnknownKeys = true }
        var online = true
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            if (!online) throw IOException("Offline")
            val body = when (chain.request().url.encodedPath) {
                "/api/v1/users/me" -> json.encodeToString(account)
                "/api/v1/workout-plans/active" -> json.encodeToString(plan)
                else -> error("Unexpected request")
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val retrofit = Retrofit.Builder().baseUrl("https://example.invalid/api/v1/").client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType())).build()
        fun auth() = AuthRepository(retrofit.create(AuthApi::class.java), retrofit.create(GymApi::class.java), store, clock)
        var authorization = auth().also { it.restore() }
        val files = PhotoFiles(context)
        fun repository(db: ExecutionDatabase) = ExecutionRepository(
            db, TrainingRepository(retrofit.create(TrainingApi::class.java), authorization), authorization, clock, RestAlarm(context), files,
        )
        fun openDatabase() = Room.databaseBuilder(context, ExecutionDatabase::class.java, dbName).build()
        var db = openDatabase()
        try {
            var repo = repository(db)
            repo.refreshPlan(account.id)
            online = false
            repo.start(account.id, "a")
            repo.recordSet(account.id, "p", null, RecordedSet(10, "20", true))
            val original = repo.observe(account.id).first().active!!
            val timer = requireNotNull(original.rest)
            val notification = WorkoutNotification(context, clock)
            val manager = requireNotNull(context.getSystemService(NotificationManager::class.java))
            notification.show(original)
            if (manager.areNotificationsEnabled()) {
                val posted = manager.activeNotifications.first { it.id == 302 }.notification
                assertEquals(listOf("Pausar", "Pular", "Reiniciar"), posted.actions.map { it.title.toString() })
            }
            repo.notificationRestAction("other", original.id, timer.id, "pause")
            assertEquals(timer, repo.observe(account.id).first().active?.rest)
            repo.notificationRestAction(account.id, original.id, timer.id, "pause")
            assertNull(repo.observe(account.id).first().active?.rest?.deadlineMillis)
            repo.notificationRestAction(account.id, original.id, timer.id, "resume")
            val running = repo.observe(account.id).first().active!!
            repo.notificationRestAction(account.id, original.id, timer.id, "skip")
            assertEquals(running.rest, repo.observe(account.id).first().active?.rest)
            notification.show(null)
            db.close()
            db = openDatabase()
            repo = repository(db)
            assertEquals(running, repo.observe(account.id).first().active)
            assertNull(repo.observe("other").first().active)
            assertEquals("test-signed-plan", repo.cachedPlan(account.id)?.signedPlan)
            clock.current = clock.current.plusSeconds(120)
            authorization.expireIfNeeded()
            repo.recordSet(account.id, "p", null, RecordedSet(8, "22"))
            val complete = repo.observe(account.id).first().active!!
            assertTrue(complete.physicalComplete)
            assertFalse(complete.canFinish)
            complete.requiredProofs.sortedBy { it.first == ProofKind.Gym }.forEach { (kind, exerciseId) ->
                val id = UUID.randomUUID().toString()
                val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
                files.raw(complete.id, id).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                bitmap.recycle()
                files.prepare(complete.id, id).recycle()
                repo.recordProof(account.id, complete.id, PhotoProof(id, kind, exerciseId, clock.instant().toString()))
            }
            repo.finish(account.id)
            assertNull(repo.observe(account.id).first().active)
            assertEquals(1, repo.observe(account.id).first().pendingCount)
            assertEquals("b", repo.cachedPlan(account.id)?.nextWorkoutId)
            online = true
            store.write(authSession(account, clock))
            authorization = auth().also { it.restore() }
            repo = repository(db)
            try {
                repo.start(account.id, "b")
                error("Second workout should be blocked")
            } catch (_: ExecutionFailure) {
                assertEquals(1, repo.observe(account.id).first().pendingCount)
            }
            clock.current = clock.current.plusSeconds(86_400)
            store.write(authSession(account, clock))
            authorization = auth().also { it.restore() }
            repo = repository(db)
            online = false
            repo.start(account.id, "b")
            repo.setAdministrativeMode(account.id, true)
            repo.recordSet(account.id, "p", null, RecordedSet(8, "25", true))
            clock.current = clock.current.plusSeconds(30)
            repo.recordActivity(account.id, false, RecordedActivity(20, 0))
            repo.setCompletionExceptions(account.id, strength = true, cardio = true, waivePhotos = false, reason = "Treino interrompido")
            repo.finish(account.id)
            db.close()
            db = openDatabase()
            repo = repository(db)
            val partial = repo.sessionsForSync(account.id).single { it.workoutId == "b" }
            assertEquals(0, partial.completedExercises)
            assertEquals(RecordedActivity(20, 0), partial.cardio)
            assertEquals(setOf("strength_goal", "cardio_goal", "gym", "cardio"), partial.administrativeActions.map { it.kind }.toSet())
            assertTrue(partial.administrativeActions.filter { it.decision == AdministrativeDecision.Incomplete }.all { it.reason == "Treino interrompido" })
            assertTrue(partial.administrativeActions.all { Instant.parse(it.decidedAt) <= Instant.parse(partial.finishedAt) })
            assertTrue(SessionUpload.from(partial).proofs.isEmpty())
            assertEquals(4, SessionUpload.from(partial).administrativeActions.size)
        } finally {
            db.executionDao().allSessions().forEach { files.deleteSession(it.id) }
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    private fun authSession(account: Account, clock: Clock) = StoredSession(
        "test", SessionTokens("access", "refresh", clock.millis() + 60_000, clock.millis() + 60_000), account,
    )

    private class MemoryStore(private var value: StoredSession?) : SessionStore {
        override fun read() = value
        override fun write(session: StoredSession?) { value = session }
    }

    private class MutableClock(var current: Instant) : Clock() {
        override fun instant() = current
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = Clock.fixed(current, zone)
    }
}
