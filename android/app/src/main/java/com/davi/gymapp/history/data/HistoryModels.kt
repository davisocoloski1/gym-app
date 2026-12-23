package com.davi.gymapp.history.data

import com.davi.gymapp.execution.data.ValidationStatus
import com.davi.gymapp.execution.data.AdministrativeDecision
import com.davi.gymapp.execution.data.WorkoutSession
import com.davi.gymapp.training.data.Workout
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

data class HistoryPeriod(val from: LocalDate? = null, val to: LocalDate? = null) {
    init { require(from == null || to == null || !from.isAfter(to)) }

    fun includes(date: String): Boolean {
        val day = LocalDate.parse(date)
        return (from == null || !day.isBefore(from)) && (to == null || !day.isAfter(to))
    }
}

data class SessionDetail(
    val summary: SessionSummary,
    val workout: Workout,
    val exercises: List<HistoryExercise>,
    val proofs: List<HistoryProof>,
    val warmupSeconds: Int?,
    val warmupMeters: Int?,
)

fun WorkoutSession.historySummary(): SessionSummary {
    val statuses = requiredProofs.filterNot { (kind, exercise) -> intervention(kind, exercise)?.decision in setOf(AdministrativeDecision.Waived, AdministrativeDecision.ManualApproval) }
        .map { (kind, exercise) -> selectedPhoto(kind, exercise)?.status ?: ValidationStatus.Pending }
    val validation = when {
        ValidationStatus.Pending in statuses -> ValidationStatus.Pending
        ValidationStatus.Rejected in statuses -> ValidationStatus.Rejected
        ValidationStatus.Inconclusive in statuses -> ValidationStatus.Inconclusive
        administrativeActions.isNotEmpty() -> ValidationStatus.Administrative
        else -> ValidationStatus.Approved
    }
    val actual = cardio
    val target = workout.cardio
    val cardioPercent = if (target != null && actual != null) {
        if (cardioComplete) {
            100.0
        } else {
            minOf(actual.durationSeconds.toDouble() / (target.durationSeconds ?: 1),
                (actual.distanceMeters ?: 0).toDouble() / (target.distanceMeters ?: 1), 1.0) * 100
        }
    } else if (target != null && administrativeActions.any { it.kind == "cardio_goal" }) 0.0 else null
    return SessionSummary(id, plan.name, workout.name, startedAt, requireNotNull(finishedAt), trainingDate, timezone,
        if (workout.exercises.isEmpty()) 0.0 else completedExercises * 100.0 / workout.exercises.size,
        cardioPercent, cardio?.durationSeconds, cardio?.distanceMeters, validation, false, true, syncError, administrativeActions)
}

fun WorkoutSession.historyDetail(): SessionDetail = SessionDetail(
    historySummary(), workout,
    workout.exercises.map { planned ->
        HistoryExercise(planned.id, planned.exercise.id, planned.position, planned.sets ?: 0, isExerciseComplete(planned.id),
            sets[planned.id].orEmpty().mapIndexed { index, item -> HistorySet(index, item.repetitions, item.weightKg, item.weightPerSide) })
    },
    selectedProofs.map { proof ->
        val capture = captures.find { it.proof.id == proof.id }
        HistoryProof(proof.id, proof.kind, proof.plannedExerciseId, proof.capturedAt, capture?.status ?: ValidationStatus.Pending, capture?.reason)
    }, warmup?.durationSeconds, warmup?.distanceMeters,
)

fun RemoteSessionDetail.toDetail(): SessionDetail {
    val workout = plan.workouts.first { it.id == workoutId }
    return SessionDetail(SessionSummary(id, plan.name, workout.name, startedAt, finishedAt, trainingDate, timezone,
        strengthPercent, cardioPercent, cardioSeconds, cardioMeters, validation, syncComplete, administrativeActions = administrativeActions), workout, exercises, proofs, warmupSeconds, warmupMeters)
}

fun mergeSessions(remote: List<SessionSummary>, pending: List<WorkoutSession>, period: HistoryPeriod): List<SessionSummary> {
    val local = pending.associateBy { it.id }
    val synchronized = remote.map { summary ->
        val queued = local[summary.id]
        if (queued != null && !summary.syncComplete) summary.copy(localPending = true, syncError = queued.syncError) else summary
    }
    return (synchronized + pending.map { it.historySummary() }).distinctBy { it.id }
        .filter { period.includes(it.trainingDate) }.sortedWith(compareByDescending<SessionSummary> { it.trainingDate }.thenByDescending { Instant.parse(it.startedAt) })
}

fun WorkoutSession.exerciseHistory(exerciseId: String): ExerciseHistoryEntry? {
    val recordedSets = workout.exercises.filter { it.exercise.id == exerciseId }.flatMap { sets[it.id].orEmpty() }
    if (recordedSets.isEmpty()) return null
    fun maxWeight(perSide: Boolean?) = recordedSets.filter { it.weightPerSide == perSide }
        .maxOfOrNull { it.weightKg.toBigDecimal() }?.toPlainString()
    return ExerciseHistoryEntry(id, trainingDate, startedAt, historySummary().validation, recordedSets.size.toLong(),
        recordedSets.sumOf { it.repetitions.toLong() }, recordedSets.maxOf { it.weightKg.toBigDecimal() }.toPlainString(), true,
        maxTotalWeightKg = maxWeight(false), maxPerSideWeightKg = maxWeight(true), maxUnknownWeightKg = maxWeight(null))
}

fun mergeExerciseHistory(remote: List<ExerciseHistoryEntry>, pending: List<WorkoutSession>, exerciseId: String, period: HistoryPeriod): List<ExerciseHistoryEntry> {
    val local = pending.mapNotNull { it.exerciseHistory(exerciseId) }
    val localIds = local.map { it.sessionId }.toSet()
    return (remote.map { if (it.sessionId in localIds) it.copy(localPending = true) else it } + local).distinctBy { it.sessionId }
        .filter { period.includes(it.trainingDate) }.sortedWith(compareByDescending<ExerciseHistoryEntry> { it.trainingDate }.thenByDescending { Instant.parse(it.startedAt) })
}

fun measurementFromInput(weight: String, height: String, date: LocalDate, now: Instant, zone: ZoneId): BodyMeasurement? {
    fun parse(input: String): String? {
        val normalized = input.trim().replace(',', '.')
        if (!normalized.matches(Regex("[0-9]+(\\.[0-9]{1,2})?"))) return null
        val value = normalized.toBigDecimalOrNull() ?: return null
        return value.takeIf { it > BigDecimal.ZERO && it <= BigDecimal("9999.99") }?.stripTrailingZeros()?.toPlainString()
    }
    val weightValue = if (weight.isBlank()) null else parse(weight) ?: return null
    val heightValue = if (height.isBlank()) null else parse(height) ?: return null
    val localNow = now.atZone(zone)
    if (weightValue == null && heightValue == null || date.isAfter(localNow.toLocalDate())) return null
    val measured = if (date == localNow.toLocalDate()) now else date.atTime(localNow.toLocalTime()).atZone(zone).toInstant()
    return BodyMeasurement(UUID.randomUUID().toString(), measured.toString(), weightValue, heightValue)
}
