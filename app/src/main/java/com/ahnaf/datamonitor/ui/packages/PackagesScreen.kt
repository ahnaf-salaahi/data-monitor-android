package com.ahnaf.datamonitor.ui.packages

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahnaf.datamonitor.data.local.ConnectionType
import com.ahnaf.datamonitor.data.local.entity.DataPlan
import com.ahnaf.datamonitor.data.local.entity.SimProfile
import com.ahnaf.datamonitor.data.local.entity.WifiProfile
import com.ahnaf.datamonitor.ui.DataMonitorViewModel
import com.ahnaf.datamonitor.ui.components.DateSelectionField
import com.ahnaf.datamonitor.ui.components.TimeSelectionField
import com.ahnaf.datamonitor.util.bytesToGB
import com.ahnaf.datamonitor.util.formatBytes
import com.ahnaf.datamonitor.util.gbToBytes
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private data class PackageTarget(
    val type: ConnectionType,
    val profileId: Long,
    val title: String,
    val subtitle: String,
    val sim: SimProfile? = null,
    val wifi: WifiProfile? = null,
)

private data class PackageFormResult(
    val packageName: String?,
    val displayName: String?,
    val allowanceBytes: Long,
    val bonusBytes: Long,
    val startTime: Long,
    val expiryTime: Long?,
    val price: Double?,
    val priority: Int,
)

@Composable
fun PackagesScreen(viewModel: DataMonitorViewModel) {
    val connection by viewModel.connectionState.collectAsStateWithLifecycle()
    val sims by viewModel.simProfiles.collectAsStateWithLifecycle()
    val wifi by viewModel.wifiProfiles.collectAsStateWithLifecycle()
    val plans by viewModel.planHistory.collectAsStateWithLifecycle()
    var formTarget by remember { mutableStateOf<PackageTarget?>(null) }
    var editingPlan by remember { mutableStateOf<DataPlan?>(null) }
    var deletingPlan by remember { mutableStateOf<DataPlan?>(null) }

    val targets = buildList {
        sims.sortedBy { it.slotIndex }.forEach { sim ->
            add(
                PackageTarget(
                    type = ConnectionType.MOBILE,
                    profileId = sim.id,
                    title = sim.customName ?: sim.carrierName,
                    subtitle = "SIM ${sim.slotIndex + 1} • ${sim.carrierName}",
                    sim = sim,
                ),
            )
        }
        wifi.forEach { profile ->
            add(
                PackageTarget(
                    type = ConnectionType.WIFI,
                    profileId = profile.id,
                    title = profile.customName ?: profile.ssid,
                    subtitle = "WiFi • ${profile.ssid}",
                    wifi = profile,
                ),
            )
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Packages", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Add, review, edit, or delete packages for each SIM and WiFi profile.",
            style = MaterialTheme.typography.bodyMedium,
        )
        if (targets.isEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Text(
                    "No SIM or WiFi profiles are available yet. Grant access in Settings and connect once.",
                    modifier = Modifier.padding(18.dp),
                )
            }
        }
        targets.forEach { target ->
            val targetPlans = plans.filter {
                it.connectionType == target.type && it.profileId == target.profileId
            }.sortedWith(compareByDescending<DataPlan> { it.active }.thenBy { it.priority })
            ProfilePackagesCard(
                target = target,
                plans = targetPlans,
                isCurrent = when (target.type) {
                    ConnectionType.MOBILE -> target.sim?.subscriptionId == connection.activeMobileSubscriptionId
                    ConnectionType.WIFI -> target.wifi?.ssid == connection.wifiSsid
                },
                onAdd = { formTarget = target; editingPlan = null },
                onEdit = { plan -> formTarget = target; editingPlan = plan },
                onDelete = { deletingPlan = it },
            )
        }
        Spacer(Modifier.height(8.dp))
    }

    formTarget?.let { target ->
        FullScreenPackageForm(
            target = target,
            existing = editingPlan,
            onDismiss = { formTarget = null; editingPlan = null },
            onSave = { result ->
                val existing = editingPlan
                if (existing != null) {
                    viewModel.updatePlanMetadata(
                        existing,
                        result.packageName,
                        result.allowanceBytes,
                        result.bonusBytes,
                        result.expiryTime,
                        result.price,
                        result.priority,
                    )
                } else if (target.sim != null) {
                    viewModel.startMobilePlan(
                        target.sim,
                        result.allowanceBytes,
                        result.bonusBytes,
                        result.startTime,
                        result.expiryTime,
                        result.price,
                        result.displayName,
                        result.priority,
                        result.packageName,
                    )
                } else if (target.wifi != null) {
                    viewModel.startWifiPlan(
                        target.wifi,
                        result.packageName,
                        result.allowanceBytes,
                        result.bonusBytes,
                        result.startTime,
                        result.expiryTime,
                        result.price,
                        result.priority,
                    )
                }
                formTarget = null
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
                        "This package is currently consuming usage. The next eligible package will be promoted."
                    } else {
                        "This package record will be permanently removed."
                    },
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.deletePlan(plan); deletingPlan = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deletingPlan = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ProfilePackagesCard(
    target: PackageTarget,
    plans: List<DataPlan>,
    isCurrent: Boolean,
    onAdd: () -> Unit,
    onEdit: (DataPlan) -> Unit,
    onDelete: (DataPlan) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(target.title, style = MaterialTheme.typography.titleLarge)
                    Text(target.subtitle, style = MaterialTheme.typography.bodySmall)
                }
                if (isCurrent) Text("CONNECTED", color = MaterialTheme.colorScheme.primary)
            }
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text("Add package") }
            HorizontalDivider()
            Text("Added packages", style = MaterialTheme.typography.titleMedium)
            if (plans.isEmpty()) Text("No packages added", style = MaterialTheme.typography.bodyMedium)
            plans.forEach { plan ->
                PackageRow(plan, onEdit = { onEdit(plan) }, onDelete = { onDelete(plan) })
            }
        }
    }
}

