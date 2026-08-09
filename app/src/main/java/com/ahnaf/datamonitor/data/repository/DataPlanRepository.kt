package com.ahnaf.datamonitor.data.repository

import androidx.room.withTransaction
import com.ahnaf.datamonitor.data.local.AppDatabase
import com.ahnaf.datamonitor.data.local.ConnectionType
import com.ahnaf.datamonitor.data.local.entity.DataPlan

class DataPlanRepository(private val database: AppDatabase) {
    private val dao = database.dataPlanDao()

    val history = dao.observeHistory()

    fun observeActive(connectionType: ConnectionType, profileId: Long) =
        dao.observeActive(connectionType, profileId)

    fun observeHistory(connectionType: ConnectionType, profileId: Long) =
        dao.observeHistoryForProfile(connectionType, profileId)

    suspend fun getActive(connectionType: ConnectionType, profileId: Long) =
        dao.getActive(connectionType, profileId)

    fun observeActivePlans(connectionType: ConnectionType, profileId: Long) =
        dao.observeActivePlans(connectionType, profileId)

    suspend fun getActivePlans(connectionType: ConnectionType, profileId: Long) =
        dao.getActivePlans(connectionType, profileId)

    suspend fun getConsuming(connectionType: ConnectionType, profileId: Long) =
        dao.getConsuming(connectionType, profileId)

    suspend fun save(plan: DataPlan): Long = dao.upsert(plan)

    suspend fun activateQueued(plan: DataPlan, baselineBytes: Long, activatedTime: Long) =
        database.withTransaction {
            dao.clearConsuming(plan.connectionType, plan.profileId)
            dao.activateQueued(plan.id, baselineBytes, activatedTime)
        }

    suspend fun archive(planId: Long) = dao.archive(planId)

    suspend fun delete(plan: DataPlan) = dao.delete(plan)
}
