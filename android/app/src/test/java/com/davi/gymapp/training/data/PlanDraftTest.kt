package com.davi.gymapp.training.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PlanDraftTest {
    private val group = MuscleGroup("g", "Grupo", true)
    private val strength = Exercise("e", "Exercício", group, emptyList(), EquipmentType.Machine, ExerciseCategory.Strength, active = false)
    private val cardio = strength.copy(id = "c", category = ExerciseCategory.Cardio, active = true)

    @Test
    fun `draft keeps IDs and ordering when editing an existing plan`() {
        val first =
            Workout("a", "A", 1, 60, 120, true, listOf(PlannedExercise("p", 1, strength, 3, 8, 12)), Cardio(cardio, 600, 1000), null)
        val second = first.copy(id = "b", name = "B", position = 2, exercises = emptyList(), cardio = null)
        val plan = WorkoutPlan("plan", "Ficha", null, false, true, true, true, first.id, listOf(first, second), "signed")
        val draft = PlanDraft.from(plan)
        val data = draft.copy(workouts = draft.workouts.move(1, 0)).toWrite()
        assertEquals(listOf("b", "a"), data.workouts.map { it.id })
        assertEquals(
            "p",
            data.workouts
                .last()
                .exercises
                .single()
                .id,
        )
        assertEquals(
            "e",
            data.workouts
                .last()
                .exercises
                .single()
                .exerciseId,
        )
        assertEquals(
            1000,
            data.workouts
                .last()
                .cardio
                ?.distanceMeters,
        )
    }

    @Test
    fun `incomplete drafts preserve nullable planning values and approved defaults`() {
        val data =
            PlanDraft(
                name = "Ficha",
                workouts = listOf(WorkoutDraft(name = "A", exercises = listOf(ExerciseDraft(strength)), cardio = ActivityDraft(cardio))),
            ).toWrite()
        val workout = data.workouts.single()
        assertNull(workout.exercises.single().sets)
        assertEquals(8, workout.exercises.single().minReps)
        assertEquals(12, workout.exercises.single().maxReps)
        assertEquals(60, workout.restSets)
        assertNull(workout.cardio?.durationSeconds)
    }

    @Test
    fun `invalid ranges are rejected without losing draft`() {
        fun check(
            workout: WorkoutDraft,
            issue: DraftIssue,
        ) {
            assertEquals(issue, assertThrows(InvalidDraft::class.java) { workout.toWrite() }.issue)
        }
        val base = WorkoutDraft(name = "A")
        check(base.copy(restSets = "181"), DraftIssue.Rest)
        check(base.copy(exercises = listOf(ExerciseDraft(strength, minReps = "12", maxReps = "8"))), DraftIssue.Repetitions)
        check(base.copy(exercises = listOf(ExerciseDraft(strength, sets = "0"))), DraftIssue.Sets)
        check(base.copy(warmup = ActivityDraft(cardio, "601")), DraftIssue.WarmupDuration)
        check(base.copy(cardio = ActivityDraft(cardio, "60", "-1")), DraftIssue.Distance)
    }
}
