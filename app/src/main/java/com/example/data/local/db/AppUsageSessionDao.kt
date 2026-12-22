package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AppUsageSessionDao {
    @Query("SELECT * FROM app_usage_sessions ORDER BY startedAt DESC")
    fun observeSessions(): Flow<List<AppUsageSessionEntity>>

    @Query("SELECT * FROM app_usage_sessions WHERE endedAt IS NULL")
    suspend fun getOpenSessions(): List<AppUsageSessionEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSession(session: AppUsageSessionEntity)

    @Query(
        "UPDATE app_usage_sessions SET durationMillis = :durationMillis, lastActiveAt = :lastActiveAt " +
            "WHERE id = :id AND endedAt IS NULL"
    )
    suspend fun updateHeartbeat(id: String, durationMillis: Long, lastActiveAt: Long)

    @Query(
        "UPDATE app_usage_sessions SET endedAt = :endedAt, durationMillis = :durationMillis, " +
            "lastActiveAt = :endedAt WHERE id = :id AND endedAt IS NULL"
    )
    suspend fun finishSession(id: String, endedAt: Long, durationMillis: Long)
}
