package com.davi.gymapp.execution.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import javax.inject.Singleton

@Entity(tableName = "active_plans")
data class ActivePlanEntity(@PrimaryKey val accountId: String, val payload: String)

@Entity(
    tableName = "workout_sessions",
    indices = [Index(value = ["accountId", "finishedAt"]), Index(value = ["accountId", "trainingDate"])],
)
data class WorkoutSessionEntity(
    @PrimaryKey val id: String,
    val accountId: String,
    val planId: String,
    val trainingDate: String,
    val startedAt: Long,
    val finishedAt: Long?,
    val payload: String,
)

@Entity(tableName = "completed_days", primaryKeys = ["accountId", "trainingDate"])
data class CompletedDayEntity(val accountId: String, val trainingDate: String, val sessionId: String)

@Dao
interface ExecutionDao {
    @Query("SELECT * FROM active_plans WHERE accountId = :accountId")
    suspend fun plan(accountId: String): ActivePlanEntity?

    @Upsert
    suspend fun putPlan(plan: ActivePlanEntity)

    @Query("DELETE FROM active_plans WHERE accountId = :accountId")
    suspend fun deletePlan(accountId: String)

    @Query("SELECT * FROM workout_sessions WHERE accountId = :accountId ORDER BY startedAt DESC")
    fun observeSessions(accountId: String): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM workout_sessions WHERE accountId = :accountId ORDER BY startedAt ASC")
    suspend fun sessions(accountId: String): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_sessions WHERE accountId = :accountId AND id = :id")
    suspend fun session(accountId: String, id: String): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions")
    suspend fun allSessions(): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_sessions WHERE accountId = :accountId AND finishedAt IS NULL LIMIT 1")
    suspend fun inProgress(accountId: String): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions WHERE finishedAt IS NULL")
    suspend fun allInProgress(): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_sessions WHERE accountId = :accountId AND planId = :planId AND finishedAt IS NOT NULL ORDER BY startedAt DESC LIMIT 1")
    suspend fun latestFinished(accountId: String, planId: String): WorkoutSessionEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM workout_sessions WHERE accountId = :accountId AND trainingDate = :date AND finishedAt IS NOT NULL)")
    suspend fun locallyCompleted(accountId: String, date: String): Boolean

    @Query("SELECT * FROM completed_days WHERE accountId = :accountId")
    fun observeCompletedDays(accountId: String): Flow<List<CompletedDayEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM completed_days WHERE accountId = :accountId AND trainingDate = :date)")
    suspend fun remotelyCompleted(accountId: String, date: String): Boolean

    @Upsert
    suspend fun putCompletedDay(day: CompletedDayEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSession(session: WorkoutSessionEntity)

    @Upsert
    suspend fun putSession(session: WorkoutSessionEntity)

    @Query("DELETE FROM workout_sessions WHERE accountId = :accountId AND id = :id AND finishedAt IS NULL")
    suspend fun deleteInProgress(accountId: String, id: String)

    @Query("DELETE FROM workout_sessions WHERE accountId = :accountId AND id = :id AND finishedAt IS NOT NULL")
    suspend fun deleteFinished(accountId: String, id: String)
}

@Database(entities = [ActivePlanEntity::class, WorkoutSessionEntity::class, CompletedDayEntity::class], version = 1)
abstract class ExecutionDatabase : RoomDatabase() {
    abstract fun executionDao(): ExecutionDao
}

@Module
@InstallIn(SingletonComponent::class)
object ExecutionModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): ExecutionDatabase =
        Room.databaseBuilder(context, ExecutionDatabase::class.java, "workout-execution.db").build()
}
