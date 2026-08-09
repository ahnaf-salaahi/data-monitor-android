package com.ahnaf.datamonitor.util

import android.content.Context
import android.content.Intent
import android.provider.Settings

object InternetSettings {
    fun intent(context: Context): Intent {
        val candidates = listOf(
            Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        return candidates.firstOrNull { it.resolveActivity(context.packageManager) != null }
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun open(context: Context) {
        runCatching { context.startActivity(intent(context)) }
            .recoverCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
    }
}
