package com.davi.gymapp.training.data

enum class DraftIssue { Name, Rest, Sets, Repetitions, CardioDuration, Distance, WarmupDuration }

class InvalidDraft(
    val issue: DraftIssue,
) : IllegalArgumentException(issue.name)

data class ExerciseDraft(
    val exercise: Exercise,
    val id: String? = null,
    val sets: String = "",
    val minReps: String = "8",
    val maxReps: String = "12",
) {
    fun toWrite(): PlannedExerciseWrite {
        val minimum = minReps.requiredNumber(1..Int.MAX_VALUE, DraftIssue.Repetitions)
        val maximum = maxReps.requiredNumber(minimum..Int.MAX_VALUE, DraftIssue.Repetitions)
        return PlannedExerciseWrite(id, exercise.id, sets.optionalNumber(1..Int.MAX_VALUE, DraftIssue.Sets), minimum, maximum)
    }
}

data class ActivityDraft(
    val exercise: Exercise,
    val duration: String = "",
    val distance: String = "",
)

data class WorkoutDraft(
    val id: String? = null,
    val name: String = "",
    val restSets: String = "60",
    val restExercises: String = "120",
    val exercises: List<ExerciseDraft> = emptyList(),
    val cardio: ActivityDraft? = null,
    val warmup: ActivityDraft? = null,
) {
    fun toWrite(): WorkoutWrite =
        WorkoutWrite(
            id,
            name.requiredName(),
            restSets.requiredNumber(0..180, DraftIssue.Rest),
            restExercises.requiredNumber(0..300, DraftIssue.Rest),
            exercises.map(ExerciseDraft::toWrite),
            cardio?.let {
                CardioWrite(
                    it.exercise.id,
                    it.duration.optionalNumber(1..Int.MAX_VALUE, DraftIssue.CardioDuration),
                    it.distance.optionalNumber(1..Int.MAX_VALUE, DraftIssue.Distance),
                )
            },
            warmup?.let { WarmupWrite(it.exercise.id, it.duration.optionalNumber(1..600, DraftIssue.WarmupDuration)) },
        )
}

data class PlanDraft(
    val id: String? = null,
    val template: Boolean = false,
    val name: String = "",
    val description: String = "",
    val workouts: List<WorkoutDraft> = emptyList(),
) {
    fun toWrite() = PlanWrite(name.requiredName(), description.trim().ifEmpty { null }, workouts.map(WorkoutDraft::toWrite))

    companion object {
        fun from(plan: WorkoutPlan) =
            PlanDraft(
                id = plan.id,
                template = plan.template,
                name = plan.name,
                description = plan.description.orEmpty(),
                workouts =
                    plan.workouts.sortedBy { it.position }.map { workout ->
                        WorkoutDraft(
                            id = workout.id,
                            name = workout.name,
                            restSets = workout.restSets.toString(),
                            restExercises = workout.restExercises.toString(),
                            exercises =
                                workout.exercises.sortedBy { it.position }.map {
                                    ExerciseDraft(
                                        it.exercise,
                                        it.id,
                                        it.sets?.toString().orEmpty(),
                                        it.minReps.toString(),
                                        it.maxReps.toString(),
                                    )
                                },
                            cardio =
                                workout.cardio?.let {
                                    ActivityDraft(
                                        it.exercise,
                                        it.durationSeconds?.toString().orEmpty(),
                                        it.distanceMeters?.toString().orEmpty(),
                                    )
                                },
                            warmup = workout.warmup?.let { ActivityDraft(it.exercise, it.durationSeconds?.toString().orEmpty()) },
                        )
                    },
            )
    }
}

private fun String.requiredName(): String = trim().takeIf { it.isNotEmpty() && it.length <= 120 } ?: throw InvalidDraft(DraftIssue.Name)

private fun String.requiredNumber(
    range: IntRange,
    issue: DraftIssue,
): Int = toIntOrNull()?.takeIf { it in range } ?: throw InvalidDraft(issue)

private fun String.optionalNumber(
    range: IntRange,
    issue: DraftIssue,
): Int? = if (isBlank()) null else requiredNumber(range, issue)

internal fun <T> List<T>.move(
    from: Int,
    to: Int,
): List<T> = toMutableList().apply { add(to, removeAt(from)) }

internal fun <T> List<T>.replace(
    index: Int,
    value: T,
): List<T> = toMutableList().apply { set(index, value) }
