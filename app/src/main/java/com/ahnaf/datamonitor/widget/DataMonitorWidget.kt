package com.ahnaf.datamonitor.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.action.clickable
import androidx.glance.LocalSize
import androidx.glance.appwidget.cornerRadius
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider
import androidx.compose.ui.graphics.Color
import com.ahnaf.datamonitor.MainActivity
import com.ahnaf.datamonitor.data.local.AppDatabase
import com.ahnaf.datamonitor.data.local.ConnectionType
import com.ahnaf.datamonitor.data.local.entity.DataPlan
import com.ahnaf.datamonitor.domain.DataPlanCalculator
import com.ahnaf.datamonitor.domain.PlanCalculationInput
import com.ahnaf.datamonitor.domain.PackageStackCalculator
import com.ahnaf.datamonitor.domain.StackPackageInput
import com.ahnaf.datamonitor.network.CurrentConnection
import com.ahnaf.datamonitor.network.NetworkMonitor
import com.ahnaf.datamonitor.network.usage.MeasurementQuality
import com.ahnaf.datamonitor.network.usage.NetworkUsageReader
import com.ahnaf.datamonitor.network.usage.UsageNetworkType
import com.ahnaf.datamonitor.network.usage.UsageSessionCoordinator
import com.ahnaf.datamonitor.ui.DataMonitorViewModel
import com.ahnaf.datamonitor.util.InternetSettings
import com.ahnaf.datamonitor.util.formatBytes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneId

class DataMonitorWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(
        setOf(
            DpSize(250.dp, 220.dp),
            DpSize(320.dp, 430.dp),
            DpSize(360.dp, 650.dp),
        ),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetSnapshotReader(context).read()
        provideContent {
            WidgetContent(
                snapshot,
                InternetSettings.intent(context),
                android.content.Intent(context, MainActivity::class.java),
            )
        }
    }
}

class DataMonitorWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DataMonitorWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetRefreshScheduler.schedule(context)
    }

    override fun onDisabled(context: Context) {
        WidgetRefreshScheduler.cancel(context)
        super.onDisabled(context)
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: androidx.glance.action.ActionParameters,
    ) {
        DataMonitorWidget().updateAll(context)
    }
}

private data class WidgetSnapshot(
    val connection: CurrentConnection,
    val name: String,
    val todayBytes: Long?,
    val periodUsageBytes: Long?,
    val remainingBytes: Long?,
    val totalBytes: Long?,
    val daysRemaining: Int?,
    val unlimited: Boolean,
    val sim1Remaining: Long?,
    val sim2Remaining: Long?,
    val packageLines: List<String> = emptyList(),
    val activePackageRows: List<WidgetPackage> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis(),
)

private data class WidgetPackage(
    val profileName: String,
    val packageName: String,
    val remainingBytes: Long,
    val totalBytes: Long,
    val usedBytes: Long,
    val expiry: String,
    val consuming: Boolean,
)

