package com.davi.gymapp.training.data

import com.davi.gymapp.auth.data.AuthApi
import com.davi.gymapp.auth.data.AuthRepository
import com.davi.gymapp.auth.data.AuthState
import com.davi.gymapp.auth.data.SessionStore
import com.davi.gymapp.auth.data.StoredSession
import com.davi.gymapp.core.network.GymApi
import com.davi.gymapp.core.network.createAuthHttpClient
import com.davi.gymapp.core.network.createRetrofit
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import retrofit2.HttpException
import java.time.Clock
import java.util.UUID

class LocalTrainingBackendTest {
    @Test
    fun `admin catalog and personal planning use the real API and enforce permissions`() =
        runBlocking {
            val url = System.getenv("GYM_TEST_AUTH_BACKEND_URL")
            val adminEmail = System.getenv("GYM_TEST_ADMIN_EMAIL")
            val adminPassword = System.getenv("GYM_TEST_ADMIN_PASSWORD")
            assumeTrue(!url.isNullOrBlank() && !adminEmail.isNullOrBlank() && !adminPassword.isNullOrBlank())
            val retrofit = createRetrofit(checkNotNull(url), createAuthHttpClient(OkHttpClient()))

            fun auth(): AuthRepository {
                val store =
                    object : SessionStore {
                        private var data: StoredSession? = null

                        override fun read() = data

                        override fun write(session: StoredSession?) {
                            data = session
                        }
                    }
                return AuthRepository(retrofit.create(AuthApi::class.java), retrofit.create(GymApi::class.java), store, Clock.systemUTC())
            }
            val admin = auth()
            val user = auth()
            admin.login(checkNotNull(adminEmail), checkNotNull(adminPassword))
            user.register("Android training", "android-${UUID.randomUUID()}@example.com", "Test-password123!")
            val adminId = (admin.state.value as AuthState.SignedIn).account.id
            val userId = (user.state.value as AuthState.SignedIn).account.id
            val api = retrofit.create(TrainingApi::class.java)
            val catalog = TrainingRepository(api, admin)
            val plans = TrainingRepository(api, user)
            val suffix = UUID.randomUUID().toString()
            assertNull(plans.activePlan(userId))
            val group = catalog.saveGroup(adminId, null, MuscleGroupWrite("Grupo $suffix"))
            val exercise =
                catalog.saveExercise(
                    adminId,
                    null,
                    ExerciseWrite("Força $suffix", group.id, equipmentType = EquipmentType.Machine, category = ExerciseCategory.Strength),
                )
            val cardio =
                catalog.saveExercise(
                    adminId,
                    null,
                    ExerciseWrite("Cardio $suffix", group.id, equipmentType = EquipmentType.Machine, category = ExerciseCategory.Cardio),
                )
            assertEquals(
                exercise.id,
                plans
                    .exercises(
                        userId,
                        ExerciseFilter(
                            search = suffix,
                            category = ExerciseCategory.Strength,
                            muscleGroupId = group.id,
                            equipmentType = EquipmentType.Machine,
                        ),
                        0,
                    ).items
                    .single()
                    .id,
            )
            assertEquals(
                group.id,
                plans
                    .groups(userId, suffix, false, 0)
                    .items
                    .single()
                    .id,
            )
            try {
                plans.saveGroup(userId, null, MuscleGroupWrite("Não autorizado"))
                error("Expected HTTP 403")
            } catch (error: HttpException) {
                assertEquals(403, error.code())
            }

            val workout =
                WorkoutWrite(
                    name = "A",
                    exercises = listOf(PlannedExerciseWrite(exerciseId = exercise.id, sets = 3)),
                    cardio = CardioWrite(cardio.id, 600, 1000),
                )
            val template = catalog.savePlan(adminId, null, true, PlanWrite("Padrão $suffix", null, listOf(workout)))
            assertTrue(template.template && template.complete)
            assertEquals(
                template.id,
                plans
                    .plans(userId, PlanKind.Template, suffix, 0)
                    .items
                    .single()
                    .id,
            )
            val copied = plans.copyPlan(userId, template.id, "Minha ficha")
            assertTrue(copied.active && copied.complete)
            assertNotEquals(template.workouts.single().id, copied.workouts.single().id)
            val active = checkNotNull(plans.activePlan(userId))
            assertNotNull(active.signedPlan)
            assertEquals(copied.id, active.id)
            val draft = PlanDraft.from(copied)
            val edited = plans.savePlan(userId, copied.id, false, draft.copy(name = "Editada").toWrite())
            assertEquals(
                copied.workouts
                    .single()
                    .exercises
                    .single()
                    .id,
                edited.workouts
                    .single()
                    .exercises
                    .single()
                    .id,
            )
            val incomplete = plans.savePlan(userId, null, false, PlanWrite("Incompleta", null, emptyList()))
            assertFalse(incomplete.complete)
            assertTrue(plans.activatePlan(userId, incomplete.id).active)
            plans.archivePlan(userId, incomplete.id)
            assertNull(plans.activePlan(userId))
            catalog.deactivateExercise(adminId, exercise.id)
            assertTrue(plans.exercises(userId, ExerciseFilter(search = suffix, category = ExerciseCategory.Strength), 0).items.isEmpty())
            assertFalse(
                plans
                    .plan(userId, copied.id)
                    .workouts
                    .single()
                    .exercises
                    .single()
                    .exercise.active,
            )
            assertFalse(
                catalog
                    .exercises(
                        adminId,
                        ExerciseFilter(search = suffix, category = ExerciseCategory.Strength, includeInactive = true),
                        0,
                    ).items
                    .single()
                    .active,
            )
            user.logout()
            admin.logout()
        }
}
