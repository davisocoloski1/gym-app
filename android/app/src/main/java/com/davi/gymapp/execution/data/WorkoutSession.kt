package com.davi.gymapp.execution.data

import com.davi.gymapp.training.data.WorkoutPlan
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

@Serializable
data class RecordedSet(
    val repetitions: Int,
    @SerialName("weight_kg") val weightKg: String,
    @SerialName("weight_per_side") val weightPerSide: Boolean? = null,
) {
    companion object {
        fun fromInput(repetitions: String, weight: String, weightPerSide: Boolean? = null): RecordedSet? {
            val reps = repetitions.trim().toIntOrNull()?.takeIf { it > 0 } ?: return null
            val normalized = weight.trim().replace(',', '.')
            if (!normalized.matches(Regex("[0-9]+(\\.[0-9]{1,3})?"))) return null
            val load = normalized.toBigDecimalOrNull() ?: return null
            if (load < BigDecimal.ZERO || load > BigDecimal("9999999.999") || load.stripTrailingZeros().scale() > 3) return null
            return RecordedSet(reps, load.stripTrailingZeros().toPlainString(), weightPerSide)
        }
    }
}

@Serializable
data class RecordedActivity(
    @SerialName("duration_seconds") val durationSeconds: Int,
    @SerialName("distance_meters") val distanceMeters: Int? = null,
)

@Serializable
enum class ProofKind {
    @SerialName("exercise") Exercise,

    @SerialName("cardio") Cardio,

    @SerialName("gym") Gym,
}

@Serializable
data class PhotoProof(
    val id: String,
    val kind: ProofKind,
    @SerialName("planned_exercise_id") val plannedExerciseId: String? = null,
    @SerialName("captured_at") val capturedAt: String,
)

const val MAX_PHOTO_CAPTURES = 5

@Serializable
enum class ValidationStatus {
    @SerialName("pending") Pending,
    @SerialName("approved") Approved,
    @SerialName("inconclusive") Inconclusive,
    @SerialName("rejected") Rejected,
    @SerialName("administrative") Administrative,
}

@Serializable
enum class AdministrativeDecision(val label: String) {
    @SerialName("waived") Waived("Dispensada"),
    @SerialName("accept_result") AcceptResult("Resultado mantido"),
    @SerialName("manual_approval") ManualApproval("Aprovação administrativa"),
    @SerialName("incomplete") Incomplete("Meta dispensada"),
}

@Serializable
data class AdministrativeAction(
    val kind: String,
    @SerialName("planned_exercise_id") val plannedExerciseId: String? = null,
    val decision: AdministrativeDecision,
    @SerialName("decided_at") val decidedAt: String,
    val reason: String? = null,
    @SerialName("actor_id") val actorId: String? = null,
)

@Serializable
data class LocalPhoto(
    val proof: PhotoProof,
    val status: ValidationStatus = ValidationStatus.Pending,
    val reason: String? = null,
    val retryAt: Long = 0,
    val error: String? = null,
    val blocked: Boolean = false,
)

@Serializable
enum class RestKind(val limit: Int) {
    Sets(180),
    Exercises(300),
}

@Serializable
data class RestTimer(
    val id: String,
    val kind: RestKind,
    val durationSeconds: Int,
    val remainingMillis: Long,
    val deadlineMillis: Long?,
) {
    val finished: Boolean get() = deadlineMillis == null && remainingMillis == 0L

    fun remainingAt(now: Long): Long = (deadlineMillis?.minus(now) ?: remainingMillis).coerceAtLeast(0)

    fun pause(now: Long): RestTimer = copy(deadlineMillis = null, remainingMillis = remainingAt(now))

    fun resume(now: Long): RestTimer =
        copy(id = UUID.randomUUID().toString(), deadlineMillis = now + remainingMillis)

    companion object {
        fun start(kind: RestKind, seconds: Int, now: Long): RestTimer? {
            require(seconds in 0..kind.limit)
            if (seconds == 0) return null
            return RestTimer(UUID.randomUUID().toString(), kind, seconds, seconds * 1000L, now + seconds * 1000L)
        }
    }
}

fun trainingDate(instant: Instant, zone: ZoneId): String {
    val local = instant.atZone(zone)
    return local.toLocalDate().minusDays(if (local.hour < 3) 1 else 0).toString()
}

