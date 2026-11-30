package com.plateau.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.plateau.app.domain.model.ReminderSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Preferenze dei promemoria, ultimo avviso inviato (antiduplicato) e se il permesso è già stato chiesto. */
@Singleton
class ReminderSettingsRepository @Inject constructor(private val dataStore: DataStore<Preferences>) {
    private val enabledKey = booleanPreferencesKey("reminder_enabled")
    private val morningKey = intPreferencesKey("reminder_morning_min")
    private val eveningEnabledKey = booleanPreferencesKey("reminder_evening_enabled")
    private val eveningKey = intPreferencesKey("reminder_evening_min")
    private val lastSentKey = stringPreferencesKey("reminder_last_sent")
    private val askedKey = booleanPreferencesKey("notification_permission_asked")

    val settings: Flow<ReminderSettings> = dataStore.data.map {
        val d = ReminderSettings()
        ReminderSettings(
            enabled = it[enabledKey] ?: d.enabled,
            morningMinute = it[morningKey] ?: d.morningMinute,
            eveningEnabled = it[eveningEnabledKey] ?: d.eveningEnabled,
            eveningMinute = it[eveningKey] ?: d.eveningMinute,
        )
    }

    val permissionAsked: Flow<Boolean> = dataStore.data.map { it[askedKey] ?: false }

    suspend fun get(): ReminderSettings = settings.first()

    suspend fun setEnabled(enabled: Boolean) { dataStore.edit { it[enabledKey] = enabled } }
    suspend fun setMorningMinute(minute: Int) { dataStore.edit { it[morningKey] = minute } }
    suspend fun setEveningEnabled(enabled: Boolean) { dataStore.edit { it[eveningEnabledKey] = enabled } }
    suspend fun setEveningMinute(minute: Int) { dataStore.edit { it[eveningKey] = minute } }

    suspend fun lastSentKey(): String? = dataStore.data.first()[lastSentKey]
    suspend fun markSent(key: String) { dataStore.edit { it[lastSentKey] = key } }

    suspend fun markPermissionAsked() { dataStore.edit { it[askedKey] = true } }
}
