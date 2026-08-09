package com.ahnaf.datamonitor.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import com.ahnaf.datamonitor.data.local.entity.SimProfile
import kotlinx.coroutines.flow.Flow

@Dao
interface SimProfileDao {
    @Query("SELECT * FROM sim_profiles ORDER BY slotIndex ASC")
    fun observeAll(): Flow<List<SimProfile>>

    @Query("SELECT * FROM sim_profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SimProfile?

    @Query("SELECT * FROM sim_profiles WHERE subscriptionId = :subscriptionId LIMIT 1")
    suspend fun getBySubscriptionId(subscriptionId: Int): SimProfile?

    @Upsert
    suspend fun upsert(profile: SimProfile): Long

    @Delete
    suspend fun delete(profile: SimProfile)
}
