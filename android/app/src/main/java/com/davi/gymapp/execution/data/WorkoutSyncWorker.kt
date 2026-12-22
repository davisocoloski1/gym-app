package com.davi.gymapp.execution.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WorkoutSyncDependencies {
    fun workoutSyncRepository(): WorkoutSyncRepository
}

class WorkoutSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val account = inputData.getString(ACCOUNT_KEY) ?: return Result.failure()
        val repository = EntryPointAccessors.fromApplication(applicationContext, WorkoutSyncDependencies::class.java).workoutSyncRepository()
        return try {
            when (repository.sync(account)) {
                SyncResult.Done, SyncResult.AuthenticationRequired -> Result.success()
                SyncResult.Retry -> Result.retry()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object { const val ACCOUNT_KEY = "account_id" }
}

@Singleton
class WorkoutSyncCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: WorkoutSyncRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun hasNetwork(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        return manager.getNetworkCapabilities(network)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    fun request(accountId: String) {
        val request = OneTimeWorkRequestBuilder<WorkoutSyncWorker>()
            .setInputData(workDataOf(WorkoutSyncWorker.ACCOUNT_KEY to accountId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("workout-sync-$accountId", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        // Start immediately when a network is present; the durable worker handles interruptions and retries.
        if (hasNetwork()) {
            scope.launch {
                try {
                    repository.sync(accountId)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // The persisted work remains responsible for retrying.
                }
            }
        }
    }
}
