package com.ahnaf.datamonitor.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahnaf.datamonitor.ui.DataMonitorViewModel
import com.ahnaf.datamonitor.ui.HistoryRange
import com.ahnaf.datamonitor.network.usage.MeasurementQuality
import com.ahnaf.datamonitor.util.formatBytes
import java.time.Instant
import java.time.ZoneId

@Composable
fun HistoryScreen(viewModel: DataMonitorViewModel) {
    val plans by viewModel.planHistory.collectAsStateWithLifecycle()
    val usage by viewModel.historyUsage.collectAsStateWithLifecycle()
    var selectedRange by remember { mutableStateOf(HistoryRange.TODAY) }
    LaunchedEffect(selectedRange) { viewModel.loadHistory(selectedRange) }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("History", style = MaterialTheme.typography.headlineMedium)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HistoryRange.entries.forEach { range ->
                FilterChip(
                    selected = selectedRange == range,
                    onClick = { selectedRange = range },
                    label = { Text(range.label()) },
                )
            }
        }
        usage?.let { summary ->
            val mobile = summary.mobile.totalBytes.takeIf {
                summary.mobile.quality != MeasurementQuality.UNAVAILABLE
            }
            val wifi = summary.wifi.totalBytes.takeIf {
                summary.wifi.quality != MeasurementQuality.UNAVAILABLE
            }
            val total = if (mobile != null || wifi != null) (mobile ?: 0) + (wifi ?: 0) else null
            Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Text("TOTAL", style = MaterialTheme.typography.labelLarge)
                    Text(total?.let(::formatBytes) ?: "Unavailable", style = MaterialTheme.typography.headlineSmall)
                    Text("MOBILE  ${mobile?.let(::formatBytes) ?: "Unavailable"}")
                    Text("WIFI  ${wifi?.let(::formatBytes) ?: "Unavailable"}")
                    Text(
                        "Profile/network attribution is estimated from connection context.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        Text("Package History", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 14.dp))
        if (plans.isEmpty()) {
            Text("No package history", modifier = Modifier.padding(top = 16.dp))
        } else {
            LazyColumn(
                modifier = Modifier.padding(top = 12.dp).weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(plans, key = { it.id }) { plan ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                "${plan.connectionType.name} · " + when {
                                    !plan.active -> "Archived"
                                    plan.consuming -> "Consuming"
                                    else -> "Queued"
                                },
                            )
                            Text("${formatBytes(plan.allowanceBytes)} + ${formatBytes(plan.bonusBytes)}")
                            Text("Started ${formatDate(plan.startTime)}")
                            Text("Expires ${plan.expiryTime?.let(::formatDate) ?: "Unavailable"}")
                        }
                    }
                }
            }
        }
    }
}

private fun HistoryRange.label(): String = when (this) {
    HistoryRange.TODAY -> "Today"
    HistoryRange.SEVEN_DAYS -> "7 Days"
    HistoryRange.THIRTY_DAYS -> "30 Days"
    HistoryRange.CURRENT_PLAN -> "Current Plan"
}

private fun formatDate(time: Long): String =
    Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().toString()
