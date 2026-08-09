package com.ahnaf.datamonitor.data.repository

import com.ahnaf.datamonitor.data.local.ConnectionType
import com.ahnaf.datamonitor.data.local.dao.UsageSessionDao
import com.ahnaf.datamonitor.data.local.entity.UsageSession

class UsageSessionRepository(private val dao: UsageSessionDao) {
    val sessions = dao.observeAll()

    fun observeForProfile(connectionType: ConnectionType, profileId: Long?) =
        dao.observeForProfile(connectionType, profileId)

    suspend fun getOpenSession() = dao.getOpenSession()
    suspend fun sumClosedUsage(connectionType: ConnectionType, profileId: Long) =
        dao.sumClosedUsage(connectionType, profileId)
    suspend fun save(session: UsageSession) = dao.upsert(session)
    suspend fun delete(session: UsageSession) = dao.delete(session)
}
