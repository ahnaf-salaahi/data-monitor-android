package com.ahnaf.datamonitor.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sim_profiles",
    indices = [Index(value = ["subscriptionId"], unique = true)],
)
data class SimProfile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subscriptionId: Int,
    val slotIndex: Int,
    val carrierName: String,
    val customName: String? = null,
    val enabled: Boolean = true,
)