private class WidgetSnapshotReader(private val context: Context) {
    suspend fun read(): WidgetSnapshot {
        val monitor = NetworkMonitor(context)
        monitor.start()
        val initial = monitor.state.value
        val connection = if (
            initial.connection == CurrentConnection.WIFI && initial.wifiSsid == null
        ) {
            withTimeoutOrNull(1_500) {
                monitor.state.first { state ->
                    state.connection != CurrentConnection.WIFI ||
                        state.wifiSsid != null ||
                        state.wifiSsidStatus != com.ahnaf.datamonitor.network.InformationStatus.UNAVAILABLE
                }
            } ?: initial
        } else {
            initial
        }
        monitor.close()
        val db = AppDatabase.getInstance(context)
        val usageReader = NetworkUsageReader(context)
        val coordinator = UsageSessionCoordinator(
            db, usageReader, DataMonitorViewModel.UsageBaselineEpoch,
        )
        coordinator.reconcile(connection)
        val allPackageRows = buildAllPackageRows(db, coordinator)

        return when (connection.connection) {
            CurrentConnection.MOBILE -> {
                val profile = connection.activeMobileSubscriptionId?.let {
                    db.simProfileDao().getBySubscriptionId(it)
                }
                val plans = profile?.let {
                    db.dataPlanDao().getActivePlans(ConnectionType.MOBILE, it.id)
                }.orEmpty()
                val plan = plans.firstOrNull { it.consuming }
                val attributed = profile?.let {
                    coordinator.attributedTotal(ConnectionType.MOBILE, it.id)
                }
                val today = usageReader.queryToday(UsageNetworkType.MOBILE)
                val calculation = plan?.calculate(
                    attributed,
                )
                val stack = plans.calculateStack(
                    attributed,
                )
                WidgetSnapshot(
                    connection = CurrentConnection.MOBILE,
                    name = profile?.customName ?: profile?.carrierName ?: "Mobile",
                    todayBytes = today.totalBytes.takeIf { today.quality != MeasurementQuality.UNAVAILABLE },
                    periodUsageBytes = stack.usedBytes,
                    remainingBytes = stack.remainingBytes,
                    totalBytes = stack.totalAllowanceBytes,
                    daysRemaining = calculation?.daysRemaining,
                    unlimited = false,
                    sim1Remaining = calculation?.remainingBytes.takeIf { profile?.slotIndex == 0 },
                    sim2Remaining = calculation?.remainingBytes.takeIf { profile?.slotIndex == 1 },
                    packageLines = plans.packageLines(attributed),
                    activePackageRows = allPackageRows,
                )
            }
            CurrentConnection.WIFI -> {
                val profile = connection.wifiSsid?.let { db.wifiProfileDao().getBySsid(it) }
                val plan = profile?.let {
                    db.dataPlanDao().getActivePlans(ConnectionType.WIFI, it.id)
                        .firstOrNull { plan -> plan.consuming }
                }
                val attributed = profile?.let {
                    coordinator.attributedTotal(ConnectionType.WIFI, it.id)
                }
                val today = usageReader.queryToday(UsageNetworkType.WIFI)
                val calculation = plan?.calculate(
                    attributed,
                    profile?.unlimited == true,
                )
                val plans = profile?.let {
                    db.dataPlanDao().getActivePlans(ConnectionType.WIFI, it.id)
                }.orEmpty()
                val stack = plans.calculateStack(
                    attributed,
                )
                WidgetSnapshot(
                    connection = CurrentConnection.WIFI,
                    name = profile?.customName ?: connection.wifiSsid ?: "WiFi",
                    todayBytes = today.totalBytes.takeIf { today.quality != MeasurementQuality.UNAVAILABLE },
                    periodUsageBytes = stack.usedBytes,
                    remainingBytes = stack.remainingBytes,
                    totalBytes = stack.totalAllowanceBytes,
                    daysRemaining = calculation?.daysRemaining,
                    unlimited = profile?.unlimited == true,
                    sim1Remaining = null,
                    sim2Remaining = null,
                    packageLines = plans.packageLines(attributed),
                    activePackageRows = allPackageRows,
                )
            }
            CurrentConnection.NONE -> WidgetSnapshot(
                CurrentConnection.NONE, "No connection", null, null, null, null, null, false, null, null,
            )
        }
    }

    private fun DataPlan.calculate(currentUsage: Long?, unlimited: Boolean = false) =
        DataPlanCalculator.calculate(
            PlanCalculationInput(
                allowanceBytes,
                bonusBytes,
                startingUsageBytes,
                currentUsage,
                activatedTime ?: startTime,
                expiryTime,
                unlimited,
            ),
        )

    private fun List<DataPlan>.calculateStack(currentUsage: Long?) =
        PackageStackCalculator.calculate(
            map {
                StackPackageInput(
                    allowanceBytes = it.allowanceBytes,
                    bonusBytes = it.bonusBytes,
                    startingUsageBytes = it.startingUsageBytes,
                    consuming = it.consuming,
                )
            },
            currentUsage,
        )

    private fun List<DataPlan>.packageLines(currentUsage: Long?): List<String> =
        sortedBy { it.priority }.mapIndexed { index, plan ->
            val total = runCatching {
                Math.addExact(plan.allowanceBytes, plan.bonusBytes)
            }.getOrDefault(Long.MAX_VALUE)
            val remaining = if (plan.consuming && currentUsage != null) {
                (total - (currentUsage - plan.startingUsageBytes).coerceAtLeast(0)).coerceAtLeast(0)
            } else total
            "${plan.packageName ?: "Package ${index + 1}"}: ${formatBytes(remaining)}"
        }

