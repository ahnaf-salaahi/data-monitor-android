package com.ahnaf.datamonitor.network

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.os.Build
import android.provider.Settings
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class NetworkMonitor(context: Context) : AutoCloseable {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(ConnectivityManager::class.java)
    private val subscriptionManager =
        appContext.getSystemService(SubscriptionManager::class.java)

    private val _state = MutableStateFlow(ConnectionState())
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _events = MutableStateFlow<List<String>>(emptyList())
    val events: StateFlow<List<String>> = _events.asStateFlow()

    private var started = false
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val airplaneModeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refresh()
        }
    }

    private val subscriptionsChangedListener =
        object : SubscriptionManager.OnSubscriptionsChangedListener() {
            override fun onSubscriptionsChanged() {
                refresh()
            }
        }

    @Synchronized
    fun start() {
        if (started) return
        started = true

        val callback = createNetworkCallback()
        networkCallback = callback
        runCatching {
            connectivityManager.registerDefaultNetworkCallback(callback)
        }

        registerAirplaneModeReceiver()
        registerSubscriptionListener()
        refresh()
    }

    @Synchronized
    override fun close() {
        if (!started) return
        started = false

        networkCallback?.let { callback ->
            runCatching { connectivityManager.unregisterNetworkCallback(callback) }
        }
        networkCallback = null
        runCatching { appContext.unregisterReceiver(airplaneModeReceiver) }
        runCatching {
            subscriptionManager.removeOnSubscriptionsChangedListener(subscriptionsChangedListener)
        }
    }

    fun refresh() {
        updateState()
    }

    private fun registerAirplaneModeReceiver() {
        val filter = IntentFilter(Intent.ACTION_AIRPLANE_MODE_CHANGED)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(
                    airplaneModeReceiver,
                    filter,
                    Context.RECEIVER_NOT_EXPORTED,
                )
            } else {
                @Suppress("DEPRECATION")
                appContext.registerReceiver(airplaneModeReceiver, filter)
            }
        }
    }

    private fun createNetworkCallback(): ConnectivityManager.NetworkCallback =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            createLocationAwareNetworkCallback()
        } else {
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    recordEvent("Network available: $network")
                    refresh()
                }

                override fun onLost(network: Network) {
                    recordEvent("Network lost: $network")
                    refresh()
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    capabilities: NetworkCapabilities,
                ) {
                    recordEvent("Capabilities changed: $network")
                    updateState(network, capabilities)
                }
            }
        }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun createLocationAwareNetworkCallback(): ConnectivityManager.NetworkCallback =
        object : ConnectivityManager.NetworkCallback(
            ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO,
        ) {
            override fun onAvailable(network: Network) {
                recordEvent("Network available: $network")
                refresh()
            }

            override fun onLost(network: Network) {
                recordEvent("Network lost: $network")
                refresh()
            }

            override fun onCapabilitiesChanged(
                network: Network,
                capabilities: NetworkCapabilities,
            ) {
                recordEvent("Capabilities changed: $network")
                updateState(network, capabilities)
            }
        }

    @Suppress("DEPRECATION")
    private fun registerSubscriptionListener() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                subscriptionManager.addOnSubscriptionsChangedListener(
                    appContext.mainExecutor,
                    subscriptionsChangedListener,
                )
            } else {
                // The executor overload does not exist on API 29.
                subscriptionManager.addOnSubscriptionsChangedListener(subscriptionsChangedListener)
            }
        }
    }

    private fun updateState(
        callbackNetwork: Network? = null,
        callbackCapabilities: NetworkCapabilities? = null,
    ) {
        val activeNetwork = runCatching { connectivityManager.activeNetwork }.getOrNull()
        val capabilities = when {
            callbackNetwork != null && callbackNetwork == activeNetwork -> callbackCapabilities
            else -> activeNetwork?.let {
                runCatching { connectivityManager.getNetworkCapabilities(it) }.getOrNull()
            }
        }

        val connection = when {
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ->
                CurrentConnection.WIFI
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true ->
                CurrentConnection.MOBILE
            else -> CurrentConnection.NONE
        }

        val subscriptions = readSubscriptions()
        val wifi = readWifiSsid(connection, capabilities)

        _state.value = ConnectionState(
            connection = connection,
            airplaneMode = isAirplaneModeOn(),
            activeMobileSubscriptionId = activeMobileSubscriptionId(connection),
            activeSubscriptions = subscriptions.value,
            simInformationStatus = subscriptions.status,
            wifiSsid = wifi.value,
            wifiSsidStatus = wifi.status,
        )
    }

    private fun activeMobileSubscriptionId(
        connection: CurrentConnection,
    ): Int? {
        val activeDataId = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                SubscriptionManager.getActiveDataSubscriptionId()
            } else {
                SubscriptionManager.getDefaultDataSubscriptionId()
            }
        }.getOrNull()

        return activeDataId?.takeUnless { it == SubscriptionManager.INVALID_SUBSCRIPTION_ID }
    }

    private fun readSubscriptions(): InformationResult<List<SimSubscription>> {
        if (!hasPermission(Manifest.permission.READ_PHONE_STATE)) {
            return InformationResult(emptyList(), InformationStatus.PERMISSION_DENIED)
        }

        return try {
            val subscriptions = subscriptionManager.activeSubscriptionInfoList
                ?.map { it.toModel() }
                .orEmpty()
            InformationResult(subscriptions, InformationStatus.AVAILABLE)
        } catch (_: SecurityException) {
            InformationResult(emptyList(), InformationStatus.PERMISSION_DENIED)
        } catch (_: RuntimeException) {
            InformationResult(emptyList(), InformationStatus.UNAVAILABLE)
        }
    }

    private fun SubscriptionInfo.toModel() = SimSubscription(
        subscriptionId = subscriptionId,
        slotIndex = simSlotIndex,
        carrierName = carrierName?.toString()?.takeIf(String::isNotBlank),
        displayName = displayName?.toString()?.takeIf(String::isNotBlank),
    )

    private fun readWifiSsid(
        connection: CurrentConnection,
        capabilities: NetworkCapabilities?,
    ): InformationResult<String?> {
        if (connection != CurrentConnection.WIFI) {
            return InformationResult(null, InformationStatus.UNAVAILABLE)
        }

        if (!hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) {
            return InformationResult(null, InformationStatus.PERMISSION_DENIED)
        }

        return try {
            val wifiInfo = capabilities?.transportInfo as? WifiInfo
            val ssid = wifiInfo?.ssid
                ?.removeSurrounding("\"")
                ?.takeUnless { it.isBlank() || it == WifiManagerUnknownSsid }
            InformationResult(
                value = ssid,
                status = if (ssid == null) InformationStatus.UNAVAILABLE else InformationStatus.AVAILABLE,
            )
        } catch (_: SecurityException) {
            InformationResult(null, InformationStatus.PERMISSION_DENIED)
        } catch (_: RuntimeException) {
            InformationResult(null, InformationStatus.UNAVAILABLE)
        }
    }

    private fun isAirplaneModeOn(): Boolean = runCatching {
        Settings.Global.getInt(
            appContext.contentResolver,
            Settings.Global.AIRPLANE_MODE_ON,
            0,
        ) == 1
    }.getOrDefault(false)

    private fun hasPermission(permission: String): Boolean =
        appContext.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun recordEvent(message: String) {
        _events.update { current -> (current + message).takeLast(MaxEventCount) }
    }

    private data class InformationResult<T>(
        val value: T,
        val status: InformationStatus,
    )

    private companion object {
        const val MaxEventCount = 20
        const val WifiManagerUnknownSsid = "<unknown ssid>"
    }
}
