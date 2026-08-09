package com.ahnaf.datamonitor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ahnaf.datamonitor.data.SimProfileSynchronizer
import com.ahnaf.datamonitor.data.local.AppDatabase
import com.ahnaf.datamonitor.data.local.ConnectionType
import com.ahnaf.datamonitor.data.local.entity.DataPlan
import com.ahnaf.datamonitor.data.local.entity.SimProfile
import com.ahnaf.datamonitor.data.local.entity.WifiProfile
import com.ahnaf.datamonitor.data.repository.DataPlanRepository
import com.ahnaf.datamonitor.data.repository.SimProfileRepository
import com.ahnaf.datamonitor.data.repository.WifiProfileRepository
import com.ahnaf.datamonitor.network.ConnectionState
import com.ahnaf.datamonitor.network.NetworkMonitor
import com.ahnaf.datamonitor.network.usage.MeasurementQuality
import com.ahnaf.datamonitor.network.usage.NetworkUsage
import com.ahnaf.datamonitor.network.usage.NetworkUsageReader
import com.ahnaf.datamonitor.network.usage.UnavailableReason
import com.ahnaf.datamonitor.network.usage.UsageNetworkType
import com.ahnaf.datamonitor.network.usage.UsageSessionCoordinator
import com.ahnaf.datamonitor.domain.DataPlanCalculator
import com.ahnaf.datamonitor.data.preferences.NotificationPreferences
import com.ahnaf.datamonitor.notification.NotificationScheduler
import com.ahnaf.datamonitor.widget.DataMonitorWidget
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DataMonitorViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getInstance(application)
    private val simRepository = SimProfileRepository(database.simProfileDao())
    private val wifiRepository = WifiProfileRepository(database.wifiProfileDao())
    private val planRepository = DataPlanRepository(database)
    private val synchronizer = SimProfileSynchronizer(simRepository)
    private val usageReader = NetworkUsageReader(application)
    private val networkMonitor = NetworkMonitor(application)
    private val sessionCoordinator = UsageSessionCoordinator(database, usageReader, UsageBaselineEpoch)

    val connectionState: StateFlow<ConnectionState> = networkMonitor.state
    val networkEvents = networkMonitor.events
    val simProfiles = simRepository.profiles.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )
    val wifiProfiles = wifiRepository.profiles.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )
    val planHistory = planRepository.history.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )

    private val _mobileToday = MutableStateFlow(unavailable(UsageNetworkType.MOBILE))
    val mobileToday = _mobileToday.asStateFlow()
    private val _wifiToday = MutableStateFlow(unavailable(UsageNetworkType.WIFI))
    val wifiToday = _wifiToday.asStateFlow()
    private val _mobileCumulative = MutableStateFlow(unavailable(UsageNetworkType.MOBILE))
    val mobileCumulative = _mobileCumulative.asStateFlow()
    private val _wifiCumulative = MutableStateFlow(unavailable(UsageNetworkType.WIFI))
    val wifiCumulative = _wifiCumulative.asStateFlow()
    private val _wifiPeriodUsage = MutableStateFlow(unavailable(UsageNetworkType.WIFI))
    val wifiPeriodUsage = _wifiPeriodUsage.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()
    private val _historyUsage = MutableStateFlow<HistoryUsageSummary?>(null)
    val historyUsage = _historyUsage.asStateFlow()
    private val _profileUsage = MutableStateFlow<Map<ProfileUsageKey, Long>>(emptyMap())
    val profileUsage = _profileUsage.asStateFlow()

    init {
        networkMonitor.start()
        viewModelScope.launch {
            NotificationScheduler.update(application, NotificationPreferences(application).current())
        }
        viewModelScope.launch {
            connectionState.collect { state ->
                synchronizer.synchronize(state.activeSubscriptions)
                sessionCoordinator.reconcile(state)
                refreshProfileUsage()
                DataMonitorWidget().updateAll(getApplication())
            }
        }
        refreshUsage()
    }

    fun refreshUsage() {
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
            val mobileToday = async { usageReader.queryToday(UsageNetworkType.MOBILE) }
            val wifiToday = async { usageReader.queryToday(UsageNetworkType.WIFI) }
            val mobileCumulative = async {
                usageReader.queryCumulative(UsageNetworkType.MOBILE, UsageBaselineEpoch)
            }
            val wifiCumulative = async {
                usageReader.queryCumulative(UsageNetworkType.WIFI, UsageBaselineEpoch)
            }
            _mobileToday.value = mobileToday.await()
            _wifiToday.value = wifiToday.await()
            _mobileCumulative.value = mobileCumulative.await()
            _wifiCumulative.value = wifiCumulative.await()
            sessionCoordinator.reconcile(connectionState.value)
            refreshProfileUsage()
            refreshCurrentWifiPeriodUsage()
            advanceEligibleQueues()
            DataMonitorWidget().updateAll(getApplication())
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private suspend fun refreshProfileUsage() {
        val sims = simRepository.profiles.first()
        val wifi = wifiRepository.profiles.first()
        val totals = buildMap {
            sims.forEach { profile ->
                put(
                    ProfileUsageKey(ConnectionType.MOBILE, profile.id),
                    sessionCoordinator.attributedTotal(ConnectionType.MOBILE, profile.id),
                )
            }
            wifi.forEach { profile ->
                put(
                    ProfileUsageKey(ConnectionType.WIFI, profile.id),
                    sessionCoordinator.attributedTotal(ConnectionType.WIFI, profile.id),
                )
            }
        }
        _profileUsage.value = totals
    }

    private suspend fun refreshCurrentWifiPeriodUsage() {
        val ssid = connectionState.value.wifiSsid ?: return
        val profile = wifiRepository.getBySsid(ssid) ?: return
        val plan = planRepository.getConsuming(ConnectionType.WIFI, profile.id) ?: return
        val resetDay = plan.resetDay ?: profile.resetDay ?: return
        val period = DataPlanCalculator.recurringWifiPeriod(resetDay)
        _wifiPeriodUsage.value = usageReader.queryWifiUsage(
            period.startTime,
            System.currentTimeMillis(),
        )
    }

    private suspend fun advanceEligibleQueues() {
        val now = System.currentTimeMillis()
        val connection = connectionState.value
        connection.activeMobileSubscriptionId?.let { subscriptionId ->
            simRepository.getBySubscriptionId(subscriptionId)?.let { profile ->
                advanceQueue(
                    ConnectionType.MOBILE,
                    profile.id,
                    _profileUsage.value[ProfileUsageKey(ConnectionType.MOBILE, profile.id)],
                    now,
                )
            }
        }
        connection.wifiSsid?.let { ssid ->
            wifiRepository.getBySsid(ssid)?.let { profile ->
                advanceQueue(
                    ConnectionType.WIFI,
                    profile.id,
                    _profileUsage.value[ProfileUsageKey(ConnectionType.WIFI, profile.id)],
                    now,
                )
            }
        }
    }

    private suspend fun advanceQueue(
        connectionType: ConnectionType,
        profileId: Long,
        profileUsageBytes: Long?,
        now: Long,
    ) {
        if (profileUsageBytes == null) return
        var plans = planRepository.getActivePlans(connectionType, profileId)
        var consuming = plans.firstOrNull { it.consuming }

        while (consuming != null) {
            val allowance = safeAdd(consuming.allowanceBytes, consuming.bonusBytes)
            val used = (profileUsageBytes - consuming.startingUsageBytes).coerceAtLeast(0)
            val exhausted = used >= allowance
            val expired = consuming.expiryTime?.let { now >= it } == true
            if (!exhausted && !expired) return

            planRepository.archive(consuming.id)
            plans = planRepository.getActivePlans(connectionType, profileId)
            val next = plans.firstOrNull { !it.consuming && it.startTime <= now } ?: return
            val nextBaseline = if (exhausted) {
                safeAdd(consuming.startingUsageBytes, allowance)
            } else {
                profileUsageBytes
            }
            planRepository.activateQueued(next, nextBaseline, now)
            consuming = next.copy(
                consuming = true,
                startingUsageBytes = nextBaseline,
                activatedTime = now,
            )
        }

        val next = plans.firstOrNull { !it.consuming && it.startTime <= now } ?: return
        val baseline = profileUsageBytes
        planRepository.activateQueued(next, baseline, now)
    }

    private fun safeAdd(first: Long, second: Long): Long =
        if (Long.MAX_VALUE - first < second) Long.MAX_VALUE else first + second

    fun saveSimName(profile: SimProfile, customName: String?) {
        viewModelScope.launch {
            simRepository.save(profile.copy(customName = customName?.trim()?.ifBlank { null }))
            _message.value = "SIM profile saved"
            DataMonitorWidget().updateAll(getApplication())
        }
    }

    fun startMobilePlan(
        profile: SimProfile,
        allowanceBytes: Long,
        bonusBytes: Long,
        startTime: Long,
        expiryTime: Long?,
        price: Double?,
        customName: String?,
        priority: Int = 0,
        packageName: String? = null,
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val consuming = planRepository.getConsuming(ConnectionType.MOBILE, profile.id)
            val shouldConsumeNow = consuming == null && startTime <= now
            val baseline = if (shouldConsumeNow) {
                sessionCoordinator.attributedTotal(ConnectionType.MOBILE, profile.id, now)
            } else null
            simRepository.save(profile.copy(customName = customName?.trim()?.ifBlank { null }))
            planRepository.save(
                DataPlan(
                    packageName = packageName?.trim()?.ifBlank { null },
                    connectionType = ConnectionType.MOBILE,
                    profileId = profile.id,
                    allowanceBytes = allowanceBytes.coerceAtLeast(0),
                    bonusBytes = bonusBytes.coerceAtLeast(0),
                    startTime = startTime,
                    expiryTime = expiryTime,
                    price = price,
                    startingUsageBytes = baseline ?: QueuedBaseline,
                    priority = priority.coerceAtLeast(0),
                    consuming = shouldConsumeNow,
                    activatedTime = now.takeIf { shouldConsumeNow },
                ),
            )
            _message.value = if (shouldConsumeNow) "Package activated" else "Package added to queue"
            refreshUsage()
        }
    }

    fun startWifiPlan(
        profile: WifiProfile,
        packageName: String?,
        allowanceBytes: Long,
        bonusBytes: Long,
        startTime: Long,
        expiryTime: Long?,
        price: Double?,
        priority: Int = 0,
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val consuming = planRepository.getConsuming(ConnectionType.WIFI, profile.id)
            val shouldConsumeNow = consuming == null && startTime <= now
            val baseline = if (shouldConsumeNow) {
                sessionCoordinator.attributedTotal(ConnectionType.WIFI, profile.id, now)
            } else null
            planRepository.save(
                DataPlan(
                    packageName = packageName?.trim()?.ifBlank { null },
                    connectionType = ConnectionType.WIFI,
                    profileId = profile.id,
                    allowanceBytes = allowanceBytes.coerceAtLeast(0),
                    bonusBytes = bonusBytes.coerceAtLeast(0),
                    startTime = startTime,
                    expiryTime = expiryTime,
                    price = price,
                    startingUsageBytes = baseline ?: QueuedBaseline,
                    priority = priority.coerceAtLeast(0),
                    consuming = shouldConsumeNow,
                    activatedTime = now.takeIf { shouldConsumeNow },
                ),
            )
            _message.value = if (shouldConsumeNow) "WiFi package activated" else "WiFi package added to queue"
            refreshUsage()
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    fun updatePlanMetadata(
        plan: DataPlan,
        packageName: String?,
        allowanceBytes: Long,
        bonusBytes: Long,
        expiryTime: Long?,
        price: Double?,
        priority: Int,
    ) {
        viewModelScope.launch {
            planRepository.save(
                plan.copy(
                    packageName = packageName?.trim()?.ifBlank { null },
                    allowanceBytes = allowanceBytes.coerceAtLeast(0),
                    bonusBytes = bonusBytes.coerceAtLeast(0),
                    expiryTime = expiryTime,
                    price = price,
                    priority = priority.coerceAtLeast(0),
                ),
            )
            _message.value = "Package updated; usage baseline preserved"
            refreshUsage()
        }
    }

    fun deletePlan(plan: DataPlan) {
        viewModelScope.launch {
            planRepository.delete(plan)
            _message.value = "Package deleted"
            refreshUsage()
        }
    }

    fun loadHistory(range: HistoryRange) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val start = when (range) {
                HistoryRange.TODAY -> java.time.Instant.ofEpochMilli(now)
                    .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                    .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                HistoryRange.SEVEN_DAYS -> now - 7 * 86_400_000L
                HistoryRange.THIRTY_DAYS -> now - 30 * 86_400_000L
                HistoryRange.CURRENT_PLAN -> planHistory.value
                    .filter { it.active && it.consuming }
                    .minOfOrNull { it.activatedTime ?: it.startTime } ?: now
            }
            val mobile = async { usageReader.queryMobileUsage(start, now) }
            val wifi = async { usageReader.queryWifiUsage(start, now) }
            _historyUsage.value = HistoryUsageSummary(range, start, now, mobile.await(), wifi.await())
        }
    }

    override fun onCleared() {
        networkMonitor.close()
        super.onCleared()
    }

    private fun unavailable(type: UsageNetworkType) = NetworkUsage.unavailable(
        type,
        0,
        0,
        UnavailableReason.NO_DATA,
    )

    companion object {
        // Stable aggregate baseline origin. Android may retain only part of this history.
        const val UsageBaselineEpoch = 946_684_800_000L
        const val QueuedBaseline = -1L
    }
}

enum class HistoryRange { TODAY, SEVEN_DAYS, THIRTY_DAYS, CURRENT_PLAN }

data class HistoryUsageSummary(
    val range: HistoryRange,
    val startTime: Long,
    val endTime: Long,
    val mobile: NetworkUsage,
    val wifi: NetworkUsage,
)

data class ProfileUsageKey(
    val connectionType: ConnectionType,
    val profileId: Long,
)
