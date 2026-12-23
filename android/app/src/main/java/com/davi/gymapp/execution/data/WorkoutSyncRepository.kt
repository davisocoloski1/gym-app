package com.davi.gymapp.execution.data

import com.davi.gymapp.auth.data.AuthFailure
import com.davi.gymapp.auth.data.AuthIssue
import com.davi.gymapp.auth.data.AuthRepository
import com.davi.gymapp.auth.data.AuthState
import com.davi.gymapp.core.network.networkJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

enum class SyncResult { Done, Retry, AuthenticationRequired }

@Singleton
class WorkoutSyncRepository @Inject constructor(
    private val api: SyncApi,
    private val auth: AuthRepository,
    private val execution: ExecutionRepository,
    private val files: PhotoFiles,
    private val clock: Clock,
) {
    private val mutex = Mutex()

    suspend fun sync(accountId: String): SyncResult = mutex.withLock {
        if (auth.state.value == AuthState.Loading) auth.restore()
        if (!ownsSession(accountId)) return@withLock SyncResult.AuthenticationRequired
        var retry = false
        // Persist completed sessions before uploading their remaining photographs.
        val sessions = execution.sessionsForSync(accountId)
        for (session in sessions.filter { it.finishedAt != null }) {
            if (!ownsSession(accountId)) return@withLock SyncResult.AuthenticationRequired
            if (session.syncBlocked) continue
            try {
                val remote = getOrUploadSession(session)
                applyRemoteSession(session, remote)
                if (remote.syncComplete) execution.completeSync(accountId, session.id, remote.nextWorkoutId)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                val failure = classify(error)
                if (failure.authentication) return@withLock SyncResult.AuthenticationRequired
                execution.updateForSync(accountId, session.id) { it.copy(syncError = failure.message, syncBlocked = !failure.retry) }
                retry = retry || failure.retry
            }
        }

        for (session in execution.sessionsForSync(accountId).sortedBy { it.finishedAt != null }) {
            if (!ownsSession(accountId)) return@withLock SyncResult.AuthenticationRequired
            if (session.finishedAt != null && (!session.remoteStored || session.syncBlocked)) continue
            val selectedIds = session.selectedProofs.map { it.id }.toSet()
            val pending = session.captures.filter { session.needsAnalysis(it.proof) && it.proof.id in selectedIds && it.status == ValidationStatus.Pending && !it.blocked }
            for (photo in pending) {
                if (!ownsSession(accountId)) return@withLock SyncResult.AuthenticationRequired
                val latest = execution.sessionsForSync(accountId).find { it.id == session.id } ?: break
                if (!latest.needsAnalysis(photo.proof) || latest.selectedProofs.none { it.id == photo.proof.id }) continue
                if (photo.retryAt > clock.millis()) {
                    retry = true
                    continue
                }
                try {
                    val response = uploadPhoto(session, photo)
                    val receipt = response.bodyOrThrow()
                    if (receipt.id != photo.proof.id) throw IOException("Unexpected photo receipt")
                    storePhoto(session, receipt, if (receipt.status == ValidationStatus.Pending) retryAt(response.headers()["Retry-After"], 5) else 0)
                    if (receipt.status == ValidationStatus.Pending) retry = true
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    val failure = classify(error)
                    if (failure.authentication) return@withLock SyncResult.AuthenticationRequired
                    execution.updateForSync(accountId, session.id) { current ->
                        current.copy(captures = current.captures.map {
                            if (it.proof.id == photo.proof.id) it.copy(error = failure.message, blocked = !failure.retry, retryAt = failure.retryAt) else it
                        })
                    }
                    retry = retry || failure.retry
                }
            }
            // Final acknowledgement covers both records and all validation results.
            if (session.finishedAt != null && session.remoteStored && !session.syncBlocked) {
                try {
                    val remote = auth.authorized(accountId) { api.session(it, session.id).bodyOrThrow() }
                    applyRemoteSession(session, remote)
                    if (remote.syncComplete) execution.completeSync(accountId, session.id, remote.nextWorkoutId)
                    else if (remote.proofs.any { proof -> proof.status == ValidationStatus.Pending && session.captures.none { it.proof.id == proof.id } }) {
                        execution.updateForSync(accountId, session.id) { it.copy(syncBlocked = true, syncError = "Uma comprovação não está disponível no dispositivo.") }
                    } else if (pending.isEmpty() && session.captures.none { it.blocked }) retry = true
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    val failure = classify(error)
                    if (failure.authentication) return@withLock SyncResult.AuthenticationRequired
                    execution.updateForSync(accountId, session.id) { it.copy(syncError = failure.message, syncBlocked = !failure.retry) }
                    retry = retry || failure.retry
                }
            }
        }
        execution.cleanPhotoFiles()
        if (retry) SyncResult.Retry else SyncResult.Done
    }

    private fun ownsSession(accountId: String): Boolean = (auth.state.value as? AuthState.SignedIn)?.account?.id == accountId

    private suspend fun getOrUploadSession(session: WorkoutSession): RemoteSession {
        if (session.remoteStored) {
            try {
                return auth.authorized(session.accountId) { api.session(it, session.id).bodyOrThrow() }
            } catch (error: HttpException) {
                if (error.code() != 404) throw error
            }
        }
        return auth.authorized(session.accountId) { api.uploadSession(it, SessionUpload.from(session)).bodyOrThrow() }
    }

    private suspend fun uploadPhoto(session: WorkoutSession, photo: LocalPhoto): Response<RemotePhoto> {
        val file = files.confirmed(session.id, photo.proof.id)
        if (!file.isFile) {
            // A receipt can have been committed remotely even if the response or file was lost.
            val response = try {
                auth.authorized(session.accountId) { api.photo(it, photo.proof.id).requireSuccess() }
            } catch (error: HttpException) {
                if (error.code() == 404) throw MissingPhoto()
                throw error
            }
            if (response.bodyOrThrow().status == ValidationStatus.Pending) throw MissingPhoto()
            return response
        }
        val metadata = networkJson.encodeToString(PhotoMetadata.from(session, photo.proof)).toRequestBody("application/json".toMediaType())
        val part = MultipartBody.Part.createFormData("photo", "proof.jpg", file.asRequestBody("image/jpeg".toMediaType()))
        return auth.authorized(session.accountId) { api.uploadPhoto(it, metadata, part).requireSuccess() }
    }

    private suspend fun applyRemoteSession(session: WorkoutSession, remote: RemoteSession) {
        if (remote.id != session.id || remote.proofs.map { it.id }.toSet() != session.selectedProofs.map { it.id }.toSet() ||
            (remote.syncComplete && remote.proofs.any { receipt ->
                receipt.status == ValidationStatus.Pending && session.selectedProofs.any { it.id == receipt.id && session.needsAnalysis(it) }
            })) throw IOException("Unexpected session acknowledgement")
        execution.updateForSync(session.accountId, session.id) { it.copy(remoteStored = true, syncError = null, syncBlocked = false) }
        remote.proofs.filter { it.status != ValidationStatus.Pending }.forEach { storePhoto(session, it, 0) }
    }

    private suspend fun storePhoto(session: WorkoutSession, receipt: RemotePhoto, retryAt: Long) {
        execution.updateForSync(session.accountId, session.id) { current ->
            current.copy(captures = current.captures.map {
                if (it.proof.id == receipt.id) it.copy(status = receipt.status, reason = receipt.reason, retryAt = retryAt, error = null, blocked = false) else it
            })
        }
        if (receipt.status != ValidationStatus.Pending) files.deleteConfirmed(session.id, receipt.id)
    }

    private fun retryAt(value: String?, fallback: Long): Long = clock.millis() + (value?.toLongOrNull()?.coerceIn(1, 86400 * 7L) ?: fallback) * 1000

    private fun classify(error: Exception): SyncFailure = when (error) {
        is AuthFailure -> when (error.issue) {
            AuthIssue.Connection, AuthIssue.Server, AuthIssue.RateLimited -> SyncFailure("Conexão indisponível. Nova tentativa automática.", true)
            else -> SyncFailure("Entre novamente para sincronizar.", false, authentication = true)
        }
        is MissingPhoto -> SyncFailure("Arquivo da fotografia indisponível. Verifique a comprovação.", false)
        is HttpException -> when (error.code()) {
            401 -> SyncFailure("Entre novamente para sincronizar.", false, authentication = true)
            403 -> SyncFailure("O servidor não autorizou a intervenção administrativa. Os registros locais foram preservados.", false)
            409 -> SyncFailure("Conflito com o registro no servidor. Os dados locais foram preservados.", false)
            429 -> {
                val after = error.response()?.headers()?.get("Retry-After")
                if (after == null) SyncFailure("Limite de capturas atingido no servidor.", false)
                else SyncFailure("Limite de análises atingido. Aguardando liberação.", true, retryAt(after, 60))
            }
            408, in 500..599 -> SyncFailure("Serviço temporariamente indisponível. Nova tentativa automática.", true)
            else -> SyncFailure("O servidor não aceitou o registro. Tente novamente.", false)
        }
        is IOException -> SyncFailure("Conexão ou serviço indisponível. Nova tentativa automática.", true)
        else -> SyncFailure("Não foi possível concluir o envio. Tente novamente.", false)
    }

    private data class SyncFailure(val message: String, val retry: Boolean, val retryAt: Long = 0, val authentication: Boolean = false)
    private class MissingPhoto : IOException()
}

private fun <T> Response<T>.requireSuccess(): Response<T> = if (isSuccessful) this else throw HttpException(this)
private fun <T> Response<T>.bodyOrThrow(): T = requireSuccess().body() ?: throw IOException("Empty server response")
