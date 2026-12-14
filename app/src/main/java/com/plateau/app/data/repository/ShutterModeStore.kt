package com.plateau.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.plateau.app.domain.body.ShutterMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** L'ultimo modo di scatto scelto, così alla foto successiva è già lì. */
@Singleton
class ShutterModeStore @Inject constructor(private val dataStore: DataStore<Preferences>) {
    private val key = stringPreferencesKey("shutter_mode")

    val mode: Flow<ShutterMode> = dataStore.data.map { prefs ->
        ShutterMode.entries.firstOrNull { it.name == prefs[key] } ?: ShutterMode.MANUAL
    }

    suspend fun set(mode: ShutterMode) { dataStore.edit { it[key] = mode.name } }
}
