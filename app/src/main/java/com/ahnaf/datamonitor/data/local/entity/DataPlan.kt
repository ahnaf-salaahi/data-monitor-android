package com.ahnaf.datamonitor.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ahnaf.datamonitor.data.local.ConnectionType

@Entity(
    tableName = "data_plans",
    indices = [
        Index(value = ["connectionType", "profileId", "active"]),
        Index(value = ["connectionType", "profileId", "active", "priority"]),
        Index(value = ["startTime"]),
    ],
)
data class DataPlan(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String? = null,
    val connectionType: ConnectionType,
    val profileId: Long,
    val allowanceBytes: Long,
    val bonusBytes: Long = 0,
    val startTime: Long,
    val expiryTime: Long? = null,
    val resetDay: Int? = null,
    val price: Double? = null,
    val startingUsageBytes: Long,
    val active: Boolean = true,
    /** Lower values are consumed first. Users can reorder unfinished packages. */
    val priority: Int = 0,
    /** Only one unfinished package per profile consumes aggregate usage at a time. */
    val consuming: Boolean = true,
    /** Set when a queued package begins consuming; null while queued. */
    val activatedTime: Long? = startTime,
)
