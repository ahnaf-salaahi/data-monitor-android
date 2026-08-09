package com.ahnaf.datamonitor.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import com.ahnaf.datamonitor.data.local.ConnectionType
import com.ahnaf.datamonitor.data.local.entity.UsageSession
import kotlinx.coroutines.flow.Flow

@Dao
interface UsageSessionDao {
    @Query("SELECT * FROM usage_sessions ORDER BY startTime DESC")
    fun observeAll(): Flow<List<UsageSession>>

    @Query(
        """SELECT * FROM usage_sessions
           WHERE connectionType = :connectionType
             AND (profileId = :profileId OR (profileId IS NULL AND :profileId IS NULL))
           ORDER BY startTime DESC""",
    )
    fun observeForProfile(
        connectionType: ConnectionType,
        profileId: Long?,
    ): Flow<List<UsageSession>>

    @Query("SELECT * FROM usage_sessions WHERE endTime IS NULL ORDER BY startTime DESC LIMIT 1")
    suspend fun getOpenSession(): UsageSession?

    @Query(
        """SELECT COALESCE(SUM(usedBytes), 0) FROM usage_sessions
           WHERE connectionType = :connectionType AND profileId = :profileId AND endTime IS NOT NULL""",
    )
    suspend fun sumClosedUsage(connectionType: ConnectionType, profileId: Long): Long

    @Upsert
    suspend fun upsert(session: UsageSession): Long

    @Delete
    suspend fun delete(session: UsageSession)
}
