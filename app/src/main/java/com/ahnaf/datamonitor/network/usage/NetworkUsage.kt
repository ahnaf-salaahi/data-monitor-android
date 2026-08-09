package com.ahnaf.datamonitor.network.usage

enum class UsageNetworkType {
    MOBILE,
    WIFI,
}

enum class MeasurementQuality {
    /** Directly returned by NetworkStatsManager for the requested aggregate transport. */
    EXACT,

    /** Aggregate transport usage attributed to a connection/profile using session timing. */
    ESTIMATED,

    /** Android did not expose a usable value. */
    UNAVAILABLE,
}

enum class UnavailableReason {
    USAGE_ACCESS_REQUIRED,
    INVALID_TIME_RANGE,
    NO_DATA,
    PLATFORM_ERROR,
}

data class NetworkUsage(
    val networkType: UsageNetworkType,
    val startTime: Long,
    val endTime: Long,
    val receivedBytes: Long,
    val transmittedBytes: Long,
    val totalBytes: Long,
    val quality: MeasurementQuality,
    val unavailableReason: UnavailableReason? = null,
    val note: String,
) {
    companion object {
        fun unavailable(
            networkType: UsageNetworkType,
            startTime: Long,
            endTime: Long,
            reason: UnavailableReason,
        ) = NetworkUsage(
            networkType = networkType,
            startTime = startTime,
            endTime = endTime,
            receivedBytes = 0,
            transmittedBytes = 0,
            totalBytes = 0,
            quality = MeasurementQuality.UNAVAILABLE,
            unavailableReason = reason,
            note = "Android did not expose usage for this query.",
        )
    }
}
