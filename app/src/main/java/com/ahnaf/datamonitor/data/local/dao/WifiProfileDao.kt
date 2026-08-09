package com.ahnaf.datamonitor.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import com.ahnaf.datamonitor.data.local.entity.WifiProfile
import kotlinx.coroutines.flow.Flow

@Dao
interface WifiProfileDao {
    @Query("SELECT * FROM wifi_profiles ORDER BY COALESCE(customName, ssid) COLLATE NOCASE")
    fun observeAll(): Flow<List<WifiProfile>>

    @Query("SELECT * FROM wifi_profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): WifiProfile?

    @Query("SELECT * FROM wifi_profiles WHERE ssid = :ssid LIMIT 1")
    suspend fun getBySsid(ssid: String): WifiProfile?

    @Upsert
    suspend fun upsert(profile: WifiProfile): Long

    @Delete
    suspend fun delete(profile: WifiProfile)
}
