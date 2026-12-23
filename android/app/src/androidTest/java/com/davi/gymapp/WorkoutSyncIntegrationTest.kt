package com.davi.gymapp

import android.content.ContextWrapper
import android.graphics.Bitmap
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
import com.davi.gymapp.execution.data.PhotoFiles
import com.davi.gymapp.execution.data.PhotoMetadata
import com.davi.gymapp.execution.data.PhotoProof
import com.davi.gymapp.execution.data.ProofKind
import com.davi.gymapp.execution.data.RecordedActivity
import com.davi.gymapp.execution.data.AdministrativeDecision
import com.davi.gymapp.execution.data.RecordedSet
import com.davi.gymapp.execution.data.RemotePhoto
import com.davi.gymapp.execution.data.RemoteSession
import com.davi.gymapp.execution.data.RestAlarm
import com.davi.gymapp.execution.data.SessionUpload
import com.davi.gymapp.execution.data.SyncApi
import com.davi.gymapp.execution.data.SyncResult
import com.davi.gymapp.execution.data.ValidationStatus
import com.davi.gymapp.execution.data.WorkoutSyncRepository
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
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class WorkoutSyncIntegrationTest {
    @Test
    fun offlinePhotosRetryConflictIdempotencyAndCleanup() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val testId = UUID.randomUUID().toString()
        val testDir = File(context.noBackupFilesDir, "sync-test-$testId").apply { mkdirs() }
        val isolated = object : ContextWrapper(context) { override fun getNoBackupFilesDir() = testDir }
        val files = PhotoFiles(isolated)
        val dbName = "sync-test-$testId.db"
        val db = Room.databaseBuilder(context, ExecutionDatabase::class.java, dbName).build()
        val zone = ZoneId.systemDefault()
        val initial = Instant.now().atZone(zone).toLocalDate().atTime(2, 55).atZone(zone).toInstant()
        val clock = TestClock(initial)
        val account = Account("owner", "Teste", "owner@example.com", "admin")
        val sessionTokens = StoredSession("session", SessionTokens("access", "refresh", clock.millis() + 600_000, clock.millis() + 3_600_000), account)
        val store = object : SessionStore {
            private var current: StoredSession? = sessionTokens
            override fun read() = current
            override fun write(session: StoredSession?) { current = session }
        }
        val exercise = Exercise("e", "Supino", MuscleGroup("group", "Peito", true), emptyList(), EquipmentType.Machine, ExerciseCategory.Strength, active = true)
        val cardio = exercise.copy(id = "cardio", category = ExerciseCategory.Cardio)
        val workout = Workout("a", "Treino A", 0, 0, 0, true, listOf(PlannedExercise("p", 0, exercise, 1, 8, 12)), Cardio(cardio, 60, 100), null)
        val plan = WorkoutPlan("plan", "Ficha", null, false, true, true, true, "a", listOf(workout, workout.copy(id = "b", position = 1)), "signed")
        val json = Json { ignoreUnknownKeys = true }
        var online = true
        var conflict = false
        var loseResponse = true
        var uploaded: SessionUpload? = null
        var firstPayload: String? = null
        var postCount = 0
        var cardioPosts = 0
        var exercisePosts = 0
        val photoResults = mutableMapOf<String, RemotePhoto>()

        fun remoteSession(): RemoteSession {
            val record = requireNotNull(uploaded)
            val receipts = record.proofs.map { photoResults[it.id] ?: RemotePhoto(it.id, ValidationStatus.Pending) }
            val complete = record.proofs.zip(receipts).all { (proof, receipt) ->
                receipt.status != ValidationStatus.Pending || record.administrativeActions.any {
                    it.kind == proof.kind.name.lowercase() && it.plannedExerciseId == proof.plannedExerciseId && it.decision == AdministrativeDecision.Waived
                }
            }
            return RemoteSession(record.id, complete, "b", receipts)
        }
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            if (!online) throw IOException("offline")
            val request = chain.request()
            val path = request.url.encodedPath
            var status = 200
            var retryAfter: String? = null
            val body = when {
                path.endsWith("/users/me") -> json.encodeToString(account)
                path.endsWith("/workout-plans/active") -> json.encodeToString(plan)
                path.endsWith("/sessions/sync") -> {
                    if (conflict) {
                        status = 409
                        "{}"
                    } else {
                        val buffer = Buffer()
                        requireNotNull(request.body).writeTo(buffer)
                        val payload = buffer.readUtf8()
                        if (firstPayload != null) assertEquals(firstPayload, payload) else firstPayload = payload
                        uploaded = json.decodeFromString<SessionUpload>(payload)
                        postCount++
                        if (loseResponse) { loseResponse = false; throw IOException("lost acknowledgement") }
                        json.encodeToString(remoteSession())
                    }
                }
                path.contains("/sessions/") -> json.encodeToString(remoteSession())
                path.endsWith("/validation/photos") -> {
                    val multipart = request.body as MultipartBody
                    val buffer = Buffer()
                    multipart.parts.first().body.writeTo(buffer)
                    val metadata = json.decodeFromString<PhotoMetadata>(buffer.readUtf8())
                    val result = when (metadata.kind) {
                        ProofKind.Exercise -> if (++exercisePosts == 1) ValidationStatus.Rejected else ValidationStatus.Approved
                        ProofKind.Cardio -> if (++cardioPosts == 1) ValidationStatus.Pending else ValidationStatus.Approved
                        ProofKind.Gym -> ValidationStatus.Approved
                    }
                    val receipt = RemotePhoto(metadata.id, result, "Resposta simulada")
                    photoResults[metadata.id] = receipt
                    if (result == ValidationStatus.Pending) { status = 202; retryAfter = "5" }
                    json.encodeToString(receipt)
                }
                else -> error("Unexpected request")
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status).message("mock")
                .body(body.toResponseBody("application/json".toMediaType())).apply { retryAfter?.let { header("Retry-After", it) } }.build()
        }.build()
        val retrofit = Retrofit.Builder().baseUrl("https://example.invalid/api/v1/").client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType())).build()
        val auth = AuthRepository(retrofit.create(AuthApi::class.java), retrofit.create(GymApi::class.java), store, clock).also { it.restore() }
        val repo = ExecutionRepository(db, TrainingRepository(retrofit.create(TrainingApi::class.java), auth), auth, clock, RestAlarm(context), files)
        val sync = WorkoutSyncRepository(retrofit.create(SyncApi::class.java), auth, repo, files, clock)
        try {
            repo.refreshPlan(account.id)
            online = false
            repo.start(account.id, "a")
            repo.recordSet(account.id, "p", null, RecordedSet(8, "20", true))
            val sessionId = repo.observe(account.id).first().active!!.id
            suspend fun capture(kind: ProofKind, exerciseId: String? = null): String {
                val id = UUID.randomUUID().toString()
                val raw = Bitmap.createBitmap(1600, 900, Bitmap.Config.ARGB_8888)
                files.raw(sessionId, id).outputStream().use { raw.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                raw.recycle()
                val prepared = files.prepare(sessionId, id)
                assertEquals(1280, prepared.width)
                assertTrue(files.draft(sessionId, id).length() <= PhotoFiles.MAX_BYTES)
                prepared.recycle()
                repo.recordProof(account.id, sessionId, PhotoProof(id, kind, exerciseId, clock.instant().toString()))
                return id
            }
            val first = capture(ProofKind.Exercise, "p")
            repo.recordSet(account.id, "p", null, RecordedSet(10, "21", false))
            assertEquals(first, repo.observe(account.id).first().active!!.selectedPhoto(ProofKind.Exercise, "p")!!.proof.id)
            assertEquals(SyncResult.Retry, sync.sync(account.id))
            assertTrue(files.confirmed(sessionId, first).isFile)
            online = true
            sync.sync(account.id)
            assertEquals(ValidationStatus.Rejected, repo.observe(account.id).first().active!!.selectedPhoto(ProofKind.Exercise, "p")!!.status)
            assertFalse(files.confirmed(sessionId, first).exists())

            online = false
            val chosen = capture(ProofKind.Exercise, "p")
            clock.current = clock.current.plusSeconds(120)
            repo.recordActivity(account.id, false, RecordedActivity(39, 100))
            val cardioPhoto = capture(ProofKind.Cardio)
            val gym = capture(ProofKind.Gym)
            repo.finish(account.id)
            assertEquals(1, repo.observe(account.id).first().pendingCount)
            online = true
            conflict = true
            sync.sync(account.id)
            assertTrue(repo.sessionsForSync(account.id).single().syncBlocked)
            assertTrue(files.confirmed(sessionId, chosen).exists())
            conflict = false
            repo.clearSyncFailures(account.id)
            assertEquals(SyncResult.Retry, sync.sync(account.id))
            assertEquals(1, postCount)
            assertTrue(files.confirmed(sessionId, gym).exists())

            assertEquals(SyncResult.Retry, sync.sync(account.id))
            assertEquals(2, postCount)
            assertEquals(listOf(true, false), uploaded!!.exercises.single().sets.map { it.weightPerSide })
            assertEquals(RecordedActivity(39, 100), uploaded!!.cardio)
            assertEquals(1, cardioPosts)
            assertTrue(repo.sessionsForSync(account.id).single().remoteStored)
            assertTrue(files.confirmed(sessionId, cardioPhoto).exists())
            assertFalse(files.confirmed(sessionId, chosen).exists())
            assertFalse(files.confirmed(sessionId, gym).exists())
            sync.sync(account.id)
            assertEquals(1, cardioPosts)
            clock.current = clock.current.plusSeconds(6)
            assertEquals(SyncResult.Done, sync.sync(account.id))
            assertEquals(2, cardioPosts)
            assertEquals(2, exercisePosts)
            assertTrue(repo.sessionsForSync(account.id).isEmpty())
            assertEquals(0, repo.observe(account.id).first().pendingCount)
            assertNotNull(repo.cachedPlan(account.id))
            assertEquals("b", repo.cachedPlan(account.id)?.nextWorkoutId)
            assertFalse(files.confirmed(sessionId, cardioPhoto).exists())
            assertEquals(0, repo.observe("other").first().pendingCount)

            // Advance across the daily cutoff without expiring the authenticated session.
            clock.current = initial.plusSeconds(360)
            firstPayload = null
            online = false
            repo.start(account.id, "b")
            repo.recordSet(account.id, "p", null, RecordedSet(8, "20"))
            val adminSessionId = repo.observe(account.id).first().active!!.id
            val id = UUID.randomUUID().toString()
            val raw = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            files.raw(adminSessionId, id).outputStream().use { raw.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            raw.recycle()
            files.prepare(adminSessionId, id).recycle()
            repo.recordProof(account.id, adminSessionId, PhotoProof(id, ProofKind.Exercise, "p", clock.instant().toString()))
            repo.decideProof(account.id, ProofKind.Exercise, "p", AdministrativeDecision.Waived, "Sem análise")
            repo.setCompletionExceptions(account.id, strength = false, cardio = true, waivePhotos = true, reason = null)
            repo.finish(account.id)
            assertTrue(files.confirmed(adminSessionId, id).exists())
            online = true
            assertEquals(SyncResult.Done, sync.sync(account.id))
            assertEquals(3, postCount)
            assertEquals(2, exercisePosts)
            assertEquals(2, cardioPosts)
            assertEquals(4, uploaded!!.administrativeActions.size)
            assertTrue(repo.sessionsForSync(account.id).isEmpty())
            assertFalse(files.confirmed(adminSessionId, id).exists())
        } finally {
            db.close()
            context.deleteDatabase(dbName)
            testDir.deleteRecursively()
        }
    }

    private class TestClock(var current: Instant) : Clock() {
        override fun instant() = current
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = Clock.fixed(current, zone)
    }
}
