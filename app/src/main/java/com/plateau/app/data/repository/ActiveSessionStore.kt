package com.plateau.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.plateau.app.domain.model.ActiveSession
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** La seduta in corso come JSON in DataStore; un JSON illeggibile vale "nessuna seduta" e viene cancellato. */
@Singleton
class ActiveSessionStore @Inject constructor(private val dataStore: DataStore<Preferences>) {
    private val key = stringPreferencesKey("active_session_json")
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun load(): ActiveSession? {
        val raw = dataStore.data.first()[key] ?: return null
        return try {
            json.decodeFromString(ActiveSession.serializer(), raw)
        } catch (e: SerializationException) {
            clear(); null
        } catch (e: IllegalArgumentException) {
            clear(); null
        }
    }

    suspend fun save(session: ActiveSession) {
        val raw = json.encodeToString(ActiveSession.serializer(), session)
        dataStore.edit { it[key] = raw }
    }

    suspend fun clear() { dataStore.edit { it.remove(key) } }
}
