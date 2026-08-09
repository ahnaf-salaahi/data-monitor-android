package com.ahnaf.datamonitor.network.usage

import android.app.AppOpsManager
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Process
import android.os.RemoteException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/**
 * Performs on-demand, device-wide transport queries. Android reports aggregate mobile usage
 * across visible mobile networks and aggregate WiFi usage across WiFi networks when subscriberId
 * is null. These values must not be presented as exact per-SIM or per-SSID measurements.
 *
 * NetworkStatsManager decides whether tethering traffic is present. A normal app cannot force or
 * verify hotspot inclusion, and some tethering/system buckets are only visible to privileged apps.
 */
class NetworkUsageReader(context: Context) {
    private val appContext = context.applicationContext
    private val statsManager =
        appContext.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager

    suspend fun queryMobileUsage(startTime: Long, endTime: Long): NetworkUsage =
        query(UsageNetworkType.MOBILE, startTime, endTime)

    suspend fun queryWifiUsage(startTime: Long, endTime: Long): NetworkUsage =
        query(UsageNetworkType.WIFI, startTime, endTime)

    suspend fun queryToday(
        networkType: UsageNetworkType,
        now: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): NetworkUsage {
        val startOfDay = Instant.ofEpochMilli(now)
            .atZone(zoneId)
            .toLocalDate()
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()
        return query(networkType, startOfDay, now)
    }

    suspend fun queryCumulative(
        networkType: UsageNetworkType,
        startingAt: Long,
        endingAt: Long = System.currentTimeMillis(),
    ): NetworkUsage = query(networkType, startingAt, endingAt)

    /**
     * Attributes aggregate transport usage during a saved connection session to that session.
     * This is explicitly ESTIMATED: Android does not provide reliable per-SIM or per-SSID totals
     * to ordinary apps. Overlapping networks, delayed buckets, VPNs, and tethering can affect it.
     */
    suspend fun estimateForConnectionSession(
        networkType: UsageNetworkType,
        sessionStartTime: Long,
        sessionEndTime: Long,
    ): NetworkUsage {
        val aggregate = query(networkType, sessionStartTime, sessionEndTime)
        return if (aggregate.quality == MeasurementQuality.EXACT) {
            aggregate.copy(
                quality = MeasurementQuality.ESTIMATED,
                note = "Aggregate ${networkType.name.lowercase()} usage during this connection " +
                    "session; not exact per-SIM or per-SSID attribution.",
            )
        } else {
            aggregate
        }
    }

    private suspend fun query(
        networkType: UsageNetworkType,
        startTime: Long,
        endTime: Long,
    ): NetworkUsage = withContext(Dispatchers.IO) {
        if (startTime < 0 || endTime <= startTime) {
            return@withContext NetworkUsage.unavailable(
                networkType,
                startTime,
                endTime,
                UnavailableReason.INVALID_TIME_RANGE,
            )
        }
        if (!hasUsageAccess()) {
            return@withContext NetworkUsage.unavailable(
                networkType,
                startTime,
                endTime,
                UnavailableReason.USAGE_ACCESS_REQUIRED,
            )
        }
        val manager = statsManager ?: return@withContext NetworkUsage.unavailable(
            networkType,
            startTime,
            endTime,
            UnavailableReason.PLATFORM_ERROR,
        )

        try {
            val bucket = queryDeviceBucket(manager, networkType, startTime, endTime)
                ?: return@withContext NetworkUsage.unavailable(
                    networkType,
                    startTime,
                    endTime,
                    UnavailableReason.NO_DATA,
                )
            val received = bucket.rxBytes.coerceAtLeast(0)
            val transmitted = bucket.txBytes.coerceAtLeast(0)
            NetworkUsage(
                networkType = networkType,
                startTime = startTime,
                endTime = endTime,
                receivedBytes = received,
                transmittedBytes = transmitted,
                totalBytes = safeAdd(received, transmitted),
                quality = MeasurementQuality.EXACT,
                note = "Exact aggregate reported by Android for this transport and time range; " +
                    "not exact per-SIM or per-SSID. Hotspot coverage is device-dependent.",
            )
        } catch (_: SecurityException) {
            NetworkUsage.unavailable(
                networkType,
                startTime,
                endTime,
                UnavailableReason.USAGE_ACCESS_REQUIRED,
            )
        } catch (_: RemoteException) {
            NetworkUsage.unavailable(
                networkType,
                startTime,
                endTime,
                UnavailableReason.PLATFORM_ERROR,
            )
        } catch (_: RuntimeException) {
            NetworkUsage.unavailable(
                networkType,
                startTime,
                endTime,
                UnavailableReason.PLATFORM_ERROR,
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun queryDeviceBucket(
        manager: NetworkStatsManager,
        networkType: UsageNetworkType,
        startTime: Long,
        endTime: Long,
    ) = manager.querySummaryForDevice(
        when (networkType) {
            UsageNetworkType.MOBILE -> ConnectivityManager.TYPE_MOBILE
            UsageNetworkType.WIFI -> ConnectivityManager.TYPE_WIFI
        },
        null,
        startTime,
        endTime,
    )

    private fun hasUsageAccess(): Boolean {
        val appOps = appContext.getSystemService(AppOpsManager::class.java)
        return runCatching {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                appContext.packageName,
            ) == AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
    }

    private fun safeAdd(first: Long, second: Long): Long =
        if (Long.MAX_VALUE - first < second) Long.MAX_VALUE else first + second
}