@Serializable
data class WorkoutSession(
    val id: String,
    val accountId: String,
    val plan: WorkoutPlan,
    val workoutId: String,
    val startedAt: String,
    val timezone: String,
    val trainingDate: String,
    val restSetsSeconds: Int,
    val restExercisesSeconds: Int,
    val sets: Map<String, List<RecordedSet>> = emptyMap(),
    val warmup: RecordedActivity? = null,
    val cardio: RecordedActivity? = null,
    val rest: RestTimer? = null,
    val proofs: List<PhotoProof> = emptyList(),
    val finishedAt: String? = null,
    val captures: List<LocalPhoto> = emptyList(),
    val remoteStored: Boolean = false,
    val syncError: String? = null,
    val syncBlocked: Boolean = false,
    val administratorAtStart: Boolean = false,
    val administrativeMode: Boolean = false,
    val administrativeActions: List<AdministrativeAction> = emptyList(),
    val activeExerciseId: String? = null,
) {
    val workout get() = plan.workouts.first { it.id == workoutId }
    val activeExercise get() = workout.exercises.sortedBy { it.position }.let { ordered ->
        ordered.firstOrNull { it.id == activeExerciseId && !isExerciseComplete(it.id) }
            ?: ordered.firstOrNull { !isExerciseComplete(it.id) }
    }
    val completedExercises get() = workout.exercises.count { isExerciseComplete(it.id) }
    val requiredExercises get() = ((workout.exercises.size.toLong() * 3 + 3) / 4).toInt()
    val strengthComplete get() = requiredExercises > 0 && completedExercises >= requiredExercises
    val hasStrengthResults get() = sets.values.any { it.isNotEmpty() }
    val cardioComplete: Boolean
        get() {
            val planned = workout.cardio ?: return true
            val actual = cardio ?: return false
            val seconds = actual.durationSeconds.toLong()
            val meters = actual.distanceMeters?.toLong() ?: return false
            val targetSeconds = planned.durationSeconds?.toLong() ?: return false
            val targetMeters = planned.distanceMeters?.toLong() ?: return false
            return (seconds >= targetSeconds && meters * 100 >= targetMeters * 65) ||
                (meters >= targetMeters && seconds * 100 >= targetSeconds * 65)
        }

    val strengthGoalAccepted get() = strengthComplete || administrativeActions.any { it.kind == "strength_goal" }
    val cardioGoalAccepted get() = cardioComplete || administrativeActions.any { it.kind == "cardio_goal" }
    val physicalComplete get() = strengthGoalAccepted && cardioGoalAccepted
    val requiredProofs: Set<Pair<ProofKind, String?>>
        get() = buildSet {
            add(ProofKind.Gym to null)
            workout.exercises.filter { isExerciseComplete(it.id) }.forEach { add(ProofKind.Exercise to it.id) }
            if (workout.cardio != null) add(ProofKind.Cardio to null)
        }
    val selectedProofs get() = proofs.filter { (it.kind to it.plannedExerciseId) in requiredProofs }
    fun intervention(kind: ProofKind, exerciseId: String?) = administrativeActions.firstOrNull {
        it.kind == kind.name.lowercase() && it.plannedExerciseId == exerciseId
    }
    fun needsAnalysis(proof: PhotoProof): Boolean = !administrativeMode && intervention(proof.kind, proof.plannedExerciseId) == null
    val proofsComplete get() = requiredProofs.all { (kind, exercise) -> proofAccepted(kind, exercise) }
    val readyForGymPhoto get() = physicalComplete && requiredProofs.filter { it.first != ProofKind.Gym }.all { (kind, exercise) -> proofAccepted(kind, exercise) }
    val canFinish get() = physicalComplete && proofsComplete
    val canCancel get() = !strengthComplete
    val awaitingInitialAnalysis: Boolean
        get() = captures.any { photo ->
            needsAnalysis(photo.proof) && photo.status == ValidationStatus.Pending && photo.retryAt == 0L && photo.error == null &&
                selectedProofs.any { it.id == photo.proof.id }
        }

    fun selectedPhoto(kind: ProofKind, exerciseId: String?): LocalPhoto? {
        val selected = proofs.find { it.kind == kind && it.plannedExerciseId == exerciseId } ?: return null
        return captures.find { it.proof.id == selected.id }
    }

    fun photoCount(kind: ProofKind, exerciseId: String?): Int =
        captures.count { it.proof.kind == kind && it.proof.plannedExerciseId == exerciseId }

    fun proofAccepted(kind: ProofKind, exerciseId: String?): Boolean {
        if (administrativeMode || intervention(kind, exerciseId) != null) return true
        val photo = selectedPhoto(kind, exerciseId) ?: return false
        return when (photo.status) {
            ValidationStatus.Approved -> true
            ValidationStatus.Pending -> !photo.blocked
            ValidationStatus.Inconclusive, ValidationStatus.Rejected -> photoCount(kind, exerciseId) >= MAX_PHOTO_CAPTURES
            ValidationStatus.Administrative -> false
        }
    }

    fun canCapture(kind: ProofKind, exerciseId: String?): Boolean {
        if (administrativeMode || intervention(kind, exerciseId) != null) return false
        if (finishedAt != null || (kind to exerciseId) !in requiredProofs || photoCount(kind, exerciseId) >= MAX_PHOTO_CAPTURES) return false
        if (kind == ProofKind.Cardio && !cardioGoalAccepted || kind == ProofKind.Gym && !readyForGymPhoto) return false
        val selected = selectedPhoto(kind, exerciseId) ?: return true
        return selected.status == ValidationStatus.Rejected || selected.status == ValidationStatus.Inconclusive || selected.blocked
    }

    fun isExerciseComplete(id: String): Boolean {
        val plannedSets = workout.exercises.firstOrNull { it.id == id }?.sets ?: return false
        return sets[id].orEmpty().size >= plannedSets
    }

    fun nextWorkoutId(currentPlan: WorkoutPlan = plan): String? {
        val ordered = currentPlan.workouts.sortedBy { it.position }
        val index = ordered.indexOfFirst { it.id == workoutId }
        return if (index >= 0) ordered[(index + 1) % ordered.size].id else null
    }

    fun activityDurationValid(now: Instant): Boolean {
        val seconds = (warmup?.durationSeconds ?: 0).toLong() + (cardio?.durationSeconds ?: 0)
        return seconds <= Duration.between(Instant.parse(startedAt), now).seconds
    }

    fun recordingValidAt(now: Instant): Boolean =
        canFinish && !now.isBefore(Instant.parse(startedAt)) && activityDurationValid(now) &&
            selectedProofs.all {
                val captured = Instant.parse(it.capturedAt)
                !captured.isBefore(Instant.parse(startedAt)) && !captured.isAfter(now)
            }
}