    private suspend fun buildAllPackageRows(
        db: AppDatabase,
        coordinator: UsageSessionCoordinator,
    ): List<WidgetPackage> = buildList {
        db.simProfileDao().observeAll().first().forEach { profile ->
            val usage = coordinator.attributedTotal(ConnectionType.MOBILE, profile.id)
            val plans = db.dataPlanDao().getActivePlans(ConnectionType.MOBILE, profile.id)
            plans.sortedBy { it.priority }.forEachIndexed { index, plan ->
                add(
                    packageRow(
                        "SIM ${profile.slotIndex + 1} ${profile.customName ?: profile.carrierName}",
                        plan,
                        index,
                        usage,
                    ),
                )
            }
        }
        db.wifiProfileDao().observeAll().first().forEach { profile ->
            val usage = coordinator.attributedTotal(ConnectionType.WIFI, profile.id)
            val plans = db.dataPlanDao().getActivePlans(ConnectionType.WIFI, profile.id)
            plans.sortedBy { it.priority }.forEachIndexed { index, plan ->
                add(packageRow("WiFi ${profile.customName ?: profile.ssid}", plan, index, usage))
            }
        }
    }

    private fun packageRow(profile: String, plan: DataPlan, index: Int, usage: Long): WidgetPackage {
        val total = runCatching { Math.addExact(plan.allowanceBytes, plan.bonusBytes) }
            .getOrDefault(Long.MAX_VALUE)
        val remaining = if (plan.consuming) {
            (total - (usage - plan.startingUsageBytes).coerceAtLeast(0)).coerceAtLeast(0)
        } else total
        val expiry = plan.expiryTime?.let {
            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        } ?: "No expiry"
        return WidgetPackage(
            profileName = profile,
            packageName = plan.packageName ?: "Package ${index + 1}",
            remainingBytes = remaining,
            totalBytes = total,
            usedBytes = (total - remaining).coerceAtLeast(0),
            expiry = expiry,
            consuming = plan.consuming,
        )
    }
}

@Composable
private fun LegacyWidgetContent(
    snapshot: WidgetSnapshot,
    internetIntent: android.content.Intent,
    openAppIntent: android.content.Intent,
) {
    val normalText = TextStyle(color = ColorProvider(Color(0xFF161616), Color.White))
    val boldText = TextStyle(
        color = ColorProvider(Color(0xFF161616), Color.White),
        fontWeight = FontWeight.Bold,
    )
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(Color.White, Color(0xFF161616)))
            .clickable(actionStartActivity(openAppIntent))
            .padding(14.dp),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(snapshot.name, style = boldText)
                Text(
                    when (snapshot.connection) {
                        CurrentConnection.MOBILE -> "MOBILE · ACTIVE"
                        CurrentConnection.WIFI -> "WIFI · CONNECTED"
                        CurrentConnection.NONE -> "OFFLINE"
                    },
                    style = normalText,
                )
            }
            Text("Internet", style = boldText, modifier = GlanceModifier.clickable(actionStartActivity(internetIntent)))
            Spacer(GlanceModifier.width(12.dp))
            Text(
                "↻ Refresh",
                style = boldText,
                modifier = GlanceModifier.clickable(actionRunCallback<RefreshWidgetAction>()),
            )
        }
        Spacer(GlanceModifier.height(8.dp))
        if (snapshot.unlimited) {
            Text("Unlimited", style = boldText)
        } else {
            Text(
                "Remaining: ${snapshot.remainingBytes?.let(::formatBytes) ?: "Unavailable"}",
                style = boldText,
            )
            Text(
                "Used / total: ${snapshot.periodUsageBytes?.let(::formatBytes) ?: "Unavailable"} / " +
                    (snapshot.totalBytes?.let(::formatBytes) ?: "Unavailable"),
                style = normalText,
            )
            if (snapshot.periodUsageBytes != null && snapshot.totalBytes != null && snapshot.totalBytes > 0) {
                LinearProgressIndicator(
                    progress = (snapshot.periodUsageBytes.toFloat() / snapshot.totalBytes)
                        .coerceIn(0f, 1f),
                    modifier = GlanceModifier.fillMaxWidth(),
                )
            }
        }
        Text("Today: ${snapshot.todayBytes?.let(::formatBytes) ?: "Unavailable"}", style = normalText)
        snapshot.daysRemaining?.let { Text("$it days remaining", style = normalText) }
        Text("ACTIVE PACKAGES", style = boldText)
        if (snapshot.activePackageRows.isEmpty()) Text("No active packages", style = normalText)
        snapshot.activePackageRows.forEach { Text(it.profileName, style = normalText) }
    }
}

