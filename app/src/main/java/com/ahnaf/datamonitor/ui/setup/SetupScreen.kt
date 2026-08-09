package com.ahnaf.datamonitor.ui.setup

import android.Manifest
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahnaf.datamonitor.network.NetworkMonitor
import com.ahnaf.datamonitor.network.SimSubscription
import com.ahnaf.datamonitor.data.preferences.NotificationPreferences
import com.ahnaf.datamonitor.data.preferences.NotificationSettings
import com.ahnaf.datamonitor.notification.NotificationScheduler
import kotlinx.coroutines.launch

@Composable
fun SetupScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshKey by remember { mutableIntStateOf(0) }

    val simPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { refreshKey++ }
    val wifiPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { refreshKey++ }
    val usageSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { refreshKey++ }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    val notificationPreferences = remember(context) { NotificationPreferences(context) }
    val notificationSettings by notificationPreferences.settings.collectAsStateWithLifecycle(
        initialValue = NotificationSettings(),
    )
    val scope = rememberCoroutineScope()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val usageGranted = remember(refreshKey) { PermissionChecks.hasUsageAccess(context) }
    val simGranted = remember(refreshKey) { PermissionChecks.hasSimAccess(context) }
    val wifiGranted = remember(refreshKey) {
        PermissionChecks.hasWifiIdentificationAccess(context)
    }
    val isDebuggable = remember(context) {
        context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    }

    Scaffold { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = "Settings", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "Data Monitor works with reduced functionality when optional access is denied.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(modifier = Modifier.height(4.dp))

            SetupPermissionCard(
                title = "Usage Access",
                granted = usageGranted,
                explanation = "Allows Android to provide local network-usage statistics.",
                onRequest = {
                    usageSettingsLauncher.launch(usageAccessIntent())
                },
            )

            Text("Notifications", style = MaterialTheme.typography.titleMedium)
            Text(
                "Optional checks run about twice daily and never use a permanent service.",
                style = MaterialTheme.typography.bodySmall,
            )
            NotificationToggle("Low data warning", notificationSettings.lowDataWarning) { enabled ->
                scope.launch {
                    notificationPreferences.setLowData(enabled)
                    val updated = notificationPreferences.current()
                    NotificationScheduler.update(context, updated)
                }
                if (enabled && android.os.Build.VERSION.SDK_INT >= 33) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            NotificationToggle("Package expiry warning", notificationSettings.expiryWarning) { enabled ->
                scope.launch {
                    notificationPreferences.setExpiry(enabled)
                    NotificationScheduler.update(context, notificationPreferences.current())
                }
                if (enabled && android.os.Build.VERSION.SDK_INT >= 33) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            NotificationToggle("High usage warning", notificationSettings.highUsageWarning) { enabled ->
                scope.launch {
                    notificationPreferences.setHighUsage(enabled)
                    NotificationScheduler.update(context, notificationPreferences.current())
                }
                if (enabled && android.os.Build.VERSION.SDK_INT >= 33) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            SetupPermissionCard(
                title = "SIM Access",
                granted = simGranted,
                explanation = "Identifies active SIM subscriptions, slots, and carrier names.",
                onRequest = {
                    simPermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                },
            )
            SetupPermissionCard(
                title = "WiFi Identification",
                granted = wifiGranted,
                explanation = "Lets Android reveal the connected WiFi network name when available.",
                onRequest = {
                    wifiPermissionLauncher.launch(PermissionChecks.wifiPermissions())
                },
            )

            if (isDebuggable) {
                DeveloperDiagnosticsSection(
                    usageGranted = usageGranted,
                    simGranted = simGranted,
                    wifiGranted = wifiGranted,
                )
            }
        }
    }
}

@Composable
private fun NotificationToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun DeveloperDiagnosticsSection(
    usageGranted: Boolean,
    simGranted: Boolean,
    wifiGranted: Boolean,
) {
    val context = LocalContext.current
    val monitor = remember(context) { NetworkMonitor(context) }
    DisposableEffect(monitor) {
        monitor.start()
        onDispose { monitor.close() }
    }

    val state by monitor.state.collectAsStateWithLifecycle()
    val events by monitor.events.collectAsStateWithLifecycle()
    val sim1 = state.activeSubscriptions.firstOrNull { it.slotIndex == 0 }
    val sim2 = state.activeSubscriptions.firstOrNull { it.slotIndex == 1 }

    Spacer(modifier = Modifier.height(12.dp))
    HorizontalDivider()
    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = "Developer Diagnostics",
        style = MaterialTheme.typography.headlineSmall,
    )
    Text(
        text = "Debug builds only - live values",
        style = MaterialTheme.typography.labelMedium,
    )

    DiagnosticsCard {
        DiagnosticRow("Current connection type", state.connection.name)
        DiagnosticRow("Current WiFi SSID", state.wifiSsid.orUnavailable())
        DiagnosticRow(
            "Active data subscription ID",
            state.activeMobileSubscriptionId?.toString().orUnavailable(),
        )
    }

    SimDiagnostics(title = "SIM 1", subscription = sim1)
    SimDiagnostics(title = "SIM 2", subscription = sim2)

    DiagnosticsCard {
        Text(text = "Permissions", style = MaterialTheme.typography.titleMedium)
        DiagnosticRow("Usage Access", grantedLabel(usageGranted))
        DiagnosticRow("Phone/SIM", grantedLabel(simGranted))
        DiagnosticRow("WiFi", grantedLabel(wifiGranted))
    }

    DiagnosticsCard {
        Text(text = "Network callback events", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        if (events.isEmpty()) {
            Text("Unavailable", style = MaterialTheme.typography.bodySmall)
        } else {
            events.asReversed().forEach { event ->
                Text(text = event, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun SimDiagnostics(title: String, subscription: SimSubscription?) {
    DiagnosticsCard {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        DiagnosticRow("Slot", subscription?.slotIndex?.toString().orUnavailable())
        DiagnosticRow(
            "Subscription ID",
            subscription?.subscriptionId?.toString().orUnavailable(),
        )
        DiagnosticRow("Carrier", subscription?.carrierName.orUnavailable())
    }
}

@Composable
private fun DiagnosticsCard(content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = { content() },
        )
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun String?.orUnavailable(): String = this?.takeIf { it.isNotBlank() } ?: "Unavailable"

private fun grantedLabel(granted: Boolean): String = if (granted) "Granted" else "Required"

@Composable
private fun SetupPermissionCard(
    title: String,
    granted: Boolean,
    explanation: String,
    onRequest: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (granted) "Granted" else "Required",
                    color = if (granted) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = explanation, style = MaterialTheme.typography.bodyMedium)
            if (!granted) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = onRequest) {
                    Text(text = "Grant access")
                }
            }
        }
    }
}

private fun usageAccessIntent(): Intent {
    return Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
}
