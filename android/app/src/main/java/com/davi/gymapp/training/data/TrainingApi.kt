package com.davi.gymapp.training.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class Page<T>(
    val items: List<T>,
    val total: Int,
    val limit: Int,
    val offset: Int,
)

@Serializable
data class MuscleGroup(
    val id: String,
    val name: String,
    @SerialName("is_active") val active: Boolean,
)

@Serializable
enum class EquipmentType {
    @SerialName("machine")
    Machine,

    @SerialName("free_weight")
    FreeWeight,

    @SerialName("bodyweight")
    Bodyweight,

    @SerialName("other")
    Other,
}

@Serializable
enum class ExerciseCategory {
    @SerialName("strength")
    Strength,

    @SerialName("cardio")
    Cardio,
}

@Serializable
data class Exercise(
    val id: String,
    val name: String,
    @SerialName("primary_muscle_group") val primary: MuscleGroup,
    @SerialName("secondary_muscle_groups") val secondary: List<MuscleGroup>,
    @SerialName("equipment_type") val equipmentType: EquipmentType,
    val category: ExerciseCategory,
    val equipment: String? = null,
    val description: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("is_active") val active: Boolean,
)

@Serializable
data class MuscleGroupWrite(
    val name: String,
    @SerialName("is_active") val active: Boolean = true,
)

@Serializable
data class ExerciseWrite(
    val name: String,
    @SerialName("primary_muscle_group_id") val primaryId: String,
    @SerialName("secondary_muscle_group_ids") val secondaryIds: List<String> = emptyList(),
    @SerialName("equipment_type") val equipmentType: EquipmentType,
    val category: ExerciseCategory,
    val equipment: String? = null,
    val description: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("is_active") val active: Boolean = true,
)

@Serializable
data class PlannedExercise(
    val id: String,
    val position: Int,
    val exercise: Exercise,
    val sets: Int?,
    @SerialName("min_reps") val minReps: Int,
    @SerialName("max_reps") val maxReps: Int,
)

@Serializable
data class PlannedExerciseWrite(
    val id: String? = null,
    @SerialName("exercise_id") val exerciseId: String,
    val sets: Int? = null,
    @SerialName("min_reps") val minReps: Int = 8,
    @SerialName("max_reps") val maxReps: Int = 12,
)

@Serializable
data class Cardio(
    val exercise: Exercise,
    @SerialName("duration_seconds") val durationSeconds: Int?,
    @SerialName("distance_meters") val distanceMeters: Int?,
)

@Serializable
data class Warmup(
    val exercise: Exercise,
    @SerialName("duration_seconds") val durationSeconds: Int?,
)

@Serializable
data class CardioWrite(
    @SerialName("exercise_id") val exerciseId: String,
    @SerialName("duration_seconds") val durationSeconds: Int?,
    @SerialName("distance_meters") val distanceMeters: Int?,
)

@Serializable
data class WarmupWrite(
    @SerialName("exercise_id") val exerciseId: String,
    @SerialName("duration_seconds") val durationSeconds: Int?,
)

@Serializable
data class Workout(
    val id: String,
    val name: String,
    val position: Int,
    @SerialName("rest_between_sets_seconds") val restSets: Int,
    @SerialName("rest_between_exercises_seconds") val restExercises: Int,
    @SerialName("is_complete") val complete: Boolean,
    val exercises: List<PlannedExercise>,
    val cardio: Cardio?,
    val warmup: Warmup?,
)

@Serializable
data class WorkoutWrite(
    val id: String? = null,
    val name: String,
    @SerialName("rest_between_sets_seconds") val restSets: Int = 60,
    @SerialName("rest_between_exercises_seconds") val restExercises: Int = 120,
    val exercises: List<PlannedExerciseWrite> = emptyList(),
    val cardio: CardioWrite? = null,
    val warmup: WarmupWrite? = null,
)

