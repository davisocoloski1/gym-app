package com.davi.gymapp.execution.data

import com.davi.gymapp.training.data.EquipmentType
import com.davi.gymapp.training.data.Exercise
import com.davi.gymapp.training.data.ExerciseCategory
import com.davi.gymapp.training.data.MuscleGroup
import com.davi.gymapp.training.data.PlannedExercise
import com.davi.gymapp.training.data.Workout
import com.davi.gymapp.training.data.WorkoutPlan
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoSyncRulesTest {
    private val exercise = Exercise("e", "Supino", MuscleGroup("g", "Peito", true), emptyList(), EquipmentType.Machine, ExerciseCategory.Strength, active = true)
    private val workout = Workout("w", "A", 0, 60, 120, true, listOf(PlannedExercise("p", 0, exercise, 1, 8, 12)), null, null)
    private val plan = WorkoutPlan("plan", "Ficha", null, false, true, true, true, "w", listOf(workout), "signed")
    private val start = "2026-12-22T12:00:00Z"
    private val end = "2026-12-22T12:20:00Z"
    private val session = WorkoutSession("session", "account", plan, "w", start, "UTC", "2026-12-22", 60, 120,
        sets = mapOf("p" to listOf(RecordedSet(10, "20"))))

    @Test
    fun addingExtraSeriesDoesNotRequireAnotherPhoto() {
        val proof = PhotoProof("one", ProofKind.Exercise, "p", end)
        val captured = session.copy(proofs = listOf(proof), captures = listOf(LocalPhoto(proof, ValidationStatus.Approved)))
        val extra = captured.copy(sets = mapOf("p" to List(3) { RecordedSet(10, "20") }))
        assertTrue(extra.proofAccepted(ProofKind.Exercise, "p"))
        assertFalse(extra.canCapture(ProofKind.Exercise, "p"))
        assertTrue(extra.readyForGymPhoto)
        assertEquals(1, extra.photoCount(ProofKind.Exercise, "p"))
    }

    @Test
    fun rejectedRequiresRetakeUntilFifthAndPendingAllowsOfflineFinish() {
        val captures = List(5) { index -> LocalPhoto(PhotoProof("photo-$index", ProofKind.Exercise, "p", end), ValidationStatus.Rejected) }
        val first = session.copy(proofs = listOf(captures.first().proof), captures = captures.take(1))
        assertTrue(first.canCapture(ProofKind.Exercise, "p"))
        assertFalse(first.readyForGymPhoto)
        val exhausted = first.copy(proofs = listOf(captures.last().proof), captures = captures)
        assertFalse(exhausted.canCapture(ProofKind.Exercise, "p"))
        assertTrue(exhausted.readyForGymPhoto)
        val gym = PhotoProof("gym", ProofKind.Gym, null, end)
        val ready = exhausted.copy(proofs = exhausted.proofs + gym, captures = exhausted.captures + LocalPhoto(gym))
        assertTrue(ready.canFinish)
        assertFalse(ready.copy(captures = ready.captures.dropLast(1) + LocalPhoto(gym, blocked = true)).canFinish)
    }

    @Test
    fun uploadsOnlySelectedRequiredProofsWithStablePayload() {
        val old = PhotoProof("old", ProofKind.Exercise, "p", end)
        val chosen = old.copy(id = "chosen")
        val gym = PhotoProof("gym", ProofKind.Gym, null, end)
        val finalized = session.copy(proofs = listOf(chosen, gym), captures = listOf(LocalPhoto(old, ValidationStatus.Rejected), LocalPhoto(chosen), LocalPhoto(gym)), finishedAt = end)
        val request = SessionUpload.from(finalized)
        assertEquals(listOf("chosen", "gym"), request.proofs.map { it.id })
        val updated = finalized.copy(remoteStored = true, captures = finalized.captures.map { it.copy(status = ValidationStatus.Approved) })
        assertEquals(Json.encodeToString(request), Json.encodeToString(SessionUpload.from(updated)))
        val oldJson = Json.encodeToString(session)
        assertTrue(Json.decodeFromString<WorkoutSession>(oldJson).captures.isEmpty())
        assertEquals(null, Json.decodeFromString<WorkoutSession>(oldJson).sets.getValue("p").single().weightPerSide)
        val perSide = finalized.copy(sets = mapOf("p" to listOf(RecordedSet(8, "30", true))))
        val restored = Json.decodeFromString<WorkoutSession>(Json.encodeToString(perSide))
        assertEquals(true, SessionUpload.from(restored).exercises.single().sets.single().weightPerSide)
    }
}
