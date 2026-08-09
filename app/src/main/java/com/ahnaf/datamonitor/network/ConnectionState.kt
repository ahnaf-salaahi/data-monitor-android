package com.ahnaf.datamonitor.network

enum class CurrentConnection {
    MOBILE,
    WIFI,
    NONE,
}

enum class InformationStatus {
    AVAILABLE,
    PERMISSION_DENIED,
    UNAVAILABLE,
}

data class SimSubscription(
    val subscriptionId: Int,
    val slotIndex: Int,
    val carrierName: String?,
    val displayName: String?,
)

data class ConnectionState(
    val connection: CurrentConnection = CurrentConnection.NONE,
    val airplaneMode: Boolean = false,
    val activeMobileSubscriptionId: Int? = null,
    val activeSubscriptions: List<SimSubscription> = emptyList(),
    val simInformationStatus: InformationStatus = InformationStatus.UNAVAILABLE,
    val wifiSsid: String? = null,
    val wifiSsidStatus: InformationStatus = InformationStatus.UNAVAILABLE,
)
