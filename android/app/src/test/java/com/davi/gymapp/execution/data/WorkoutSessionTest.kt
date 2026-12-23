package com.davi.gymapp.execution.data

import com.davi.gymapp.training.data.Cardio
import com.davi.gymapp.training.data.EquipmentType
import com.davi.gymapp.training.data.Exercise
import com.davi.gymapp.training.data.ExerciseCategory
import com.davi.gymapp.training.data.MuscleGroup
import com.davi.gymapp.training.data.PlannedExercise
import com.davi.gymapp.training.data.Workout
import com.davi.gymapp.training.data.WorkoutPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class WorkoutSessionTest {
    private val group = MuscleGroup("group", "Grupo", true)
    private val strength = Exercise("e", "Exercício", group, emptyList(), EquipmentType.Machine, ExerciseCategory.Strength, active = true)
    private val cardio = strength.copy(id = "c", category = ExerciseCategory.Cardio)
    private val workout = Workout(
        "a", "A", 0, 60, 120, true,
        List(5) { PlannedExercise("p$it", it, strength, 2, 8, 12) }, Cardio(cardio, 600, 1000), null,
    )
    private val plan = WorkoutPlan("plan", "Ficha", null, false, true, true, true, "a", listOf(workout, workout.copy(id = "b", position = 1)), "signed")
    private val started = Instant.parse("2026-12-22T02:00:00Z")
    private val session = WorkoutSession("session", "account", plan, "a", started.toString(), "UTC", "2026-12-21", 60, 120)
    private val set = RecordedSet(10, "12.5")

    @Test
    fun notificationFollowsActiveExerciseAndAvailableProofs() {
        assertEquals("p0", session.notificationTarget().exerciseId)
        val outOfOrder = session.copy(activeExerciseId = "p3", sets = mapOf("p3" to listOf(set)))
        val next = outOfOrder.notificationTarget()
        assertEquals("p3", next.exerciseId)
        assertEquals("2", next.token)
        val request = WorkoutNotificationRequest("account", "session", next.action, next.exerciseId, next.token, null)
        assertTrue(request.matchesTarget(outOfOrder))
        assertFalse(request.copy(accountId = "other").matchesTarget(outOfOrder))
        val completed = outOfOrder.copy(sets = mapOf("p3" to List(3) { set }))
        assertFalse(request.matchesTarget(completed))
        assertEquals("p0", completed.notificationTarget().exerciseId)
        val strengthDone = session.copy(sets = workout.exercises.associate { it.id to List(2) { set } })
        assertEquals("cardio", strengthDone.notificationTarget().action)
        val withCardio = strengthDone.copy(cardio = RecordedActivity(600, 1000))
        assertEquals(ProofKind.Exercise, withCardio.notificationTarget().proofKind)
        assertEquals("p0", withCardio.notificationTarget().exerciseId)
        assertEquals("open", withCardio.copy(administrativeMode = true).notificationTarget().action)
    }

    @Test
    fun completionRequiresRoundedStrengthCardioAndActualProofs() {
        val three = session.copy(sets = mapOf("p0" to List(3) { set }, "p1" to List(2) { set }, "p2" to List(2) { set }, "p3" to listOf(set)))
        assertEquals(4, three.requiredExercises)
        assertEquals(3, three.completedExercises)
        assertFalse(three.strengthComplete)
        assertTrue(three.canCancel)
        val four = three.copy(sets = three.sets + ("p3" to List(2) { set }))
        assertTrue(four.strengthComplete)
        assertFalse(four.canCancel)
        assertFalse(four.copy(cardio = RecordedActivity(600, 649)).physicalComplete)
        assertFalse(four.copy(cardio = RecordedActivity(389, 1000)).physicalComplete)
        assertFalse(four.copy(cardio = RecordedActivity(599, 999)).physicalComplete)
        assertTrue(four.copy(cardio = RecordedActivity(600, 650)).physicalComplete)
        assertTrue(four.copy(cardio = RecordedActivity(390, 1000)).canCapture(ProofKind.Cardio, null))
        val physical = four.copy(cardio = RecordedActivity(600, 1000))
        assertTrue(physical.physicalComplete)
        assertFalse(physical.canFinish)
        val proofs = physical.requiredProofs.mapIndexed { index, (kind, exercise) ->
            PhotoProof("photo-$index", kind, exercise, started.plusSeconds(800).toString())
        }
        val ready = physical.copy(proofs = proofs, captures = proofs.map { LocalPhoto(it) })
        assertTrue(ready.recordingValidAt(started.plusSeconds(900)))
        assertFalse(ready.recordingValidAt(started.plusSeconds(500)))
        assertEquals("b", ready.nextWorkoutId())
    }

    @Test
    fun dailyCycleUsesLocalStartAtThree() {
        val zone = ZoneId.of("America/Sao_Paulo")
        assertEquals("2026-12-21", trainingDate(Instant.parse("2026-12-22T05:59:59Z"), zone))
        assertEquals("2026-12-22", trainingDate(Instant.parse("2026-12-22T06:00:00Z"), zone))
    }

    @Test
    fun restPauseAndResumePreserveRemainingTimeAndLimits() {
        val initial = RestTimer.start(RestKind.Sets, 60, 1000)!!
        val paused = initial.pause(21000)
        assertEquals(40000L, paused.remainingAt(90000))
        val resumed = paused.resume(100000)
        assertEquals(10000L, resumed.remainingAt(130000))
        assertEquals(0L, resumed.remainingAt(150000))
        assertNull(RestTimer.start(RestKind.Exercises, 0, 1000))
        assertNull(RecordedSet.fromInput("0", "12"))
        assertNull(RecordedSet.fromInput("8", "1,2345"))
        assertEquals(RecordedSet(8, "12.5"), RecordedSet.fromInput("8", "12,500"))
        assertEquals(RecordedSet(8, "30", true), RecordedSet.fromInput("8", "30", true))
    }
}
