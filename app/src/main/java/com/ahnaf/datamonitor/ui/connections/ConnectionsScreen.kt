package com.ahnaf.datamonitor.ui.connections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahnaf.datamonitor.data.local.ConnectionType
import com.ahnaf.datamonitor.data.local.entity.DataPlan
import com.ahnaf.datamonitor.data.local.entity.SimProfile
import com.ahnaf.datamonitor.data.local.entity.WifiProfile
import com.ahnaf.datamonitor.ui.DataMonitorViewModel
import com.ahnaf.datamonitor.util.bytesToGB
import com.ahnaf.datamonitor.util.formatBytes
import com.ahnaf.datamonitor.util.gbToBytes
import com.ahnaf.datamonitor.ui.components.DateSelectionField
import com.ahnaf.datamonitor.ui.components.TimeSelectionField
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Composable
fun ConnectionsScreen(viewModel: DataMonitorViewModel) {
    val connection by viewModel.connectionState.collectAsStateWithLifecycle()
    val profiles by viewModel.simProfiles.collectAsStateWithLifecycle()
    val wifiProfiles by viewModel.wifiProfiles.collectAsStateWithLifecycle()
    val plans by viewModel.planHistory.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<SimProfile?>(null) }
    var historyProfile by remember { mutableStateOf<SimProfile?>(null) }
    var editingWifi by remember { mutableStateOf<WifiProfile?>(null) }
    var wifiHistory by remember { mutableStateOf<WifiProfile?>(null) }
    val detectedIds = connection.activeSubscriptions.map { it.subscriptionId }.toSet()
    val detectedProfiles = profiles.filter { it.subscriptionId in detectedIds }.sortedBy { it.slotIndex }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Connections", style = MaterialTheme.typography.headlineMedium)
        Text("MOBILE", style = MaterialTheme.typography.titleMedium)
        if (detectedProfiles.isEmpty()) {
            Text("No SIM information available. Check SIM Access in Settings.")
        }
        detectedProfiles.forEach { profile ->
            SimCard(
                profile = profile,
                activeData = profile.subscriptionId == connection.activeMobileSubscriptionId,
                onEdit = { editing = profile },
            )
        }
        Text("WIFI", style = MaterialTheme.typography.titleMedium)
        val currentWifi = wifiProfiles.firstOrNull { it.ssid == connection.wifiSsid }
        if (currentWifi == null) {
            Text("Connect to WiFi to configure its packages.")
        } else {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(currentWifi.customName ?: currentWifi.ssid, style = MaterialTheme.typography.titleLarge)
                    if (currentWifi.customName != null) Text(currentWifi.ssid)
                    TextButton(onClick = { editingWifi = currentWifi }) { Text("Add package") }
                    TextButton(onClick = { wifiHistory = currentWifi }) { Text("View packages") }
                }
            }
        }
    }

    editing?.let { profile ->
        val activePlan = plans.firstOrNull {
            it.active && it.consuming && it.connectionType == ConnectionType.MOBILE && it.profileId == profile.id
        }
        EditSimDialog(
            profile = profile,
            activePlan = activePlan,
            onDismiss = { editing = null },
            onSave = { name ->
                viewModel.saveSimName(profile, name)
                editing = null
            },
            onStartPackage = { packageName, name, allowance, bonus, start, expiry, price, priority ->
                viewModel.startMobilePlan(
                    profile, allowance, bonus, start, expiry, price, name, priority, packageName,
                )
                editing = null
            },
            onViewHistory = {
                historyProfile = profile
                editing = null
            },
        )
    }

    historyProfile?.let { profile ->
        PreviousPackagesDialog(
            profile = profile,
            plans = plans.filter {
                it.connectionType == ConnectionType.MOBILE && it.profileId == profile.id
            },
            onDismiss = { historyProfile = null },
            onUpdate = viewModel::updatePlanMetadata,
            onDelete = viewModel::deletePlan,
        )
    }
    editingWifi?.let { profile ->
        NewWifiPackageDialog(
            profile = profile,
            onDismiss = { editingWifi = null },
            onSave = { packageName, allowance, bonus, start, expiry, price, priority ->
                viewModel.startWifiPlan(
                    profile, packageName, allowance, bonus, start, expiry, price, priority,
                )
                editingWifi = null
            },
        )
    }
    wifiHistory?.let { profile ->
        WifiPackagesDialog(
            title = profile.customName ?: profile.ssid,
            plans = plans.filter {
                it.connectionType == ConnectionType.WIFI && it.profileId == profile.id
            },
            onDismiss = { wifiHistory = null },
            onUpdate = viewModel::updatePlanMetadata,
            onDelete = viewModel::deletePlan,
        )
    }
}