@Composable
private fun PackageRow(plan: DataPlan, onEdit: () -> Unit, onDelete: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text(plan.packageName ?: "Unnamed package", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    when {
                        !plan.active -> "ARCHIVED"
                        plan.consuming -> "ACTIVE"
                        else -> "QUEUED"
                    },
                    color = if (plan.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Text("${formatBytes(plan.allowanceBytes)} + ${formatBytes(plan.bonusBytes)} bonus")
            Text("Start ${formatDate(plan.startTime)} • Expiry ${plan.expiryTime?.let(::formatDate) ?: "Not set"}")
            Text("Priority ${plan.priority} • Price ${plan.price?.toString() ?: "Not set"}")
            Row {
                TextButton(onClick = onEdit) { Text("Edit") }
                TextButton(onClick = onDelete) { Text("Delete") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullScreenPackageForm(
    target: PackageTarget,
    existing: DataPlan?,
    onDismiss: () -> Unit,
    onSave: (PackageFormResult) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    var packageName by remember(existing?.id) { mutableStateOf(existing?.packageName.orEmpty()) }
    var displayName by remember(target.profileId) { mutableStateOf(target.sim?.customName.orEmpty()) }
    var allowance by remember(existing?.id) { mutableStateOf(existing?.allowanceBytes?.let(::bytesToGB)?.toString().orEmpty()) }
    var bonus by remember(existing?.id) { mutableStateOf(existing?.bonusBytes?.let(::bytesToGB)?.toString() ?: "0") }
    var startDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var startTime by remember { mutableStateOf(formatTime(System.currentTimeMillis())) }
    var expiryDate by remember(existing?.id) { mutableStateOf(existing?.expiryTime?.let(::formatDate).orEmpty()) }
    var expiryTime by remember(existing?.id) { mutableStateOf(existing?.expiryTime?.let(::formatTime) ?: "23:59") }
    var price by remember(existing?.id) { mutableStateOf(existing?.price?.toString().orEmpty()) }
    var priority by remember(existing?.id) { mutableStateOf(existing?.priority?.toString() ?: "0") }
    var error by remember { mutableStateOf<String?>(null) }

    BackHandler(onBack = onDismiss)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = true,
        ),
    ) {
        Surface(Modifier.fillMaxSize()) {
            Scaffold(
                topBar = {
                    CenterAlignedTopAppBar(
                        title = { Text(if (existing == null) "Add package" else "Edit package") },
                        navigationIcon = { TextButton(onClick = onDismiss) { Text("Cancel") } },
                        actions = {
                            TextButton(onClick = {
                                runCatching {
                                    val allowanceBytes = gbToBytes(allowance.toDouble())
                                    require(allowanceBytes > 0) { "Allowance must be greater than zero" }
                                    val start = existing?.startTime ?: parseDateTime(startDate, startTime)
                                    val expiry = expiryDate.takeIf(String::isNotBlank)?.let { parseDateTime(it, expiryTime) }
                                    require(expiry == null || expiry > start) { "Expiry must be after start" }
                                    onSave(
                                        PackageFormResult(
                                            packageName = packageName.trim().ifBlank { null },
                                            displayName = displayName.trim().ifBlank { null },
                                            allowanceBytes = allowanceBytes,
                                            bonusBytes = gbToBytes(bonus.ifBlank { "0" }.toDouble()),
                                            startTime = start,
                                            expiryTime = expiry,
                                            price = price.takeIf(String::isNotBlank)?.toDouble(),
                                            priority = priority.ifBlank { "0" }.toInt(),
                                        ),
                                    )
                                }.onFailure { error = it.message ?: "Check the package details" }
                            }) { Text("Save") }
                        },
                    )
                },
            ) { padding ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding).imePadding()
                        .clearFocusOnBackgroundTap(focusManager),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(target.title, style = MaterialTheme.typography.headlineSmall)
                        Text(target.subtitle, style = MaterialTheme.typography.bodyMedium)
                        if (existing != null) {
                            Text(
                                "Editing metadata keeps the original usage baseline and activation time.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        OutlinedTextField(
                            packageName, { packageName = it }, Modifier.fillMaxWidth(),
                            label = { Text("Package name") }, placeholder = { Text("Example: Monthly 20 GB") },
                            singleLine = true,
                        )
                        if (target.sim != null) {
                            OutlinedTextField(
                                displayName, { displayName = it }, Modifier.fillMaxWidth(),
                                label = { Text("SIM display name") }, placeholder = { Text(target.sim.carrierName) },
                                singleLine = true,
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PackageNumberField("Allowance GB", allowance, { allowance = it }, Modifier.weight(1f))
                            PackageNumberField("Bonus GB", bonus, { bonus = it }, Modifier.weight(1f))
                        }
                        if (existing == null) {
                            Text("Activation", style = MaterialTheme.typography.titleMedium)
                            Text("Choose Start now for a recharge activated today.", style = MaterialTheme.typography.bodySmall)
                            DateSelectionField("Start date", startDate) { startDate = it }
                            TimeSelectionField("Start time", startTime) { startTime = it }
                            OutlinedButton(
                                onClick = {
                                    val now = System.currentTimeMillis()
                                    startDate = formatDate(now)
                                    startTime = formatTime(now)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Use current date and time") }
                        }
                        Text("Validity", style = MaterialTheme.typography.titleMedium)
                        DateSelectionField("Expiry date", expiryDate, optional = true) { expiryDate = it }
                        if (expiryDate.isNotBlank()) TimeSelectionField("Expiry time", expiryTime) { expiryTime = it }
                        PackageNumberField("Price (optional)", price, { price = it }, Modifier.fillMaxWidth())
                        PackageNumberField("Priority (0 is used first)", priority, { priority = it }, Modifier.fillMaxWidth())
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        Button(
                            onClick = { focusManager.clearFocus() },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Done entering details") }
                        Text(
                            "Tap empty space to hide the keyboard. Save from the top-right corner.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PackageNumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
    )
}

private fun Modifier.clearFocusOnBackgroundTap(focusManager: FocusManager): Modifier =
    pointerInput(focusManager) { detectTapGestures { focusManager.clearFocus() } }

private fun parseDateTime(date: String, time: String): Long =
    LocalDate.parse(date).atTime(LocalTime.parse(time)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun formatDate(time: Long): String =
    Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().toString()

private fun formatTime(time: Long): String =
    Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalTime().withSecond(0).withNano(0).toString()
