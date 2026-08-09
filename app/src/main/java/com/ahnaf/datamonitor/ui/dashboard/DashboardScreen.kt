package com.ahnaf.datamonitor.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahnaf.datamonitor.data.local.ConnectionType
import com.ahnaf.datamonitor.data.local.entity.DataPlan
import com.ahnaf.datamonitor.data.local.entity.SimProfile
import com.ahnaf.datamonitor.domain.DataPlanCalculator
import com.ahnaf.datamonitor.domain.PlanCalculation
import com.ahnaf.datamonitor.domain.PlanCalculationInput
import com.ahnaf.datamonitor.domain.PackageStackCalculator
import com.ahnaf.datamonitor.domain.StackPackageInput
import com.ahnaf.datamonitor.network.CurrentConnection
import com.ahnaf.datamonitor.network.usage.MeasurementQuality
import com.ahnaf.datamonitor.ui.DataMonitorViewModel
import com.ahnaf.datamonitor.ui.ProfileUsageKey
import com.ahnaf.datamonitor.util.formatBytes
import com.ahnaf.datamonitor.util.InternetSettings
import android.content.Intent
import android.provider.Settings
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: DataMonitorViewModel,
    onOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val connection by viewModel.connectionState.collectAsStateWithLifecycle()
    val sims by viewModel.simProfiles.collectAsStateWithLifecycle()
    val wifiProfiles by viewModel.wifiProfiles.collectAsStateWithLifecycle()
    val plans by viewModel.planHistory.collectAsStateWithLifecycle()
    val mobileToday by viewModel.mobileToday.collectAsStateWithLifecycle()
    val wifiToday by viewModel.wifiToday.collectAsStateWithLifecycle()
    val profileUsage by viewModel.profileUsage.collectAsStateWithLifecycle()
    val wifiPeriodUsage by viewModel.wifiPeriodUsage.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()

    val activeSim = sims.firstOrNull {
        it.subscriptionId == connection.activeMobileSubscriptionId
    }
    val activeWifi = wifiProfiles.firstOrNull { it.ssid == connection.wifiSsid }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = viewModel::refreshUsage,
        modifier = Modifier.fillMaxSize(),
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Dashboard", style = MaterialTheme.typography.headlineMedium)
            Button(onClick = { InternetSettings.open(context) }) { Text("Internet") }
        }
        Text(
            "Current connection: ${connection.connection.name}",
            style = MaterialTheme.typography.labelLarge,
        )

        SetupGuidanceCard(
            onOpenAppSetup = onOpenSettings,
            onOpenUsageAccess = {
                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            },
            onOpenAppDetails = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.Builder()
                            .scheme("package")
                            .opaquePart(context.packageName)
                            .build(),
                    ),
                )
            },
        )

        when (connection.connection) {
            CurrentConnection.MOBILE -> {
                val activePlans = activeSim?.let { sim ->
                    plans.filter {
                        it.active && it.connectionType == ConnectionType.MOBILE && it.profileId == sim.id
                    }
                }.orEmpty()
                MobileCurrentCard(
                    sim = activeSim,
                    plans = activePlans,
                    currentUsage = activeSim?.let {
                        profileUsage[ProfileUsageKey(ConnectionType.MOBILE, it.id)]
                    },
                    todayBytes = mobileToday.totalBytes.takeIf {
                        mobileToday.quality != MeasurementQuality.UNAVAILABLE
                    },
                )
            }
            CurrentConnection.WIFI -> {
                val wifiPlans = activeWifi?.let { wifi ->
                    plans.filter {
                        it.active && it.connectionType == ConnectionType.WIFI && it.profileId == wifi.id
                    }
                }.orEmpty()
                val wifiPlan = wifiPlans.firstOrNull { it.consuming }
                val resetDay = wifiPlan?.resetDay ?: activeWifi?.resetDay
                WifiCurrentCard(
                    friendlyName = activeWifi?.customName,
                    ssid = connection.wifiSsid,
                    plans = wifiPlans,
                    currentUsage = if (resetDay != null) {
                        wifiPeriodUsage.totalBytes.takeIf {
                            wifiPeriodUsage.quality != MeasurementQuality.UNAVAILABLE
                        }
                    } else {
                        activeWifi?.let {
                            profileUsage[ProfileUsageKey(ConnectionType.WIFI, it.id)]
                        }
                    },
                    todayBytes = wifiToday.totalBytes.takeIf {
                        wifiToday.quality != MeasurementQuality.UNAVAILABLE
                    },
                    unlimited = activeWifi?.unlimited == true,
                    resetDay = resetDay,
                )
            }
            CurrentConnection.NONE -> EmptyCurrentCard()
        }

        Text("MOBILE", style = MaterialTheme.typography.titleMedium)
        if (sims.isEmpty()) Text("No detected SIM profiles")
        sims.sortedBy { it.slotIndex }.take(2).forEach { sim ->
            CompactCard(
                title = sim.customName ?: sim.carrierName,
                subtitle = "SIM ${sim.slotIndex + 1} · ${sim.carrierName}",
            )
        }

        Text("WIFI", style = MaterialTheme.typography.titleMedium)
        CompactCard(
            title = activeWifi?.customName ?: connection.wifiSsid ?: "No WiFi connected",
            subtitle = if (activeWifi?.customName != null) connection.wifiSsid.orEmpty() else "Current WiFi",
        )
    }
    }
}

