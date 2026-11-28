package com.plateau.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Consenso al trattamento delle foto del corpo (richiesto prima della prima foto). */
@Singleton
class PhotoConsentStore @Inject constructor(private val dataStore: DataStore<Preferences>) {
    private val key = booleanPreferencesKey("photo_consent_accepted")

    val accepted: Flow<Boolean> = dataStore.data.map { it[key] ?: false }

    suspend fun accept() { dataStore.edit { it[key] = true } }

    suspend fun revoke() { dataStore.edit { it[key] = false } }
}
