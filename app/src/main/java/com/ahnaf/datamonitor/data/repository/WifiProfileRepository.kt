package com.ahnaf.datamonitor.data.repository

import com.ahnaf.datamonitor.data.local.dao.WifiProfileDao
import com.ahnaf.datamonitor.data.local.entity.WifiProfile

class WifiProfileRepository(private val dao: WifiProfileDao) {
    val profiles = dao.observeAll()

    suspend fun get(id: Long) = dao.getById(id)
    suspend fun getBySsid(ssid: String) = dao.getBySsid(ssid)
    suspend fun save(profile: WifiProfile) = dao.upsert(profile)
    suspend fun delete(profile: WifiProfile) = dao.delete(profile)
}
