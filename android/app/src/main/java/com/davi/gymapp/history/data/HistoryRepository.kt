package com.davi.gymapp.history.data

import android.content.Context
import com.davi.gymapp.auth.data.AuthRepository
import com.davi.gymapp.core.network.networkJson
import com.davi.gymapp.execution.data.ExecutionRepository
import com.davi.gymapp.training.data.ExerciseCategory
import com.davi.gymapp.training.data.ExerciseFilter
import com.davi.gymapp.training.data.TrainingRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HistoryRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val api: HistoryApi,
    private val auth: AuthRepository,
    private val training: TrainingRepository,
    private val execution: ExecutionRepository,
) {
    private val preferences = context.getSharedPreferences("pending-measurements", Context.MODE_PRIVATE)
    private val measurementMutex = Mutex()

    fun pendingSessions(account: String) = execution.observePendingSessions(account)

    suspend fun sessions(account: String, period: HistoryPeriod, offset: Int) = auth.authorized(account) {
        api.sessions(it, period.from?.toString(), period.to?.toString(), PAGE_SIZE, offset)
    }

    suspend fun detail(account: String, id: String): SessionDetail = auth.authorized(account) { api.session(it, id) }.toDetail()

    suspend fun exerciseHistory(account: String, id: String, period: HistoryPeriod, offset: Int) = auth.authorized(account) {
        api.exerciseHistory(it, id, period.from?.toString(), period.to?.toString(), PAGE_SIZE, offset)
    }

    suspend fun exercises(account: String, query: String, offset: Int) =
        training.exercises(account, ExerciseFilter(search = query, category = ExerciseCategory.Strength), offset)

    suspend fun measurements(account: String, offset: Int) = auth.authorized(account) { api.measurements(it, PAGE_SIZE, offset) }
    suspend fun latestMeasurements(account: String) = auth.authorized(account) { api.latestMeasurements(it) }

    suspend fun pendingMeasurement(account: String): BodyMeasurement? = withContext(Dispatchers.IO) {
        preferences.getString(account, null)?.let { networkJson.decodeFromString<BodyMeasurement>(it) }
    }

    suspend fun saveMeasurement(account: String, newMeasurement: BodyMeasurement?): BodyMeasurement = withContext(Dispatchers.IO) {
        measurementMutex.withLock {
            val measurement = pendingMeasurement(account) ?: newMeasurement ?: throw IllegalStateException("No pending measurement")
            if (!preferences.edit().putString(account, networkJson.encodeToString(measurement)).commit()) throw IOException("Measurement could not be saved locally")
            try {
                val saved = auth.authorized(account) { api.saveMeasurement(it, measurement) }
                if (saved.id != measurement.id) throw IOException("Unexpected measurement acknowledgement")
                if (!preferences.edit().remove(account).commit()) throw IOException("Measurement acknowledgement could not be saved")
                saved
            } catch (error: HttpException) {
                if (error.code() == 409 || error.code() == 422) preferences.edit().remove(account).commit()
                throw error
            }
        }
    }

    companion object { const val PAGE_SIZE = 30 }
}