@Composable
private fun SetupGuidanceCard(
    onOpenAppSetup: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenAppDetails: () -> Unit,
) {
    var expanded by remember { mutableStateOf(true) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Set up Data Monitor", style = MaterialTheme.typography.titleLarge)
                    Text("Complete these steps before relying on usage totals.", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Hide" else "Show")
                }
            }
            if (expanded) {
                GuidanceStep("1", "Grant Usage Access", "Required for Android network-usage statistics.")
                GuidanceStep("2", "Allow SIM and WiFi access", "Open app Settings and grant only the requested permissions.")
                GuidanceStep(
                    "3",
                    "Allow reliable background refresh",
                    "In Android App info > Battery, choose Unrestricted or allow background activity when your phone provides that option. This is recommended for widget updates; wording varies by manufacturer.",
                )
                GuidanceStep("4", "Add your package", "Open Packages, choose the SIM or WiFi profile, then enter allowance and validity.")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onOpenAppSetup, modifier = Modifier.weight(1f)) { Text("App setup") }
                    OutlinedButton(onClick = onOpenUsageAccess, modifier = Modifier.weight(1f)) { Text("Usage access") }
                }
                OutlinedButton(onClick = onOpenAppDetails, modifier = Modifier.fillMaxWidth()) {
                    Text("Open Android App info")
                }
                Text("Already recharged before installing?", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Android cannot reconstruct exact historical per-SIM usage from before Data Monitor observed the connection. Enter the data remaining now, use the current date/time, and track from this baseline.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text("Adding another recharge later", style = MaterialTheme.typography.titleMedium)
                GuidanceStep("1", "Open Packages", "Select Dialog, Mobitel, or the relevant WiFi profile.")
                GuidanceStep("2", "Add package", "Give it a clear name and enter allowance, bonus, expiry, and priority.")
                GuidanceStep("3", "Use current date and time", "The app records a new local usage baseline without resetting Android statistics.")
                GuidanceStep("4", "Review the queue", "Multiple packages remain separate; the active package is consumed first, then the next eligible priority.")
            }
        }
    }
}

@Composable
private fun GuidanceStep(number: String, title: String, detail: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Text(number, Modifier.padding(horizontal = 9.dp, vertical = 5.dp), style = MaterialTheme.typography.labelLarge)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun MobileCurrentCard(
    sim: SimProfile?,
    plans: List<DataPlan>,
    currentUsage: Long?,
    todayBytes: Long?,
) {
    val consumingPlan = plans.firstOrNull { it.consuming }
    val calculation = consumingPlan?.let { calculate(it, currentUsage) }
    val stack = stackCalculation(plans, currentUsage)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(sim?.customName ?: sim?.carrierName ?: "Mobile", style = MaterialTheme.typography.titleLarge)
            Text("ACTIVE", color = MaterialTheme.colorScheme.primary)
            if (plans.isEmpty()) {
                Text("No active package", style = MaterialTheme.typography.bodyLarge)
            } else {
                Text(
                    stack.remainingBytes?.let(::formatBytes) ?: "Unavailable",
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text("remaining")
                val progress = stack.usedPercent?.let { (it / 100.0).coerceIn(0.0, 1.0).toFloat() }
                if (progress != null) LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth())
                Text(
                    "${stack.usedBytes?.let(::formatBytes) ?: "Unavailable"} / " +
                        formatBytes(stack.totalAllowanceBytes),
                )
                InfoRow("Packages", "${plans.size} (${plans.count { !it.consuming }} queued)")
                Text("Per-SIM usage is estimated from locally observed connection sessions.")
                plans.sortedBy { it.priority }.forEachIndexed { index, plan ->
                    val remaining = packageRemaining(plan, currentUsage)
                    InfoRow(plan.packageName ?: "Package ${index + 1}", formatBytes(remaining))
                }
                InfoRow("Today", todayBytes?.let(::formatBytes) ?: "Unavailable")
                InfoRow("Days remaining", calculation?.daysRemaining?.toString() ?: "Unavailable")
                InfoRow(
                    "Recommended daily",
                    calculation?.recommendedDailyUsageBytes?.let(::formatBytes) ?: "Unavailable",
                )
                InfoRow("Status", calculation?.status?.name ?: "Unavailable")
            }
        }
    }
}