@Composable
private fun CreativeWidgetContentDraft(
    snapshot: WidgetSnapshot,
    internetIntent: android.content.Intent,
    openAppIntent: android.content.Intent,
) {
    val size = LocalSize.current
    val text = widgetColor(0xFFF5F3FF)
    val muted = widgetColor(0xFFA9B1C7)
    val purple = widgetColor(0xFFA78BFA)
    val green = widgetColor(0xFF4ADE80)
    val blue = widgetColor(0xFF38BDF8)
    val normal = TextStyle(color = text, fontSize = 13.sp)
    val quiet = TextStyle(color = muted, fontSize = 12.sp)
    val bold = TextStyle(color = text, fontWeight = FontWeight.Bold, fontSize = 15.sp)

    Column(
        modifier = GlanceModifier.fillMaxSize()
            .background(widgetColor(0xFF070B18))
            .clickable(actionStartActivity(openAppIntent))
            .padding(12.dp),
    ) {
        ConnectionHeader(snapshot, internetIntent, text, quiet, purple)
        Spacer(GlanceModifier.height(10.dp))
        UsageOverview(snapshot, text, quiet, green, bold)
        Spacer(GlanceModifier.height(11.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Text("▤  ACTIVE PACKAGES", style = bold, modifier = GlanceModifier.defaultWeight())
            Text("${snapshot.activePackageRows.size} active", style = TextStyle(color = purple, fontSize = 12.sp))
        }
        Spacer(GlanceModifier.height(7.dp))
        if (snapshot.activePackageRows.isEmpty()) Text("No active packages", style = quiet)
        val maximumCards = when {
            size.height >= 600.dp -> snapshot.activePackageRows.size
            size.height >= 430.dp -> 3
            else -> 2
        }
        snapshot.activePackageRows.take(maximumCards).forEachIndexed { index, item ->
            PackageCard(item, if (index % 2 == 0) green else blue, normal, quiet, bold)
            Spacer(GlanceModifier.height(7.dp))
        }
        if (snapshot.activePackageRows.size > maximumCards) {
            Text("+${snapshot.activePackageRows.size - maximumCards} more — resize or open app", style = quiet)
        }
        if (size.height >= 520.dp) {
            Spacer(GlanceModifier.defaultWeight())
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                QuickAction("⇅", "Internet", green, actionStartActivity(internetIntent), bold)
                Spacer(GlanceModifier.width(7.dp))
                QuickAction("◔", "History", blue, actionStartActivity(openAppIntent), bold)
                Spacer(GlanceModifier.width(7.dp))
                QuickAction("▤", "Plans", purple, actionStartActivity(openAppIntent), bold)
                Spacer(GlanceModifier.width(7.dp))
                QuickAction("⚙", "Settings", widgetColor(0xFFFB923C), actionStartActivity(openAppIntent), bold)
            }
        }
        Spacer(GlanceModifier.height(8.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Text("◷ Updated ${formatUpdatedTime(snapshot.updatedAt)}", style = quiet, modifier = GlanceModifier.defaultWeight())
            Text(
                "Refresh  ↻",
                style = TextStyle(color = purple, fontWeight = FontWeight.Bold, fontSize = 12.sp),
                modifier = GlanceModifier.clickable(actionRunCallback<RefreshWidgetAction>()),
            )
        }
    }
}

@Composable
private fun WidgetContent(
    snapshot: WidgetSnapshot,
    internetIntent: android.content.Intent,
    openAppIntent: android.content.Intent,
) {
    val size = LocalSize.current
    val text = widgetColor(0xFFF5F3FF)
    val muted = widgetColor(0xFFA9B1C7)
    val purple = widgetColor(0xFFA78BFA)
    val green = widgetColor(0xFF4ADE80)
    val blue = widgetColor(0xFF38BDF8)
    val normal = TextStyle(color = text, fontSize = 13.sp)
    val quiet = TextStyle(color = muted, fontSize = 12.sp)
    val bold = TextStyle(color = text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    Column(
        modifier = GlanceModifier.fillMaxSize().background(widgetColor(0xFF070B18))
            .clickable(actionStartActivity(openAppIntent)).padding(12.dp),
    ) {
        ConnectionHeader(snapshot, internetIntent, text, quiet, purple)
        Spacer(GlanceModifier.height(10.dp))
        UsageOverview(snapshot, text, quiet, green, bold)
        Spacer(GlanceModifier.height(11.dp))
        PackagesSection(snapshot, size.height, purple, green, blue, normal, quiet, bold)
        if (size.height >= 520.dp) Spacer(GlanceModifier.defaultWeight())
        if (size.height >= 520.dp) QuickActionsSection(internetIntent, openAppIntent, green, blue, purple, bold)
        Spacer(GlanceModifier.height(8.dp))
        WidgetFooter(snapshot.updatedAt, purple, quiet)
    }
}

@Composable
private fun PackagesSection(
    snapshot: WidgetSnapshot,
    height: androidx.compose.ui.unit.Dp,
    purple: androidx.glance.unit.ColorProvider,
    green: androidx.glance.unit.ColorProvider,
    blue: androidx.glance.unit.ColorProvider,
    normal: TextStyle,
    quiet: TextStyle,
    bold: TextStyle,
) {
    val maximumCards = if (height >= 430.dp) 3 else 2
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Text("ACTIVE PACKAGES", style = bold, modifier = GlanceModifier.defaultWeight())
            Text("${snapshot.activePackageRows.size} active", style = TextStyle(color = purple, fontSize = 12.sp))
        }
        Spacer(GlanceModifier.height(7.dp))
        if (snapshot.activePackageRows.isEmpty()) Text("No active packages", style = quiet)
        snapshot.activePackageRows.take(maximumCards).forEachIndexed { index, item ->
            PackageCard(item, if (index % 2 == 0) green else blue, normal, quiet, bold)
            Spacer(GlanceModifier.height(7.dp))
        }
        if (snapshot.activePackageRows.size > maximumCards) {
            Text("+${snapshot.activePackageRows.size - maximumCards} more - open app", style = quiet)
        }
    }
}

