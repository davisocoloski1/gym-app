package com.davi.gymapp.execution.data

import androidx.room.withTransaction
import com.davi.gymapp.auth.data.AuthRepository
import com.davi.gymapp.auth.data.AuthState
import com.davi.gymapp.core.network.networkJson
import com.davi.gymapp.training.data.TrainingRepository
import com.davi.gymapp.training.data.WorkoutPlan
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

class ExecutionFailure(message: String) : Exception(message)

data class ExecutionOverview(
    val active: WorkoutSession? = null,
    val completedDays: Set<String> = emptySet(),
    val pendingCount: Int = 0,
    val synchronizedDays: Set<String> = emptySet(),
    val pendingSessions: List<PendingWorkout> = emptyList(),
    val canAdminister: Boolean = false,
)

data class PendingWorkout(val name: String, val date: String, val error: String?, val uploaded: Boolean)

@Singleton
class ExecutionRepository @Inject constructor(
    private val database: ExecutionDatabase,
    private val training: TrainingRepository,
    private val auth: AuthRepository,
    private val clock: Clock,
    private val alarms: RestAlarm,
    private val photos: PhotoFiles,
) {
    private val dao = database.executionDao()
    private val mutex = Mutex()

    fun observe(accountId: String) = combine(dao.observeSessions(accountId), dao.observeCompletedDays(accountId), auth.state) { sessions, remote, authState ->
        val finished = sessions.filter { it.finishedAt != null }
        val active = sessions.firstOrNull { it.finishedAt == null }?.decode()
        ExecutionOverview(
            active = active,
            canAdminister = active != null && canAdminister(active, authState),
            completedDays = finished.map { it.trainingDate }.toSet() + remote.map { it.trainingDate },
            pendingCount = finished.size,
            synchronizedDays = remote.map { it.trainingDate }.toSet() - finished.map { it.trainingDate }.toSet(),
            pendingSessions = finished.map { row ->
                val session = row.decode()
                val error = session.syncError ?: session.captures.firstOrNull { capture ->
                    capture.error != null && session.selectedProofs.any { it.id == capture.proof.id }
                }?.error
                PendingWorkout(session.workout.name, session.trainingDate, error, session.remoteStored)
            },
        )
    }

    fun observePendingSessions(accountId: String) = dao.observeSessions(accountId).map { sessions ->
        sessions.filter { it.finishedAt != null }.map { it.decode() }
    }

    suspend fun completedOn(accountId: String, day: String): Boolean =
        dao.locallyCompleted(accountId, day) || dao.remotelyCompleted(accountId, day)

    suspend fun cachedPlan(accountId: String): WorkoutPlan? = mutex.withLock { effectivePlan(accountId) }

    suspend fun refreshPlan(accountId: String): WorkoutPlan? {
        val plan = training.activePlan(accountId)
        return mutex.withLock {
            requireSignedIn(accountId)
            if (plan == null) dao.deletePlan(accountId)
            else dao.putPlan(ActivePlanEntity(accountId, networkJson.encodeToString(plan)))
            effectivePlan(accountId)
        }
    }

    suspend fun refreshDaily(accountId: String) {
        val daily = training.dailyStatus(accountId, ZoneId.systemDefault().id)
        mutex.withLock {
            requireSignedIn(accountId)
            if (!daily.canStart && daily.sessionId != null) {
                dao.putCompletedDay(CompletedDayEntity(accountId, daily.trainingDate, daily.sessionId))
            }
        }
    }

    suspend fun invalidatePlan(accountId: String) = mutex.withLock { dao.deletePlan(accountId) }

    private suspend fun effectivePlan(accountId: String): WorkoutPlan? {
        val plan = dao.plan(accountId)?.let { networkJson.decodeFromString<WorkoutPlan>(it.payload) } ?: return null
        val latest = dao.latestFinished(accountId, plan.id)?.decode() ?: return plan
        return latest.nextWorkoutId(plan)?.let { plan.copy(nextWorkoutId = it) } ?: plan
    }

    suspend fun start(accountId: String, workoutId: String) = mutex.withLock {
        database.withTransaction {
            requireSignedIn(accountId)
            if (dao.inProgress(accountId) != null) throw ExecutionFailure("Já existe um treino em andamento.")
            val now = clock.instant()
            val zone = ZoneId.systemDefault()
            val date = trainingDate(now, zone)
            if (dao.locallyCompleted(accountId, date) || dao.remotelyCompleted(accountId, date)) {
                throw ExecutionFailure("Você já concluiu um treino neste dia de treino.")
            }
            val plan = effectivePlan(accountId) ?: throw ExecutionFailure("Obtenha sua ficha ativa com internet primeiro.")
            val workout = plan.workouts.find { it.id == workoutId }
            if (!plan.active || !plan.hasCardio || plan.signedPlan.isNullOrBlank() || workout?.complete != true) {
                throw ExecutionFailure("O planejamento selecionado está incompleto ou indisponível.")
            }
            val session = WorkoutSession(
                id = UUID.randomUUID().toString(),
                accountId = accountId,
                plan = plan,
                workoutId = workoutId,
                startedAt = now.toString(),
                timezone = zone.id,
                trainingDate = date,
                restSetsSeconds = workout.restSets,
                restExercisesSeconds = workout.restExercises,
                administratorAtStart = (auth.state.value as? AuthState.SignedIn)?.account?.role == "admin",
            )
            dao.insertSession(session.entity())
        }
    }

    suspend fun recordSet(accountId: String, exerciseId: String, index: Int?, value: RecordedSet) = change(accountId) { session ->
        val planned = session.workout.exercises.find { it.id == exerciseId } ?: throw ExecutionFailure("Exercício indisponível.")
        val previous = session.sets[exerciseId].orEmpty()
        val recorded = previous.toMutableList()
        if (index == null) {
            if (session.cardio != null) throw ExecutionFailure("Remova o registro do cardio para acrescentar séries.")
            recorded.add(value)
        } else {
            if (index !in recorded.indices) throw ExecutionFailure("Série indisponível.")
            recorded[index] = value
        }
        val updated = session.copy(
            sets = session.sets + (exerciseId to recorded),
            activeExerciseId = if (index == null) exerciseId else session.activeExerciseId,
        )
        if (index != null) updated else {
            val betweenExercises = recorded.size >= (planned.sets ?: Int.MAX_VALUE)
            val kind = if (betweenExercises) RestKind.Exercises else RestKind.Sets
            val seconds = if (betweenExercises) session.restExercisesSeconds else session.restSetsSeconds
            updated.copy(
                rest = RestTimer.start(kind, seconds, clock.millis()),
            )
        }
    }

    suspend fun removeSet(accountId: String, exerciseId: String, index: Int) = change(accountId) { session ->
        val sets = session.sets[exerciseId].orEmpty().toMutableList()
        if (index !in sets.indices) throw ExecutionFailure("Série indisponível.")
        sets.removeAt(index)
        val updated = session.copy(sets = session.sets + (exerciseId to sets))
        if (session.isExerciseComplete(exerciseId) && !updated.isExerciseComplete(exerciseId)) {
            updated.copy(activeExerciseId = exerciseId)
        } else updated
    }

    suspend fun recordActivity(accountId: String, warmup: Boolean, value: RecordedActivity?) = change(accountId) { session ->
        if (value != null && (value.durationSeconds <= 0 || (value.distanceMeters ?: 0) < 0)) {
            throw ExecutionFailure("Informe uma duração e distância válidas.")
        }
        val updated = if (warmup) {
            if (session.workout.warmup == null || (value?.durationSeconds ?: 0) > 600) {
                throw ExecutionFailure("O aquecimento planejado permite até 10 minutos.")
            }
            if (value != null && session.warmup == null && (session.hasStrengthResults || session.cardio != null)) {
                throw ExecutionFailure("Registre o aquecimento antes da musculação.")
            }
            session.copy(warmup = value)
        } else {
            if (session.workout.cardio == null || (value != null && ((!session.strengthGoalAccepted && !canAdminister(session)) || value.distanceMeters == null))) {
                throw ExecutionFailure("Registre o cardio após atingir 75% da musculação e informe a distância.")
            }
            session.copy(cardio = value)
        }
        if (!updated.activityDurationValid(clock.instant())) throw ExecutionFailure("A duração das atividades excede o tempo da sessão.")
        updated
    }

    suspend fun configureRest(accountId: String, kind: RestKind, seconds: Int) = change(accountId) { session ->
        if (seconds !in 0..kind.limit) throw ExecutionFailure("Informe um descanso entre 0 e ${kind.limit} segundos.")
        val updated = if (kind == RestKind.Sets) session.copy(restSetsSeconds = seconds) else session.copy(restExercisesSeconds = seconds)
        if (updated.rest?.kind == kind && !updated.rest.finished) {
            val running = RestTimer.start(kind, seconds, clock.millis())
            updated.copy(rest = if (updated.rest.deadlineMillis == null) running?.pause(clock.millis()) else running)
        } else updated
    }

    suspend fun pauseRest(accountId: String) = change(accountId) { session ->
        session.copy(rest = session.rest?.pause(clock.millis()))
    }

    suspend fun resumeRest(accountId: String) = change(accountId) { session ->
        val rest = session.rest
        if (rest == null || rest.finished || rest.deadlineMillis != null) session else session.copy(rest = rest.resume(clock.millis()))
    }

    suspend fun restartRest(accountId: String) = change(accountId) { session ->
        val rest = session.rest ?: return@change session
        val seconds = if (rest.kind == RestKind.Sets) session.restSetsSeconds else session.restExercisesSeconds
        session.copy(rest = RestTimer.start(rest.kind, seconds, clock.millis()))
    }

    suspend fun skipRest(accountId: String) = change(accountId) { it.copy(rest = null) }

    suspend fun notificationRestAction(accountId: String, sessionId: String, timerId: String, action: String) = mutex.withLock {
        if (auth.localReminderOwner() != accountId) return@withLock
        val session = dao.inProgress(accountId)?.decode() ?: return@withLock
        val rest = session.rest ?: return@withLock
        if (session.id != sessionId || rest.id != timerId || rest.finished) return@withLock
        val now = clock.millis()
        if (rest.remainingAt(now) == 0L) {
            saveChanged(session, session.copy(rest = rest.copy(deadlineMillis = null, remainingMillis = 0)))
            alarms.vibrate()
            return@withLock
        }
        val updated = when (action) {
            "pause" -> if (rest.deadlineMillis != null) rest.pause(now) else return@withLock
            "resume" -> if (rest.deadlineMillis == null) rest.resume(now) else return@withLock
            "skip" -> null
            "restart" -> RestTimer.start(rest.kind, rest.durationSeconds, now)
            else -> return@withLock
        }
        saveChanged(session, session.copy(rest = updated))
    }

    suspend fun pauseOnAccountChange(accountId: String) = mutex.withLock {
        val session = dao.inProgress(accountId)?.decode() ?: return@withLock
        if (session.rest?.deadlineMillis != null) saveChanged(session, session.copy(rest = session.rest.pause(clock.millis())))
    }

    suspend fun setAdministrativeMode(accountId: String, enabled: Boolean) = change(accountId) { session ->
        requireAdministrator(session)
        session.copy(administrativeMode = enabled, administratorAtStart = true)
    }

    suspend fun decideProof(accountId: String, kind: ProofKind, exerciseId: String?, decision: AdministrativeDecision?, reason: String?) = change(accountId) { session ->
        requireAdministrator(session)
        if ((kind to exerciseId) !in session.requiredProofs || decision == AdministrativeDecision.Incomplete) throw ExecutionFailure("Comprovação indisponível.")
        if (decision in setOf(AdministrativeDecision.ManualApproval, AdministrativeDecision.AcceptResult) &&
            session.selectedPhoto(kind, exerciseId)?.status !in setOf(ValidationStatus.Rejected, ValidationStatus.Inconclusive)) {
            throw ExecutionFailure("Aguarde um resultado definitivo da IA.")
        }
        val actions = session.administrativeActions.filterNot { it.kind == kind.name.lowercase() && it.plannedExerciseId == exerciseId }
        session.copy(administrativeActions = actions + listOfNotNull(decision?.let { action(kind.name.lowercase(), exerciseId, it, reason) }), administratorAtStart = true)
    }

    suspend fun setCompletionExceptions(accountId: String, strength: Boolean, cardio: Boolean, waivePhotos: Boolean, reason: String?) = change(accountId) { session ->
        requireAdministrator(session)
        val actions = session.administrativeActions.filterNot { it.kind in setOf("strength_goal", "cardio_goal") }.toMutableList()
        if (strength && !session.strengthComplete) actions += action("strength_goal", null, AdministrativeDecision.Incomplete, reason)
        if (cardio && !session.cardioComplete) actions += action("cardio_goal", null, AdministrativeDecision.Incomplete, reason)
        if (waivePhotos) {
            session.requiredProofs.forEach { (kind, id) ->
                if (session.selectedPhoto(kind, id)?.status != ValidationStatus.Approved && session.intervention(kind, id) == null) {
                    actions += action(kind.name.lowercase(), id, AdministrativeDecision.Waived, reason)
                }
            }
        }
        session.copy(administrativeActions = actions, administratorAtStart = true)
    }

    private fun action(kind: String, id: String?, decision: AdministrativeDecision, reason: String?, at: Instant = clock.instant()) =
        AdministrativeAction(kind, id, decision, at.toString(), reason?.trim()?.takeIf { it.isNotEmpty() }?.take(300))

    suspend fun finish(accountId: String, waitForOnline: Boolean = false) = withContext(Dispatchers.IO) {
        change(accountId) { session ->
            val now = clock.instant()
            if (session.administrativeMode || session.administrativeActions.isNotEmpty()) requireAdministrator(session)
            if (!session.recordingValidAt(now)) throw ExecutionFailure("Conclua as metas e as comprovações obrigatórias.")
            if (waitForOnline && auth.state.value is AuthState.SignedIn && session.awaitingInitialAnalysis) {
                throw ExecutionFailure("Aguarde a primeira análise das fotografias.")
            }
            val selectedIds = session.selectedProofs.map { it.id }.toSet()
            if (session.captures.any { session.needsAnalysis(it.proof) && it.proof.id in selectedIds && it.status == ValidationStatus.Pending && !photos.confirmed(session.id, it.proof.id).isFile }) {
                throw ExecutionFailure("Há uma fotografia pendente sem arquivo. Tente sincronizá-la ou capture novamente.")
            }
            val actions = session.administrativeActions.filter { item ->
                when (item.kind) {
                    "strength_goal" -> !session.strengthComplete
                    "cardio_goal" -> !session.cardioComplete
                    else -> session.requiredProofs.any { (kind, id) -> kind.name.lowercase() == item.kind && id == item.plannedExerciseId }
                }
            }.toMutableList()
            if (session.administrativeMode) session.requiredProofs.forEach { (kind, id) ->
                if (session.selectedPhoto(kind, id)?.status != ValidationStatus.Approved && session.intervention(kind, id) == null) {
                    actions += action(kind.name.lowercase(), id, AdministrativeDecision.Waived, null, now)
                }
            }
            session.copy(finishedAt = now.toString(), rest = null, proofs = session.selectedProofs, administrativeActions = actions)
        }
    }

    suspend fun recordProof(accountId: String, sessionId: String, proof: PhotoProof) = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireOwner(accountId)
            val session = dao.inProgress(accountId)?.decode() ?: throw ExecutionFailure("Nenhum treino em andamento.")
            if (session.id != sessionId) throw ExecutionFailure("O treino da captura não está mais em andamento.")
            if (session.captures.any { it.proof.id == proof.id }) return@withLock
            val key = proof.kind to proof.plannedExerciseId
            val captured = Instant.parse(proof.capturedAt)
            if (!session.canCapture(proof.kind, proof.plannedExerciseId) || captured.isBefore(Instant.parse(session.startedAt)) || captured.isAfter(clock.instant())) {
                throw ExecutionFailure("A comprovação não corresponde ao progresso do treino ou atingiu o limite de tentativas.")
            }
            photos.confirm(session.id, proof.id)
            val updated = session.copy(
                proofs = session.proofs.filterNot { (it.kind to it.plannedExerciseId) == key } + proof,
                captures = session.captures + LocalPhoto(proof),
            )
            try {
                dao.putSession(updated.entity())
            } catch (error: Exception) {
                // Keep the draft recoverable if persistence fails. The sync worker never sees an unregistered capture.
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    if (dao.inProgress(accountId)?.decode()?.captures?.none { it.proof.id == proof.id } != false) {
                        photos.confirmed(session.id, proof.id).renameTo(photos.draft(session.id, proof.id))
                    }
                }
                throw error
            }
        }
    }

    suspend fun cancel(accountId: String) = mutex.withLock {
        requireOwner(accountId)
        val session = dao.inProgress(accountId)?.decode() ?: return@withLock
        if (!session.canCancel) throw ExecutionFailure("O treino já atingiu o mínimo de 75%.")
        dao.deleteInProgress(accountId, session.id)
        alarms.cancel(session.id)
        withContext(Dispatchers.IO) { photos.deleteSession(session.id) }
    }

    suspend fun sessionsForSync(accountId: String): List<WorkoutSession> = mutex.withLock { dao.sessions(accountId).map { it.decode() } }

    suspend fun updateForSync(accountId: String, sessionId: String, update: (WorkoutSession) -> WorkoutSession) = mutex.withLock {
        val current = dao.session(accountId, sessionId)?.decode() ?: return@withLock
        val changed = update(current)
        if (current != changed) dao.putSession(changed.entity())
    }

    suspend fun clearSyncFailures(accountId: String) = mutex.withLock {
        requireSignedIn(accountId)
        database.withTransaction {
            dao.sessions(accountId).forEach { row ->
                val session = row.decode()
                dao.putSession(session.copy(syncBlocked = false, syncError = null,
                    captures = session.captures.map { it.copy(blocked = false, error = null) }).entity())
            }
        }
    }

    suspend fun completeSync(accountId: String, sessionId: String, nextWorkoutId: String?) = mutex.withLock {
        val session = dao.session(accountId, sessionId)?.decode() ?: return@withLock
        if (session.finishedAt == null) return@withLock
        if (!withContext(Dispatchers.IO) { photos.deleteSession(sessionId) }) throw java.io.IOException("Photo cleanup failed")
        database.withTransaction {
            dao.putCompletedDay(CompletedDayEntity(accountId, session.trainingDate, session.id))
            val active = dao.plan(accountId)?.let { networkJson.decodeFromString<WorkoutPlan>(it.payload) }
            if (active?.id == session.plan.id && nextWorkoutId != null && active.workouts.any { it.id == nextWorkoutId }) {
                dao.putPlan(ActivePlanEntity(accountId, networkJson.encodeToString(active.copy(nextWorkoutId = nextWorkoutId))))
            }
            dao.deleteFinished(accountId, sessionId)
        }
    }

    suspend fun cleanPhotoFiles() = mutex.withLock {
        val sessions = dao.allSessions().map { it.decode() }
        withContext(Dispatchers.IO) { photos.cleanOrphans(sessions, clock.millis()) }
    }

    suspend fun expireRest(accountId: String, sessionId: String, timerId: String) = mutex.withLock {
        if (auth.localReminderOwner() != accountId) return@withLock
        val session = dao.inProgress(accountId)?.decode() ?: return@withLock
        val rest = session.rest ?: return@withLock
        if (session.id != sessionId || rest.id != timerId || rest.deadlineMillis == null) return@withLock
        if (rest.remainingAt(clock.millis()) > 0) {
            alarms.update(session)
            return@withLock
        }
        saveChanged(session, session.copy(rest = rest.copy(deadlineMillis = null, remainingMillis = 0)))
        alarms.vibrate()
    }

    suspend fun restoreAlarms() = mutex.withLock {
        val owner = auth.localReminderOwner()
        dao.allInProgress().map { it.decode() }.forEach { session ->
            if (session.accountId != owner) {
                if (session.rest?.deadlineMillis != null) saveChanged(session, session.copy(rest = session.rest.pause(clock.millis())))
                return@forEach
            }
            val rest = session.rest
            if (rest?.deadlineMillis != null && rest.remainingAt(clock.millis()) == 0L) {
                saveChanged(session, session.copy(rest = rest.copy(deadlineMillis = null, remainingMillis = 0)))
                alarms.vibrate()
            } else if (rest?.deadlineMillis != null) alarms.update(session)
        }
    }

    private suspend fun change(accountId: String, operation: (WorkoutSession) -> WorkoutSession) = mutex.withLock {
        requireOwner(accountId)
        val session = dao.inProgress(accountId)?.decode() ?: throw ExecutionFailure("Nenhum treino em andamento.")
        saveChanged(session, operation(session))
    }

    private suspend fun saveChanged(previous: WorkoutSession, updated: WorkoutSession) {
        if (previous == updated) return
        // Only one countdown can be running on the device. Other accounts retain paused state.
        if (updated.rest?.deadlineMillis != null && updated.rest != previous.rest) {
            val paused = database.withTransaction {
                val pausedIds = mutableListOf<String>()
                dao.allInProgress().filter { it.id != updated.id }.forEach { row ->
                    val other = row.decode()
                    if (other.rest?.deadlineMillis != null) {
                        dao.putSession(other.copy(rest = other.rest.pause(clock.millis())).entity())
                        pausedIds.add(other.id)
                    }
                }
                dao.putSession(updated.entity())
                pausedIds
            }
            paused.forEach(alarms::cancel)
        } else dao.putSession(updated.entity())
        if (previous.rest != updated.rest) alarms.update(updated)
    }

    private fun requireSignedIn(accountId: String) {
        val state = auth.state.value
        if (state !is AuthState.SignedIn || state.account.id != accountId || state.sessionExpiresAt <= clock.millis()) {
            throw ExecutionFailure("Entre novamente para iniciar outro treino.")
        }
    }

    private fun requireOwner(accountId: String) {
        val allowed = when (val state = auth.state.value) {
            is AuthState.SignedIn -> state.account.id == accountId
            is AuthState.SignedOut -> state.previousUserId == accountId
            AuthState.Loading -> false
        }
        if (!allowed) throw ExecutionFailure("Entre com a conta proprietária do treino.")
    }

    private fun WorkoutSessionEntity.decode(): WorkoutSession = networkJson.decodeFromString(payload)

    private fun canAdminister(session: WorkoutSession, state: AuthState = auth.state.value): Boolean = when (state) {
        is AuthState.SignedIn -> state.account.id == session.accountId && state.account.role == "admin"
        is AuthState.SignedOut -> state.previousUserId == session.accountId && session.administratorAtStart
        AuthState.Loading -> false
    }

    private fun requireAdministrator(session: WorkoutSession) {
        if (!canAdminister(session)) throw ExecutionFailure("Esta ação requer uma conta administrativa.")
    }

    private fun WorkoutSession.entity() = WorkoutSessionEntity(
        id, accountId, plan.id, trainingDate, Instant.parse(startedAt).toEpochMilli(),
        finishedAt?.let { Instant.parse(it).toEpochMilli() }, networkJson.encodeToString(this),
    )
}
