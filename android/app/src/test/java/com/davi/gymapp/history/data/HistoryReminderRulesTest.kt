package com.davi.gymapp.history.data

import com.davi.gymapp.execution.data.RecordedSet
import com.davi.gymapp.execution.data.ValidationStatus
import com.davi.gymapp.execution.data.WorkoutSession
import com.davi.gymapp.history.ui.TrendPoint
import com.davi.gymapp.history.ui.trendScale
import com.davi.gymapp.reminder.data.nextReminder
import com.davi.gymapp.reminder.data.MotivationalMessage
import com.davi.gymapp.reminder.data.nextMessage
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
import java.time.LocalDate
import java.time.ZoneId

class HistoryReminderRulesTest {
    @Test
    fun messageRotationPreservesIdentityAcrossReorderingAndEditing() {
        val a = MotivationalMessage("a", "Primeira")
        val b = MotivationalMessage("b", "Segunda")
        val c = MotivationalMessage("c", "Terceira")
        val first = nextMessage(listOf(a, b, c), emptySet())
        assertEquals(a, first.message)
        val changed = listOf(c, a.copy(text = "Editada"), b)
        val second = nextMessage(changed, first.deliveredIds)
        assertEquals(c, second.message)
        val third = nextMessage(listOf(b, c), second.deliveredIds)
        assertEquals(b, third.message)
        assertEquals(c, nextMessage(listOf(c, b), third.deliveredIds).message)
    }

    @Test
    fun localHistoryMergesBySessionAndAggregatesRepeatedExercises() {
        val exercise = Exercise("e", "Supino", MuscleGroup("g", "Peito", true), emptyList(), EquipmentType.Machine, ExerciseCategory.Strength, active = true)
        val workout = Workout("w", "Treino A", 0, 0, 0, true,
            listOf(PlannedExercise("p1", 0, exercise, 1, 8, 12), PlannedExercise("p2", 1, exercise, 1, 8, 12)), null, null)
        val plan = WorkoutPlan("plan", "Ficha", null, false, true, true, true, "w", listOf(workout), "signed")
        val time = "2026-12-22T05:50:00Z"
        val local = WorkoutSession("one", "owner", plan, "w", time, "America/Sao_Paulo", "2026-12-21", 0, 0,
            sets = mapOf("p1" to listOf(RecordedSet(10, "15", true), RecordedSet(8, "20", false)), "p2" to listOf(RecordedSet(12, "18"))), finishedAt = "2026-12-22T06:30:00Z")
        val remote = local.historySummary().copy(localPending = false, syncComplete = true, validation = ValidationStatus.Approved)
        val period = HistoryPeriod(LocalDate.parse("2026-12-21"), LocalDate.parse("2026-12-21"))
        val merged = mergeSessions(listOf(remote), listOf(local), period)
        assertEquals(1, merged.size)
        assertFalse(merged.single().localPending)
        assertEquals(ValidationStatus.Approved, merged.single().validation)
        val trend = mergeExerciseHistory(emptyList(), listOf(local), "e", period).single()
        assertEquals(3L, trend.setCount)
        assertEquals(30L, trend.totalRepetitions)
        assertEquals("20", trend.maxWeightKg)
        assertEquals("15", trend.maxPerSideWeightKg)
        assertEquals("20", trend.maxTotalWeightKg)
        assertEquals("18", trend.unknownWeightKg)
        assertEquals(listOf(true, false), local.historyDetail().exercises.first().sets.map { it.weightPerSide })
        assertTrue(mergeSessions(emptyList(), listOf(local), HistoryPeriod(LocalDate.parse("2026-12-22"))).isEmpty())
    }

    @Test
    fun independentMeasurementsAndFlatChartAreValid() {
        val now = Instant.parse("2026-12-22T15:00:00Z")
        val zone = ZoneId.of("America/Sao_Paulo")
        val today = LocalDate.parse("2026-12-22")
        val weight = measurementFromInput("72,50", "", today, now, zone)!!
        assertEquals("72.5", weight.weightKg)
        assertNull(weight.heightCm)
        val height = measurementFromInput("", "180", today.minusDays(1), now, zone)!!
        assertEquals("180", height.heightCm)
        assertEquals("2026-12-21T15:00:00Z", height.measuredAt)
        assertNull(measurementFromInput("0", "", today, now, zone))
        assertNull(measurementFromInput("70.123", "", today, now, zone))
        assertNull(measurementFromInput("70", "", today.plusDays(1), now, zone))
        val flat = trendScale(listOf(TrendPoint(1, "2026-12-21", 72.0), TrendPoint(2, "2026-12-22", 72.0)))!!
        assertTrue(flat.high > flat.low)
        assertEquals(0f, flat.positions.first().x)
        assertEquals(1f, flat.positions.last().x)
        assertEquals(flat.positions.first().y, flat.positions.last().y)
    }

    @Test
    fun dailyReminderFollowsThreeAmInLocalTimeAcrossDays() {
        val brazil = ZoneId.of("America/Sao_Paulo")
        assertEquals(Instant.parse("2026-12-22T06:00:00Z"), nextReminder(Instant.parse("2026-12-22T05:59:59Z"), brazil).trigger)
        assertEquals(Instant.parse("2026-12-23T06:00:00Z"), nextReminder(Instant.parse("2026-12-22T06:00:00Z"), brazil).trigger)
        val berlin = ZoneId.of("Europe/Berlin")
        val transition = nextReminder(Instant.parse("2026-03-29T00:30:00Z"), berlin)
        assertEquals(3, transition.trigger.atZone(berlin).hour)
        assertEquals(LocalDate.parse("2026-03-29"), transition.day)
    }
}