@Composable
private fun QuickActionsSection(
    internetIntent: android.content.Intent,
    openAppIntent: android.content.Intent,
    green: androidx.glance.unit.ColorProvider,
    blue: androidx.glance.unit.ColorProvider,
    purple: androidx.glance.unit.ColorProvider,
    bold: TextStyle,
) {
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        QuickAction("NET", "Internet", green, actionStartActivity(internetIntent), bold)
        Spacer(GlanceModifier.width(7.dp))
        QuickAction(
            "HIS", "History", blue,
            actionStartActivity(android.content.Intent(openAppIntent).putExtra("destination", "history")), bold,
        )
        Spacer(GlanceModifier.width(7.dp))
        QuickAction(
            "PLN", "Plans", purple,
            actionStartActivity(android.content.Intent(openAppIntent).putExtra("destination", "connections")), bold,
        )
        Spacer(GlanceModifier.width(7.dp))
        QuickAction(
            "SET", "Settings", widgetColor(0xFFFB923C),
            actionStartActivity(android.content.Intent(openAppIntent).putExtra("destination", "settings")), bold,
        )
    }
}

@Composable
private fun WidgetFooter(
    updatedAt: Long,
    purple: androidx.glance.unit.ColorProvider,
    quiet: TextStyle,
) {
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        Text("Updated ${formatUpdatedTime(updatedAt)}", style = quiet, modifier = GlanceModifier.defaultWeight())
        Text(
            "Refresh",
            style = TextStyle(color = purple, fontWeight = FontWeight.Bold, fontSize = 12.sp),
            modifier = GlanceModifier.clickable(actionRunCallback<RefreshWidgetAction>()),
        )
    }
}

@Composable
private fun ConnectionHeader(
    snapshot: WidgetSnapshot,
    internetIntent: android.content.Intent,
    text: androidx.glance.unit.ColorProvider,
    quiet: TextStyle,
    purple: androidx.glance.unit.ColorProvider,
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().background(widgetColor(0xFF17112F))
            .cornerRadius(18.dp).padding(14.dp),
    ) {
        Text(
            if (snapshot.connection == CurrentConnection.WIFI) "◉" else "▥",
            style = TextStyle(color = purple, fontWeight = FontWeight.Bold, fontSize = 27.sp),
        )
        Spacer(GlanceModifier.width(11.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text("CURRENT CONNECTION", style = TextStyle(color = purple, fontSize = 10.sp))
            Text(snapshot.name, style = TextStyle(color = text, fontWeight = FontWeight.Bold, fontSize = 20.sp))
            Text(
                when (snapshot.connection) {
                    CurrentConnection.MOBILE -> "Mobile data  •  Active"
                    CurrentConnection.WIFI -> "WiFi  •  Connected"
                    CurrentConnection.NONE -> "Offline"
                },
                style = quiet,
            )
        }
        Text(
            "Internet",
            style = TextStyle(color = text, fontWeight = FontWeight.Bold, fontSize = 14.sp),
            modifier = GlanceModifier.background(widgetColor(0xFF241D43))
                .cornerRadius(18.dp).padding(horizontal = 11.dp, vertical = 9.dp)
                .clickable(actionStartActivity(internetIntent)),
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            "↻",
            style = TextStyle(color = purple, fontWeight = FontWeight.Bold, fontSize = 22.sp),
            modifier = GlanceModifier.background(widgetColor(0xFF241D43))
                .cornerRadius(20.dp).padding(9.dp)
                .clickable(actionRunCallback<RefreshWidgetAction>()),
        )
    }
}

