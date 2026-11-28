package com.plateau.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.plateau.app.domain.model.RotationSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RotationSettingsRepository @Inject constructor(private val dataStore: DataStore<Preferences>) {
    private val enabledKey = booleanPreferencesKey("rotation_enabled")
    private val keepKey = booleanPreferencesKey("rotation_keep_fundamentals")

    val settings: Flow<RotationSettings> = dataStore.data.map {
        RotationSettings(enabled = it[enabledKey] ?: true, keepFundamentals = it[keepKey] ?: true)
    }

    suspend fun get(): RotationSettings = settings.first()

    suspend fun setEnabled(enabled: Boolean) { dataStore.edit { it[enabledKey] = enabled } }

    suspend fun setKeepFundamentals(keep: Boolean) { dataStore.edit { it[keepKey] = keep } }
}
