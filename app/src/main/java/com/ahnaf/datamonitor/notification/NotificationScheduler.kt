package com.ahnaf.datamonitor.notification

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.ahnaf.datamonitor.data.preferences.NotificationSettings
import java.util.concurrent.TimeUnit

object NotificationScheduler {
    private const val WorkName = "data-plan-notification-check"

    fun update(context: Context, settings: NotificationSettings) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!settings.lowDataWarning && !settings.expiryWarning && !settings.highUsageWarning) {
            workManager.cancelUniqueWork(WorkName)
            return
        }
        val request = PeriodicWorkRequestBuilder<PlanNotificationWorker>(12, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        workManager.enqueueUniquePeriodicWork(
            WorkName,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }
}
