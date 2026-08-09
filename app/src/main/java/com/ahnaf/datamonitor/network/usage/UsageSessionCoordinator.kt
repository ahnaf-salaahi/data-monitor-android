package com.ahnaf.datamonitor.network.usage

import com.ahnaf.datamonitor.data.local.AppDatabase
import com.ahnaf.datamonitor.data.local.ConnectionType
import com.ahnaf.datamonitor.data.local.entity.UsageSession
import com.ahnaf.datamonitor.data.local.entity.WifiProfile
import com.ahnaf.datamonitor.network.ConnectionState
import com.ahnaf.datamonitor.network.CurrentConnection
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Attributes changes in Android's aggregate transport counters to the profile that was active
 * during a locally observed connection session. Values are estimates: Android can report usage
 * late, and switches while the process is stopped cannot be observed at the exact boundary.
 */
class UsageSessionCoordinator(
    private val database: AppDatabase,
    private val usageReader: NetworkUsageReader,
    private val baselineEpoch: Long,
) {
    private val mutex = Mutex()

    suspend fun reconcile(state: ConnectionState, now: Long = System.currentTimeMillis()) = mutex.withLock {
        val target = resolveTarget(state)
        val open = database.usageSessionDao().getOpenSession()
        if (open != null && target?.matches(open) == true) return@withLock

        open?.let { closeSession(it, now) }
        target ?: return@withLock
        val current = aggregateTotal(target.connectionType, now) ?: return@withLock
        database.usageSessionDao().upsert(
            UsageSession(
                connectionType = target.connectionType,
                profileId = target.profileId,
                networkName = target.networkName,
                startTime = now,
                startBytes = current,
            ),
        )
    }

    suspend fun attributedTotal(
        connectionType: ConnectionType,
        profileId: Long,
        now: Long = System.currentTimeMillis(),
    ): Long = mutex.withLock {
        var total = database.usageSessionDao().sumClosedUsage(connectionType, profileId)
        val open = database.usageSessionDao().getOpenSession()
        if (open?.connectionType == connectionType && open.profileId == profileId) {
            val current = aggregateTotal(connectionType, now)
            if (current != null) total = safeAdd(total, (current - open.startBytes).coerceAtLeast(0))
        }
        total
    }

    private suspend fun closeSession(session: UsageSession, now: Long) {
        val end = aggregateTotal(session.connectionType, now) ?: session.startBytes
        database.usageSessionDao().upsert(
            session.copy(
                endTime = now,
                endBytes = end,
                usedBytes = (end - session.startBytes).coerceAtLeast(0),
            ),
        )
    }

    private suspend fun resolveTarget(state: ConnectionState): Target? = when (state.connection) {
        CurrentConnection.MOBILE -> {
            val subscriptionId = state.activeMobileSubscriptionId ?: return null
            val profile = database.simProfileDao().getBySubscriptionId(subscriptionId) ?: return null
            Target(ConnectionType.MOBILE, profile.id, profile.customName ?: profile.carrierName)
        }
        CurrentConnection.WIFI -> {
            val ssid = state.wifiSsid ?: return null
            var profile = database.wifiProfileDao().getBySsid(ssid)
            if (profile == null) {
                database.wifiProfileDao().upsert(WifiProfile(ssid = ssid))
                profile = database.wifiProfileDao().getBySsid(ssid)
            }
            profile?.let { Target(ConnectionType.WIFI, it.id, ssid) }
        }
        CurrentConnection.NONE -> null
    }

    private suspend fun aggregateTotal(type: ConnectionType, endTime: Long): Long? {
        val result = usageReader.queryCumulative(
            if (type == ConnectionType.MOBILE) UsageNetworkType.MOBILE else UsageNetworkType.WIFI,
            baselineEpoch,
            endTime,
        )
        return result.totalBytes.takeIf { result.quality != MeasurementQuality.UNAVAILABLE }
    }

    private data class Target(
        val connectionType: ConnectionType,
        val profileId: Long,
        val networkName: String,
    ) {
        fun matches(session: UsageSession): Boolean =
            session.connectionType == connectionType && session.profileId == profileId
    }

    private fun safeAdd(first: Long, second: Long): Long =
        if (Long.MAX_VALUE - first < second) Long.MAX_VALUE else first + second
}
