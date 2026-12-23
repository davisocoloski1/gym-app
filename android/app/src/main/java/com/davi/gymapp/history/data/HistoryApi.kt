package com.davi.gymapp.history.data

import com.davi.gymapp.execution.data.ProofKind
import com.davi.gymapp.execution.data.AdministrativeAction
import com.davi.gymapp.execution.data.ValidationStatus
import com.davi.gymapp.training.data.Page
import com.davi.gymapp.training.data.WorkoutPlan
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class SessionSummary(
    val id: String,
    @SerialName("plan_name") val planName: String,
    @SerialName("workout_name") val workoutName: String,
    @SerialName("started_at") val startedAt: String,
    @SerialName("finished_at") val finishedAt: String,
    @SerialName("training_date") val trainingDate: String,
    val timezone: String,
    @SerialName("strength_completion_percent") val strengthPercent: Double,
    @SerialName("cardio_completion_percent") val cardioPercent: Double? = null,
    @SerialName("cardio_duration_seconds") val cardioSeconds: Int? = null,
    @SerialName("cardio_distance_meters") val cardioMeters: Int? = null,
    @SerialName("validation_status") val validation: ValidationStatus,
    @SerialName("sync_complete") val syncComplete: Boolean,
    val localPending: Boolean = false,
    val syncError: String? = null,
    @SerialName("administrative_actions") val administrativeActions: List<AdministrativeAction> = emptyList(),
)

@Serializable
data class HistorySet(
    val position: Int,
    val repetitions: Int,
    @SerialName("weight_kg") val weightKg: String,
    @SerialName("weight_per_side") val weightPerSide: Boolean? = null,
)

@Serializable
data class HistoryExercise(
    @SerialName("planned_exercise_id") val plannedExerciseId: String,
    @SerialName("exercise_id") val exerciseId: String,
    val position: Int,
    @SerialName("planned_sets") val plannedSets: Int,
    @SerialName("is_complete") val complete: Boolean,
    val sets: List<HistorySet>,
)

@Serializable
data class HistoryProof(
    val id: String,
    val kind: ProofKind,
    @SerialName("planned_exercise_id") val plannedExerciseId: String? = null,
    @SerialName("captured_at") val capturedAt: String,
    val status: ValidationStatus,
    val reason: String? = null,
)

@Serializable
data class RemoteSessionDetail(
    val id: String,
    @SerialName("workout_id") val workoutId: String,
    @SerialName("started_at") val startedAt: String,
    @SerialName("finished_at") val finishedAt: String,
    @SerialName("training_date") val trainingDate: String,
    val timezone: String,
    @SerialName("plan_snapshot") val plan: WorkoutPlan,
    @SerialName("strength_completion_percent") val strengthPercent: Double,
    @SerialName("cardio_completion_percent") val cardioPercent: Double? = null,
    @SerialName("cardio_duration_seconds") val cardioSeconds: Int? = null,
    @SerialName("cardio_distance_meters") val cardioMeters: Int? = null,
    @SerialName("warmup_duration_seconds") val warmupSeconds: Int? = null,
    @SerialName("warmup_distance_meters") val warmupMeters: Int? = null,
    @SerialName("validation_status") val validation: ValidationStatus,
    @SerialName("sync_complete") val syncComplete: Boolean,
    val exercises: List<HistoryExercise>,
    val proofs: List<HistoryProof>,
    @SerialName("administrative_actions") val administrativeActions: List<AdministrativeAction> = emptyList(),
)

@Serializable
data class ExerciseHistoryEntry(
    @SerialName("session_id") val sessionId: String,
    @SerialName("training_date") val trainingDate: String,
    @SerialName("started_at") val startedAt: String,
    @SerialName("validation_status") val validation: ValidationStatus,
    @SerialName("set_count") val setCount: Long,
    @SerialName("total_repetitions") val totalRepetitions: Long,
    @SerialName("max_weight_kg") val maxWeightKg: String,
    val localPending: Boolean = false,
    @SerialName("max_total_weight_kg") val maxTotalWeightKg: String? = null,
    @SerialName("max_per_side_weight_kg") val maxPerSideWeightKg: String? = null,
    @SerialName("max_unknown_weight_kg") val maxUnknownWeightKg: String? = null,
) {
    val unknownWeightKg get() = maxUnknownWeightKg ?: maxWeightKg.takeIf { maxTotalWeightKg == null && maxPerSideWeightKg == null }
}

@Serializable
data class BodyMeasurement(
    val id: String,
    @SerialName("measured_at") val measuredAt: String,
    @SerialName("weight_kg") val weightKg: String? = null,
    @SerialName("height_cm") val heightCm: String? = null,
)

@Serializable
data class LatestMeasurements(val weight: BodyMeasurement? = null, val height: BodyMeasurement? = null)

interface HistoryApi {
    @GET("sessions")
    suspend fun sessions(@Header("Authorization") token: String, @Query("date_from") from: String?, @Query("date_to") to: String?,
        @Query("limit") limit: Int, @Query("offset") offset: Int): Page<SessionSummary>

    @GET("sessions/{id}")
    suspend fun session(@Header("Authorization") token: String, @Path("id") id: String): RemoteSessionDetail

    @GET("sessions/exercise-history/{id}")
    suspend fun exerciseHistory(@Header("Authorization") token: String, @Path("id") id: String,
        @Query("date_from") from: String?, @Query("date_to") to: String?, @Query("limit") limit: Int, @Query("offset") offset: Int): Page<ExerciseHistoryEntry>

    @GET("users/me/body-measurements")
    suspend fun measurements(@Header("Authorization") token: String, @Query("limit") limit: Int, @Query("offset") offset: Int): Page<BodyMeasurement>

    @GET("users/me/body-measurements/latest")
    suspend fun latestMeasurements(@Header("Authorization") token: String): LatestMeasurements

    @POST("users/me/body-measurements")
    suspend fun saveMeasurement(@Header("Authorization") token: String, @Body value: BodyMeasurement): BodyMeasurement
}
