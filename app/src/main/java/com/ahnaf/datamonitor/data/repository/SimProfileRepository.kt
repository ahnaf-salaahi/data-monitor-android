package com.ahnaf.datamonitor.data.repository

import com.ahnaf.datamonitor.data.local.dao.SimProfileDao
import com.ahnaf.datamonitor.data.local.entity.SimProfile

class SimProfileRepository(private val dao: SimProfileDao) {
    val profiles = dao.observeAll()

    suspend fun get(id: Long) = dao.getById(id)
    suspend fun getBySubscriptionId(subscriptionId: Int) = dao.getBySubscriptionId(subscriptionId)
    suspend fun save(profile: SimProfile) = dao.upsert(profile)
    suspend fun delete(profile: SimProfile) = dao.delete(profile)
}
