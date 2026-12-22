package com.davi.gymapp.training.data

import com.davi.gymapp.auth.data.AuthRepository
import com.davi.gymapp.core.network.networkJson
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.decodeFromJsonElement
import javax.inject.Inject

enum class PlanKind(
    val query: String,
) {
    Personal("personal"),
    Template("template"),
}

data class ExerciseFilter(
    val search: String = "",
    val muscleGroupId: String? = null,
    val equipmentType: EquipmentType? = null,
    val equipment: String = "",
    val category: ExerciseCategory? = null,
    val includeInactive: Boolean = false,
)

class TrainingRepository
    @Inject
    constructor(
        private val api: TrainingApi,
        private val auth: AuthRepository,
    ) {
        suspend fun groups(
            account: String,
            search: String,
            inactive: Boolean,
            offset: Int,
        ) = auth.authorized(account) {
            api.groups(it, search.trim().ifEmpty { null }, inactive, PAGE_SIZE, offset)
        }

        suspend fun allGroups(
            account: String,
            inactive: Boolean,
        ): List<MuscleGroup> {
            val collected = mutableListOf<MuscleGroup>()
            do {
                val page = groups(account, "", inactive, collected.size)
                collected.addAll(page.items)
            } while (page.items.isNotEmpty() && collected.size < page.total)
            return collected
        }

        suspend fun exercises(
            account: String,
            filter: ExerciseFilter,
            offset: Int,
        ) = auth.authorized(account) {
            api.exercises(
                it,
                filter.search.trim().ifEmpty { null },
                filter.muscleGroupId,
                filter.equipmentType?.query(),
                filter.equipment.trim().ifEmpty { null },
                filter.category?.query(),
                filter.includeInactive,
                PAGE_SIZE,
                offset,
            )
        }

        suspend fun saveGroup(
            account: String,
            id: String?,
            data: MuscleGroupWrite,
        ) = auth.authorized(account) {
            if (id == null) api.createGroup(it, data) else api.updateGroup(it, id, data)
        }

        suspend fun deactivateGroup(
            account: String,
            id: String,
        ) = auth.authorized(account) { api.deactivateGroup(it, id) }

        suspend fun saveExercise(
            account: String,
            id: String?,
            data: ExerciseWrite,
        ) = auth.authorized(account) {
            if (id == null) api.createExercise(it, data) else api.updateExercise(it, id, data)
        }

        suspend fun deactivateExercise(
            account: String,
            id: String,
        ) = auth.authorized(account) { api.deactivateExercise(it, id) }

        suspend fun plans(
            account: String,
            kind: PlanKind,
            search: String,
            offset: Int,
        ) = auth.authorized(account) {
            api.plans(it, kind.query, search.trim().ifEmpty { null }, PAGE_SIZE, offset)
        }

        suspend fun activePlan(account: String): WorkoutPlan? =
            auth.authorized(account) {
                val response = api.activePlan(it)
                if (response == JsonNull) null else networkJson.decodeFromJsonElement<WorkoutPlan>(response)
            }

        suspend fun dailyStatus(account: String, timezone: String): DailyStatus =
            auth.authorized(account) { api.dailyStatus(it, timezone) }

        suspend fun plan(
            account: String,
            id: String,
        ) = auth.authorized(account) { api.plan(it, id) }

        suspend fun savePlan(
            account: String,
            id: String?,
            template: Boolean,
            data: PlanWrite,
        ) = auth.authorized(account) {
            if (id == null) {
                api.createPlan(it, PlanCreate(data.name, data.description, data.workouts, template))
            } else {
                api.updatePlan(it, id, data)
            }
        }

        suspend fun copyPlan(
            account: String,
            id: String,
            name: String?,
        ) = auth.authorized(account) { api.copyPlan(it, id, CopyPlan(name)) }

        suspend fun activatePlan(
            account: String,
            id: String,
        ) = auth.authorized(account) { api.activatePlan(it, id) }

        suspend fun archivePlan(
            account: String,
            id: String,
        ) = auth.authorized(account) { api.archivePlan(it, id) }

        private fun EquipmentType.query() =
            when (this) {
                EquipmentType.Machine -> "machine"
                EquipmentType.FreeWeight -> "free_weight"
                EquipmentType.Bodyweight -> "bodyweight"
                EquipmentType.Other -> "other"
            }

        private fun ExerciseCategory.query() =
            when (this) {
                ExerciseCategory.Strength -> "strength"
                ExerciseCategory.Cardio -> "cardio"
            }

        private companion object {
            const val PAGE_SIZE = 50
        }
    }
