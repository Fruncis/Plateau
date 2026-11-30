package com.plateau.app.ui.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.plateau.app.domain.model.ActiveSession
import com.plateau.app.domain.usecase.SessionEngine
import com.plateau.app.notification.WorkoutSessionController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** La seduta aperta per la navigazione (notifica → Sessione, barra) e la richiesta unica di "Attività fisica". */
@HiltViewModel
class ActiveSessionViewModel @Inject constructor(
    private val engine: SessionEngine,
    private val dataStore: DataStore<Preferences>,
    private val controller: WorkoutSessionController,
) : ViewModel() {
    val active: StateFlow<ActiveSession?> = engine.active
    val restored: StateFlow<Boolean> = engine.restored

    /** All'apertura dell'app: una seduta ferma da troppo tempo si chiude (anche se il telefono ha dormito). */
    fun checkStale() { viewModelScope.launch { engine.closeIfStale() } }

    private val askedKey = booleanPreferencesKey("activity_permission_asked")

    /** null mentre legge. */
    val activityAsked: StateFlow<Boolean?> = dataStore.data.map { it[askedKey] ?: false }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Risposta al permesso "Attività fisica": se concesso la seduta passa al servizio. */
    fun onActivityPermissionResult() = controller.refresh()

    fun markActivityAsked() { viewModelScope.launch { dataStore.edit { it[askedKey] = true } } }
}