@Composable
private fun UsageOverview(
    snapshot: WidgetSnapshot,
    text: androidx.glance.unit.ColorProvider,
    quiet: TextStyle,
    green: androidx.glance.unit.ColorProvider,
    bold: TextStyle,
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().background(widgetColor(0xFF0F1628))
            .cornerRadius(16.dp).padding(14.dp),
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text("REMAINING", style = quiet)
            Text(
                if (snapshot.unlimited) "Unlimited" else snapshot.remainingBytes?.let(::formatBytes) ?: "Unavailable",
                style = TextStyle(color = text, fontWeight = FontWeight.Bold, fontSize = 26.sp),
            )
            val left = if (snapshot.remainingBytes != null && snapshot.totalBytes != null && snapshot.totalBytes > 0) {
                (snapshot.remainingBytes * 100 / snapshot.totalBytes).coerceIn(0, 100)
            } else null
            Text(left?.let { "$it% left" } ?: "Usage estimate", style = TextStyle(color = green, fontSize = 12.sp))
        }
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text("USED / TOTAL", style = quiet)
            Text(
                "${snapshot.periodUsageBytes?.let(::formatBytes) ?: "--"} / ${snapshot.totalBytes?.let(::formatBytes) ?: "--"}",
                style = bold,
            )
            Spacer(GlanceModifier.height(7.dp))
            if (snapshot.periodUsageBytes != null && snapshot.totalBytes != null && snapshot.totalBytes > 0) {
                LinearProgressIndicator(
                    progress = (snapshot.periodUsageBytes.toFloat() / snapshot.totalBytes).coerceIn(0f, 1f),
                    modifier = GlanceModifier.fillMaxWidth(),
                )
            }
            Spacer(GlanceModifier.height(7.dp))
            Text("Today  ${snapshot.todayBytes?.let(::formatBytes) ?: "Unavailable"}", style = quiet)
            snapshot.daysRemaining?.let { Text("$it days remaining", style = quiet) }
        }
    }
}

@Composable
private fun PackageCard(
    item: WidgetPackage,
    accent: androidx.glance.unit.ColorProvider,
    normal: TextStyle,
    quiet: TextStyle,
    bold: TextStyle,
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().background(widgetColor(0xFF101827))
            .cornerRadius(14.dp).padding(12.dp),
    ) {
        Text("▣", style = TextStyle(color = accent, fontSize = 24.sp))
        Spacer(GlanceModifier.width(10.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(item.profileName, style = bold)
            Text(
                item.packageName + if (item.consuming) "  •  ACTIVE" else "  •  QUEUED",
                style = TextStyle(color = accent, fontSize = 11.sp),
            )
            Text("Valid until ${item.expiry}", style = quiet)
        }
        Column {
            Text(formatBytes(item.remainingBytes), style = bold)
            Text("of ${formatBytes(item.totalBytes)}", style = quiet)
            Text("${formatBytes(item.usedBytes)} used", style = normal)
        }
    }
}

@Composable
private fun QuickAction(
    icon: String,
    label: String,
    accent: androidx.glance.unit.ColorProvider,
    action: androidx.glance.action.Action,
    textStyle: TextStyle,
) {
    Column(
        modifier = GlanceModifier.width(72.dp).background(widgetColor(0xFF111A2B))
            .cornerRadius(14.dp).padding(vertical = 11.dp, horizontal = 5.dp).clickable(action),
        horizontalAlignment = androidx.glance.layout.Alignment.CenterHorizontally,
    ) {
        Text(icon, style = TextStyle(color = accent, fontSize = 21.sp))
        Text(label, style = textStyle)
    }
}

private fun formatUpdatedTime(time: Long): String =
    Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
        .toLocalTime().withSecond(0).withNano(0).toString()

private fun widgetColor(value: Long): androidx.glance.unit.ColorProvider {
    val color = Color(value)
    return ColorProvider(color, color)
}
