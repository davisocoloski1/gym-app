package com.davi.gymapp.execution.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path

@Serializable
data class ExerciseResult(@SerialName("planned_exercise_id") val plannedExerciseId: String, val sets: List<RecordedSet>)

@Serializable
data class SessionUpload(
    val id: String,
    @SerialName("workout_id") val workoutId: String,
    @SerialName("signed_plan") val signedPlan: String,
    @SerialName("started_at") val startedAt: String,
    @SerialName("finished_at") val finishedAt: String,
    val timezone: String,
    val exercises: List<ExerciseResult>,
    val cardio: RecordedActivity?,
    val warmup: RecordedActivity?,
    val proofs: List<PhotoProof>,
    @SerialName("administrative_actions") val administrativeActions: List<AdministrativeAction> = emptyList(),
) {
    companion object {
        fun from(session: WorkoutSession) = SessionUpload(
            session.id, session.workoutId, requireNotNull(session.plan.signedPlan), session.startedAt,
            requireNotNull(session.finishedAt), session.timezone,
            session.workout.exercises.map { ExerciseResult(it.id, session.sets[it.id].orEmpty()) },
            session.cardio, session.warmup, session.selectedProofs,
            session.administrativeActions.map { it.copy(actorId = null) },
        )
    }
}

@Serializable
data class PhotoMetadata(
    val id: String,
    @SerialName("session_id") val sessionId: String,
    @SerialName("workout_id") val workoutId: String,
    @SerialName("signed_plan") val signedPlan: String,
    @SerialName("started_at") val startedAt: String,
    val timezone: String,
    val kind: ProofKind,
    @SerialName("captured_at") val capturedAt: String,
    @SerialName("planned_exercise_id") val plannedExerciseId: String? = null,
) {
    companion object {
        fun from(session: WorkoutSession, photo: PhotoProof) = PhotoMetadata(
            photo.id, session.id, session.workoutId, requireNotNull(session.plan.signedPlan), session.startedAt,
            session.timezone, photo.kind, photo.capturedAt, photo.plannedExerciseId,
        )
    }
}

@Serializable
data class RemotePhoto(val id: String, val status: ValidationStatus, val reason: String? = null)

@Serializable
data class RemoteSession(
    val id: String,
    @SerialName("sync_complete") val syncComplete: Boolean,
    @SerialName("next_workout_id") val nextWorkoutId: String? = null,
    val proofs: List<RemotePhoto>,
)

interface SyncApi {
    @POST("sessions/sync")
    suspend fun uploadSession(@Header("Authorization") authorization: String, @Body upload: SessionUpload): Response<RemoteSession>

    @GET("sessions/{id}")
    suspend fun session(@Header("Authorization") authorization: String, @Path("id") id: String): Response<RemoteSession>

    @Multipart
    @POST("validation/photos")
    suspend fun uploadPhoto(
        @Header("Authorization") authorization: String,
        @Part("metadata") metadata: RequestBody,
        @Part photo: MultipartBody.Part,
    ): Response<RemotePhoto>

    @GET("validation/photos/{id}")
    suspend fun photo(@Header("Authorization") authorization: String, @Path("id") id: String): Response<RemotePhoto>
}
