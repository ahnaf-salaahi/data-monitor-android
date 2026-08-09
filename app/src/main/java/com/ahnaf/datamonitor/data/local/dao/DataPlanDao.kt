package com.ahnaf.datamonitor.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import com.ahnaf.datamonitor.data.local.ConnectionType
import com.ahnaf.datamonitor.data.local.entity.DataPlan
import kotlinx.coroutines.flow.Flow

@Dao
interface DataPlanDao {
    @Query(
        """SELECT * FROM data_plans
           WHERE connectionType = :connectionType AND profileId = :profileId AND active = 1
           ORDER BY consuming DESC, priority ASC, startTime ASC LIMIT 1""",
    )
    fun observeActive(connectionType: ConnectionType, profileId: Long): Flow<DataPlan?>

    @Query(
        """SELECT * FROM data_plans
           WHERE connectionType = :connectionType AND profileId = :profileId AND active = 1
           ORDER BY consuming DESC, priority ASC, startTime ASC LIMIT 1""",
    )
    suspend fun getActive(connectionType: ConnectionType, profileId: Long): DataPlan?

    @Query(
        """SELECT * FROM data_plans
           WHERE connectionType = :connectionType AND profileId = :profileId AND active = 1
           ORDER BY consuming DESC, priority ASC, startTime ASC""",
    )
    fun observeActivePlans(connectionType: ConnectionType, profileId: Long): Flow<List<DataPlan>>

    @Query(
        """SELECT * FROM data_plans
           WHERE connectionType = :connectionType AND profileId = :profileId AND active = 1
           ORDER BY consuming DESC, priority ASC, startTime ASC""",
    )
    suspend fun getActivePlans(connectionType: ConnectionType, profileId: Long): List<DataPlan>

    @Query(
        """SELECT * FROM data_plans
           WHERE connectionType = :connectionType AND profileId = :profileId
             AND active = 1 AND consuming = 1 LIMIT 1""",
    )
    suspend fun getConsuming(connectionType: ConnectionType, profileId: Long): DataPlan?

    @Query("SELECT * FROM data_plans ORDER BY startTime DESC")
    fun observeHistory(): Flow<List<DataPlan>>

    @Query(
        """SELECT * FROM data_plans
           WHERE connectionType = :connectionType AND profileId = :profileId
           ORDER BY startTime DESC""",
    )
    fun observeHistoryForProfile(
        connectionType: ConnectionType,
        profileId: Long,
    ): Flow<List<DataPlan>>

    @Query(
        """UPDATE data_plans SET active = 0
           WHERE connectionType = :connectionType AND profileId = :profileId AND active = 1""",
    )
    suspend fun deactivateForProfile(connectionType: ConnectionType, profileId: Long)

    @Query("UPDATE data_plans SET active = 0, consuming = 0 WHERE id = :planId")
    suspend fun archive(planId: Long)

    @Query(
        """UPDATE data_plans
           SET consuming = 1, startingUsageBytes = :baselineBytes, activatedTime = :activatedTime
           WHERE id = :planId AND active = 1""",
    )
    suspend fun activateQueued(planId: Long, baselineBytes: Long, activatedTime: Long)

    @Query(
        """UPDATE data_plans SET consuming = 0
           WHERE connectionType = :connectionType AND profileId = :profileId AND active = 1""",
    )
    suspend fun clearConsuming(connectionType: ConnectionType, profileId: Long)

    @Upsert
    suspend fun upsert(plan: DataPlan): Long

    @Delete
    suspend fun delete(plan: DataPlan)
}