@Composable
private fun WifiPackagesDialog(
    title: String,
    plans: List<DataPlan>,
    onDismiss: () -> Unit,
    onUpdate: (DataPlan, String?, Long, Long, Long?, Double?, Int) -> Unit,
    onDelete: (DataPlan) -> Unit,
) {
    var editing by remember { mutableStateOf<DataPlan?>(null) }
    var deleting by remember { mutableStateOf<DataPlan?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$title packages") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (plans.isEmpty()) Text("No packages")
                plans.sortedByDescending { it.startTime }.forEach { plan ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(plan.packageName ?: "Unnamed package", style = MaterialTheme.typography.titleMedium)
                            Text(if (!plan.active) "Archived" else if (plan.consuming) "Consuming" else "Queued")
                            Text("${formatBytes(plan.allowanceBytes)} + ${formatBytes(plan.bonusBytes)}")
                            Row {
                                TextButton(onClick = { editing = plan }) { Text("Edit") }
                                TextButton(onClick = { deleting = plan }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
    editing?.let { plan ->
        EditPackageDialog(plan, { editing = null }) { name, allowance, bonus, expiry, price, priority ->
            onUpdate(plan, name, allowance, bonus, expiry, price, priority)
            editing = null
        }
    }
    deleting?.let { plan ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete package?") },
            text = { Text("This package record will be permanently removed.") },
            confirmButton = { Button(onClick = { onDelete(plan); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun NewWifiPackageDialog(
    profile: WifiProfile,
    onDismiss: () -> Unit,
    onSave: (String?, Long, Long, Long, Long?, Double?, Int) -> Unit,
) {
    var packageName by remember { mutableStateOf("") }
    var allowance by remember { mutableStateOf("") }
    var bonus by remember { mutableStateOf("0") }
    var startDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var startTime by remember { mutableStateOf(formatTime(System.currentTimeMillis())) }
    var expiryDate by remember { mutableStateOf("") }
    var expiryTime by remember { mutableStateOf("23:59") }
    var price by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("0") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New WiFi package") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(profile.customName ?: profile.ssid)
                OutlinedTextField(packageName, { packageName = it }, label = { Text("Package name (optional)") })
                NumberField("Allowance GB", allowance) { allowance = it }
                NumberField("Bonus GB", bonus) { bonus = it }
                DateSelectionField("Start date", startDate) { startDate = it }
                TimeSelectionField("Start time", startTime) { startTime = it }
                OutlinedButton(onClick = {
                    val now = System.currentTimeMillis()
                    startDate = formatDate(now)
                    startTime = formatTime(now)
                }, modifier = Modifier.fillMaxWidth()) { Text("Start now") }
                DateSelectionField("Expiry date", expiryDate, true) { expiryDate = it }
                if (expiryDate.isNotBlank()) TimeSelectionField("Expiry time", expiryTime) { expiryTime = it }
                NumberField("Price (optional)", price) { price = it }
                NumberField("Priority", priority) { priority = it }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = {
                runCatching {
                    val start = parseDateTime(startDate, startTime)
                    val expiry = expiryDate.takeIf(String::isNotBlank)?.let { parseDateTime(it, expiryTime) }
                    require(expiry == null || expiry > start) { "Expiry must be after start" }
                    onSave(
                        packageName.ifBlank { null }, gbToBytes(allowance.toDouble()),
                        gbToBytes(bonus.ifBlank { "0" }.toDouble()), start, expiry,
                        price.takeIf(String::isNotBlank)?.toDouble(), priority.toInt(),
                    )
                }.onFailure { error = it.message ?: "Invalid package details" }
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SimCard(profile: SimProfile, activeData: Boolean, onEdit: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(profile.customName ?: profile.carrierName, style = MaterialTheme.typography.titleLarge)
                    if (profile.customName != null) Text(profile.carrierName)
                }
                if (activeData) Text("ACTIVE DATA", color = MaterialTheme.colorScheme.primary)
            }
            Text("SIM slot ${profile.slotIndex + 1}")
            TextButton(onClick = onEdit) { Text("Edit") }
        }
    }
}

@Composable
private fun EditSimDialog(
    profile: SimProfile,
    activePlan: DataPlan?,
    onDismiss: () -> Unit,
    onSave: (String?) -> Unit,
    onStartPackage: (String?, String?, Long, Long, Long, Long?, Double?, Int) -> Unit,
    onViewHistory: () -> Unit,
) {
    var name by remember(profile.id) { mutableStateOf(profile.customName.orEmpty()) }
    var packageName by remember { mutableStateOf("") }
    var allowance by remember(activePlan?.id) {
        mutableStateOf(activePlan?.allowanceBytes?.let(::bytesToGB)?.toString().orEmpty())
    }
    var bonus by remember(activePlan?.id) {
        mutableStateOf(activePlan?.bonusBytes?.let(::bytesToGB)?.toString() ?: "0")
    }
    var startDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var startTime by remember { mutableStateOf(formatTime(System.currentTimeMillis())) }
    var expiryDate by remember { mutableStateOf("") }
    var expiryTime by remember { mutableStateOf("23:59") }
    var price by remember(activePlan?.id) { mutableStateOf(activePlan?.price?.toString().orEmpty()) }
    var priority by remember { mutableStateOf("0") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit SIM") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReadOnlyValue("Carrier", profile.carrierName)
                ReadOnlyValue("SIM slot", (profile.slotIndex + 1).toString())
                OutlinedTextField(name, { name = it }, label = { Text("Display name") }, singleLine = true)
                Text("Package", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    packageName,
                    { packageName = it },
                    label = { Text("Package name (optional)") },
                    singleLine = true,
                )
                NumberField("Allowance GB", allowance) { allowance = it }
                NumberField("Bonus GB", bonus) { bonus = it }
                DateSelectionField("Start date", startDate) { startDate = it }
                TimeSelectionField("Start time", startTime) { startTime = it }
                OutlinedButton(
                    onClick = {
                        val now = System.currentTimeMillis()
                        startDate = formatDate(now)
                        startTime = formatTime(now)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Start now") }
                DateSelectionField("Expiry date", expiryDate, optional = true) { expiryDate = it }
                if (expiryDate.isNotBlank()) {
                    TimeSelectionField("Expiry time", expiryTime) { expiryTime = it }
                }
                NumberField("Price (optional)", price) { price = it }
                NumberField("Priority (0 is first)", priority) { priority = it }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    onClick = {
                        runCatching {
                            val allowanceBytes = gbToBytes(allowance.toDouble())
                            val bonusBytes = gbToBytes(bonus.ifBlank { "0" }.toDouble())
                            val start = parseDateTime(startDate, startTime)
                            val expiry = expiryDate.takeIf(String::isNotBlank)?.let {
                                parseDateTime(it, expiryTime)
                            }
                            require(expiry == null || expiry > start) { "Expiry must be after start" }
                            onStartPackage(
                                packageName.ifBlank { null },
                                name.ifBlank { null },
                                allowanceBytes,
                                bonusBytes,
                                start,
                                expiry,
                                price.takeIf(String::isNotBlank)?.toDouble(),
                                priority.ifBlank { "0" }.toInt(),
                            )
                        }.onFailure { error = it.message ?: "Invalid package details" }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Start New Package") }
                OutlinedButton(onClick = onViewHistory, modifier = Modifier.fillMaxWidth()) {
                    Text("View Previous Packages")
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name.ifBlank { null }) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PreviousPackagesDialog(
    profile: SimProfile,
    plans: List<DataPlan>,
    onDismiss: () -> Unit,
    onUpdate: (DataPlan, String?, Long, Long, Long?, Double?, Int) -> Unit,
    onDelete: (DataPlan) -> Unit,
) {
    var editingPlan by remember { mutableStateOf<DataPlan?>(null) }
    var deletingPlan by remember { mutableStateOf<DataPlan?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${profile.customName ?: profile.carrierName} packages") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (plans.isEmpty()) Text("No previous packages")
                plans.sortedByDescending { it.startTime }.forEach { plan ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                when {
                                    !plan.active -> "Archived"
                                    plan.consuming -> "Consuming · Priority ${plan.priority}"
                                    else -> "Queued · Priority ${plan.priority}"
                                },
                            )
                            Text(plan.packageName ?: "Unnamed package", style = MaterialTheme.typography.titleMedium)
                            Text("${formatBytes(plan.allowanceBytes)} + ${formatBytes(plan.bonusBytes)}")
                            Text("Started ${formatDate(plan.startTime)}")
                            Text("Expires ${plan.expiryTime?.let(::formatDate) ?: "Unavailable"}")
                            Text("Price ${plan.price?.toString() ?: "Unavailable"}")
                            Row {
                                TextButton(onClick = { editingPlan = plan }) { Text("Edit") }
                                TextButton(onClick = { deletingPlan = plan }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
    editingPlan?.let { plan ->
        EditPackageDialog(
            plan = plan,
            onDismiss = { editingPlan = null },
            onSave = { packageName, allowance, bonus, expiry, price, priority ->
                onUpdate(plan, packageName, allowance, bonus, expiry, price, priority)
                editingPlan = null
            },
        )
    }
    deletingPlan?.let { plan ->
        AlertDialog(
            onDismissRequest = { deletingPlan = null },
            title = { Text("Delete package?") },
            text = {
                Text(
                    if (plan.consuming) {
                        "This package is currently consuming usage. The next queued package will be promoted."
                    } else {
                        "This package record will be permanently removed."
                    },
                )
            },
            confirmButton = {
                Button(onClick = { onDelete(plan); deletingPlan = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deletingPlan = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun EditPackageDialog(
    plan: DataPlan,
    onDismiss: () -> Unit,
    onSave: (String?, Long, Long, Long?, Double?, Int) -> Unit,
) {
    var packageName by remember(plan.id) { mutableStateOf(plan.packageName.orEmpty()) }
    var allowance by remember(plan.id) { mutableStateOf(bytesToGB(plan.allowanceBytes).toString()) }
    var bonus by remember(plan.id) { mutableStateOf(bytesToGB(plan.bonusBytes).toString()) }
    var expiry by remember(plan.id) { mutableStateOf(plan.expiryTime?.let(::formatDate).orEmpty()) }
    var expiryTime by remember(plan.id) {
        mutableStateOf(plan.expiryTime?.let(::formatTime) ?: "23:59")
    }
    var price by remember(plan.id) { mutableStateOf(plan.price?.toString().orEmpty()) }
    var priority by remember(plan.id) { mutableStateOf(plan.priority.toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit package") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Usage baseline and activation time will not change.")
                OutlinedTextField(
                    packageName,
                    { packageName = it },
                    label = { Text("Package name (optional)") },
                    singleLine = true,
                )
                NumberField("Allowance GB", allowance) { allowance = it }
                NumberField("Bonus GB", bonus) { bonus = it }
                DateSelectionField("Expiry date", expiry, optional = true) { expiry = it }
                if (expiry.isNotBlank()) TimeSelectionField("Expiry time", expiryTime) { expiryTime = it }
                NumberField("Price (optional)", price) { price = it }
                NumberField("Priority", priority) { priority = it }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = {
                runCatching {
                    onSave(
                        packageName.ifBlank { null },
                        gbToBytes(allowance.toDouble()),
                        gbToBytes(bonus.ifBlank { "0" }.toDouble()),
                        expiry.takeIf(String::isNotBlank)?.let { parseDateTime(it, expiryTime) },
                        price.takeIf(String::isNotBlank)?.toDouble(),
                        priority.toInt(),
                    )
                }.onFailure { error = it.message ?: "Invalid package details" }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ReadOnlyValue(label: String, value: String) {
    Column { Text(label, style = MaterialTheme.typography.labelMedium); Text(value) }
}

@Composable
private fun NumberField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        onValueChange,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
    )
}

private fun parseDateTime(date: String, time: String): Long =
    LocalDate.parse(date).atTime(LocalTime.parse(time)).atZone(ZoneId.systemDefault())
        .toInstant().toEpochMilli()

private fun formatDate(time: Long): String =
    Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().toString()

private fun formatTime(time: Long): String =
    Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalTime()
        .withSecond(0).withNano(0).toString()