@Composable
private fun WifiCurrentCard(
    friendlyName: String?,
    ssid: String?,
    plans: List<DataPlan>,
    currentUsage: Long?,
    todayBytes: Long?,
    unlimited: Boolean,
    resetDay: Int?,
) {
    val consumingPlan = plans.firstOrNull { it.consuming }
    val calculation = consumingPlan?.let {
        if (resetDay != null) {
            val period = DataPlanCalculator.recurringWifiPeriod(resetDay)
            calculate(it.copy(startingUsageBytes = 0, startTime = period.startTime, expiryTime = period.endTime), currentUsage, unlimited)
        } else calculate(it, currentUsage, unlimited)
    }
    val stack = stackCalculation(plans, currentUsage)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(friendlyName ?: ssid ?: "WiFi", style = MaterialTheme.typography.titleLarge)
            if (friendlyName != null) Text(ssid ?: "Unavailable")
            Text("Connected", color = MaterialTheme.colorScheme.primary)
            InfoRow("Today", todayBytes?.let(::formatBytes) ?: "Unavailable")
            InfoRow("Billing period usage", calculation?.usedBytes?.let(::formatBytes) ?: "Unavailable")
            if (unlimited) {
                Text("Unlimited", style = MaterialTheme.typography.headlineSmall)
            } else if (plans.isNotEmpty()) {
                InfoRow("Remaining", stack.remainingBytes?.let(::formatBytes) ?: "Unavailable")
                val progress = stack.usedPercent?.let { (it / 100.0).coerceIn(0.0, 1.0).toFloat() }
                if (progress != null) LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth())
                InfoRow("Reset", resetDay?.let { "Day $it" } ?: "Unavailable")
            } else {
                Text("No WiFi package configured")
            }
        }
    }
}

@Composable
private fun EmptyCurrentCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Text("No active connection", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text("Connect to mobile data or WiFi to see current usage.")
        }
    }
}

@Composable
private fun CompactCard(title: String, subtitle: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(value)
    }
}

private fun calculate(plan: DataPlan, currentUsage: Long?, unlimited: Boolean = false): PlanCalculation =
    DataPlanCalculator.calculate(
        PlanCalculationInput(
            allowanceBytes = plan.allowanceBytes,
            bonusBytes = plan.bonusBytes,
            startingUsageBytes = plan.startingUsageBytes,
            currentUsageBytes = currentUsage,
            startTime = plan.startTime,
            expiryTime = plan.expiryTime,
            unlimited = unlimited,
        ),
    )

private fun stackCalculation(plans: List<DataPlan>, currentUsage: Long?) =
    PackageStackCalculator.calculate(
        plans.map {
            StackPackageInput(
                allowanceBytes = it.allowanceBytes,
                bonusBytes = it.bonusBytes,
                startingUsageBytes = it.startingUsageBytes,
                consuming = it.consuming,
            )
        },
        currentUsage,
    )

private fun packageRemaining(plan: DataPlan, currentUsage: Long?): Long {
    val total = runCatching { Math.addExact(plan.allowanceBytes, plan.bonusBytes) }.getOrDefault(Long.MAX_VALUE)
    if (!plan.consuming || currentUsage == null) return total
    return (total - (currentUsage - plan.startingUsageBytes).coerceAtLeast(0)).coerceAtLeast(0)
}
