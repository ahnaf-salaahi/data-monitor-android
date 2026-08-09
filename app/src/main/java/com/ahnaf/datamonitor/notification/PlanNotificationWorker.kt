package com.ahnaf.datamonitor.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.ahnaf.datamonitor.MainActivity
import com.ahnaf.datamonitor.data.local.AppDatabase
import com.ahnaf.datamonitor.data.local.ConnectionType
import com.ahnaf.datamonitor.data.preferences.NotificationPreferences
import com.ahnaf.datamonitor.domain.DataPlanCalculator
import com.ahnaf.datamonitor.domain.DataPlanStatus
import com.ahnaf.datamonitor.domain.PlanCalculationInput
import com.ahnaf.datamonitor.network.usage.MeasurementQuality
import com.ahnaf.datamonitor.network.usage.NetworkUsageReader
import com.ahnaf.datamonitor.network.usage.UsageNetworkType
import com.ahnaf.datamonitor.ui.DataMonitorViewModel
import com.ahnaf.datamonitor.util.formatBytes
import kotlinx.coroutines.flow.first

class PlanNotificationWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val preferences = NotificationPreferences(applicationContext)
        val settings = preferences.current()
        if (!settings.lowDataWarning && !settings.expiryWarning && !settings.highUsageWarning) {
            return Result.success()
        }
        if (
            android.os.Build.VERSION.SDK_INT >= 33 &&
            applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val now = System.currentTimeMillis()
        val database = AppDatabase.getInstance(applicationContext)
        val plans = database.dataPlanDao().observeHistory().first().filter { it.active && it.consuming }
        if (plans.isEmpty()) return Result.success()
        val reader = NetworkUsageReader(applicationContext)
        val mobile = reader.queryCumulative(UsageNetworkType.MOBILE, DataMonitorViewModel.UsageBaselineEpoch)
        val wifi = reader.queryCumulative(UsageNetworkType.WIFI, DataMonitorViewModel.UsageBaselineEpoch)
        val mobileToday = reader.queryToday(UsageNetworkType.MOBILE)
        val wifiToday = reader.queryToday(UsageNetworkType.WIFI)
        createChannel()

        plans.forEach { plan ->
            val cumulative = if (plan.connectionType == ConnectionType.MOBILE) mobile else wifi
            if (cumulative.quality == MeasurementQuality.UNAVAILABLE) return@forEach
            val calculation = DataPlanCalculator.calculate(
                PlanCalculationInput(
                    allowanceBytes = plan.allowanceBytes,
                    bonusBytes = plan.bonusBytes,
                    startingUsageBytes = plan.startingUsageBytes,
                    currentUsageBytes = cumulative.totalBytes,
                    startTime = plan.activatedTime ?: plan.startTime,
                    expiryTime = plan.expiryTime,
                ),
                now,
            )
            if (settings.lowDataWarning && calculation.remainingPercent != null &&
                calculation.remainingPercent <= LowPercent
            ) {
                val critical = calculation.remainingPercent <= CriticalPercent
                notifyOnce(
                    preferences,
                    "low_${plan.id}_${critical}",
                    now,
                    if (critical) "Critical data level" else "Low data warning",
                    "${formatBytes(calculation.remainingBytes ?: 0)} remaining",
                    plan.id.toInt(),
                )
            }
            if (settings.expiryWarning && calculation.daysRemaining != null &&
                calculation.daysRemaining in 0..ExpiryDays
            ) {
                notifyOnce(
                    preferences,
                    "expiry_${plan.id}",
                    now,
                    "Package expiring soon",
                    "${calculation.daysRemaining} days remaining",
                    (plan.id + 10_000).toInt(),
                )
            }
            val today = if (plan.connectionType == ConnectionType.MOBILE) mobileToday else wifiToday
            if (settings.highUsageWarning && calculation.recommendedDailyUsageBytes != null &&
                today.quality != MeasurementQuality.UNAVAILABLE &&
                today.totalBytes > calculation.recommendedDailyUsageBytes * HighUsageMultiplier
            ) {
                notifyOnce(
                    preferences,
                    "high_${plan.id}",
                    now,
                    "High data usage",
                    "Today: ${formatBytes(today.totalBytes)}",
                    (plan.id + 20_000).toInt(),
                )
            }
        }
        return Result.success()
    }

    private suspend fun notifyOnce(
        preferences: NotificationPreferences,
        key: String,
        now: Long,
        title: String,
        text: String,
        id: Int,
    ) {
        if (!preferences.mayNotify(key, now, MinimumNotificationInterval)) return
        val openApp = PendingIntent.getActivity(
            applicationContext,
            id,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, ChannelId)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        applicationContext.getSystemService(NotificationManager::class.java).notify(id, notification)
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            ChannelId,
            "Data plan warnings",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = "Optional allowance, expiry, and high-usage warnings" }
        applicationContext.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    private companion object {
        const val ChannelId = "data_plan_warnings"
        const val LowPercent = 20.0
        const val CriticalPercent = 10.0
        const val ExpiryDays = 3
        const val HighUsageMultiplier = 1.25
        const val MinimumNotificationInterval = 24 * 60 * 60 * 1000L
    }
}
