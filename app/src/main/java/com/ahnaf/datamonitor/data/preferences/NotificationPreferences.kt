package com.ahnaf.datamonitor.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.notificationDataStore by preferencesDataStore("notification_preferences")

data class NotificationSettings(
    val lowDataWarning: Boolean = false,
    val expiryWarning: Boolean = false,
    val highUsageWarning: Boolean = false,
)

class NotificationPreferences(context: Context) {
    private val dataStore = context.applicationContext.notificationDataStore

    val settings: Flow<NotificationSettings> = dataStore.data.map { values ->
        NotificationSettings(
            lowDataWarning = values[LowData] ?: false,
            expiryWarning = values[Expiry] ?: false,
            highUsageWarning = values[HighUsage] ?: false,
        )
    }

    suspend fun current() = settings.first()

    suspend fun setLowData(enabled: Boolean) = dataStore.edit { it[LowData] = enabled }
    suspend fun setExpiry(enabled: Boolean) = dataStore.edit { it[Expiry] = enabled }
    suspend fun setHighUsage(enabled: Boolean) = dataStore.edit { it[HighUsage] = enabled }

    suspend fun mayNotify(key: String, now: Long, minimumIntervalMillis: Long): Boolean {
        val preferenceKey = longPreferencesKey("last_$key")
        val last = dataStore.data.first()[preferenceKey] ?: 0L
        if (now - last < minimumIntervalMillis) return false
        dataStore.edit { it[preferenceKey] = now }
        return true
    }

    private companion object {
        val LowData = booleanPreferencesKey("low_data_warning")
        val Expiry = booleanPreferencesKey("expiry_warning")
        val HighUsage = booleanPreferencesKey("high_usage_warning")
    }
}
