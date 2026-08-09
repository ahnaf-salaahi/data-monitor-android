package com.ahnaf.datamonitor.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ahnaf.datamonitor.data.local.ConnectionType

@Entity(
    tableName = "usage_sessions",
    indices = [
        Index(value = ["connectionType", "profileId", "startTime"]),
        Index(value = ["startTime"]),
    ],
)
data class UsageSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val connectionType: ConnectionType,
    val profileId: Long? = null,
    val networkName: String? = null,
    val startTime: Long,
    val endTime: Long? = null,
    val startBytes: Long,
    val endBytes: Long? = null,
    val usedBytes: Long = 0,
)
