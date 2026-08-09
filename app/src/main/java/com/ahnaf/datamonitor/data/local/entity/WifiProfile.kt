package com.ahnaf.datamonitor.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "wifi_profiles",
    indices = [Index(value = ["ssid"], unique = true)],
)
data class WifiProfile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ssid: String,
    val customName: String? = null,
    val unlimited: Boolean = false,
    val quotaBytes: Long? = null,
    val resetDay: Int? = null,
    val price: Double? = null,
    val enabled: Boolean = true,
)