@Serializable
data class WorkoutPlan(
    val id: String,
    val name: String,
    val description: String?,
    @SerialName("is_template") val template: Boolean,
    @SerialName("is_active") val active: Boolean,
    @SerialName("is_complete") val complete: Boolean,
    @SerialName("has_cardio") val hasCardio: Boolean,
    @SerialName("next_workout_id") val nextWorkoutId: String?,
    val workouts: List<Workout>,
    @SerialName("signed_plan") val signedPlan: String? = null,
)

@Serializable
data class PlanWrite(
    val name: String,
    val description: String?,
    val workouts: List<WorkoutWrite>,
)

@Serializable
data class PlanCreate(
    val name: String,
    val description: String?,
    val workouts: List<WorkoutWrite>,
    @SerialName("is_template") val template: Boolean,
)

@Serializable
data class CopyPlan(
    val name: String?,
)

@Serializable
data class DailyStatus(
    @SerialName("training_date") val trainingDate: String,
    @SerialName("session_id") val sessionId: String?,
    @SerialName("can_start") val canStart: Boolean,
)

interface TrainingApi {
    @GET("sessions/today")
    suspend fun dailyStatus(
        @Header("Authorization") authorization: String,
        @Query("timezone") timezone: String,
    ): DailyStatus

    @GET("muscle-groups")
    suspend fun groups(
        @Header("Authorization") authorization: String,
        @Query("search") search: String?,
        @Query("include_inactive") includeInactive: Boolean,
        @Query("limit") limit: Int,
        @Query("offset") offset: Int,
    ): Page<MuscleGroup>

    @POST("muscle-groups")
    suspend fun createGroup(
        @Header("Authorization") authorization: String,
        @Body data: MuscleGroupWrite,
    ): MuscleGroup

    @PUT("muscle-groups/{id}")
    suspend fun updateGroup(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
        @Body data: MuscleGroupWrite,
    ): MuscleGroup

    @DELETE("muscle-groups/{id}")
    suspend fun deactivateGroup(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
    )

    @GET("exercises")
    suspend fun exercises(
        @Header("Authorization") authorization: String,
        @Query("search") search: String?,
        @Query("muscle_group_id") muscleGroupId: String?,
        @Query("equipment_type") equipmentType: String?,
        @Query("equipment") equipment: String?,
        @Query("category") category: String?,
        @Query("include_inactive") includeInactive: Boolean,
        @Query("limit") limit: Int,
        @Query("offset") offset: Int,
    ): Page<Exercise>

    @POST("exercises")
    suspend fun createExercise(
        @Header("Authorization") authorization: String,
        @Body data: ExerciseWrite,
    ): Exercise

    @PUT("exercises/{id}")
    suspend fun updateExercise(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
        @Body data: ExerciseWrite,
    ): Exercise

    @DELETE("exercises/{id}")
    suspend fun deactivateExercise(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
    )

    @GET("workout-plans")
    suspend fun plans(
        @Header("Authorization") authorization: String,
        @Query("kind") kind: String,
        @Query("search") search: String?,
        @Query("limit") limit: Int,
        @Query("offset") offset: Int,
    ): Page<WorkoutPlan>

    @GET("workout-plans/active")
    suspend fun activePlan(
        @Header("Authorization") authorization: String,
    ): JsonElement

    @GET("workout-plans/{id}")
    suspend fun plan(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
    ): WorkoutPlan

    @POST("workout-plans")
    suspend fun createPlan(
        @Header("Authorization") authorization: String,
        @Body data: PlanCreate,
    ): WorkoutPlan

    @PUT("workout-plans/{id}")
    suspend fun updatePlan(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
        @Body data: PlanWrite,
    ): WorkoutPlan

    @POST("workout-plans/{id}/copy")
    suspend fun copyPlan(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
        @Body data: CopyPlan,
    ): WorkoutPlan

    @POST("workout-plans/{id}/activate")
    suspend fun activatePlan(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
    ): WorkoutPlan

    @DELETE("workout-plans/{id}")
    suspend fun archivePlan(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
    )
}
