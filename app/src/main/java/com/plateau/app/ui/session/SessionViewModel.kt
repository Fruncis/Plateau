package com.plateau.app.ui.session

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.domain.usecase.OpenResult
import com.plateau.app.domain.usecase.SessionEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Schermata Sessione sopra [SessionEngine]: la seduta vive nell'engine, così uscire dalla schermata non la perde.
 * Uscire senza serie la scarta; con almeno una serie resta aperta in sottofondo.
 */
@HiltViewModel
class SessionViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val engine: SessionEngine,
) : ViewModel() {

    private val planDayId: String? = savedStateHandle.get<String>(ARG_PLAN_DAY_ID)

    private enum class Status { LOADING, READY, NOT_FOUND, FINISHED }
    private val status = MutableStateFlow(Status.LOADING)

    val uiState: StateFlow<SessionUiState> = combine(engine.state, status) { s, st ->
        when (st) {
            Status.LOADING -> SessionUiState()
            Status.NOT_FOUND -> SessionUiState(isLoading = false, notFound = true)
            Status.FINISHED -> (s ?: SessionUiState(isLoading = false)).copy(isFinished = true, restEndsAt = null)
            Status.READY -> s ?: SessionUiState(isLoading = false, isFinished = true)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SessionUiState())

    init {
        viewModelScope.launch {
            val id = planDayId
            status.value = when (if (id == null) OpenResult.NotFound else engine.open(id)) {
                OpenResult.NotFound -> Status.NOT_FOUND
                // un'altra seduta è aperta: la schermata mostra quella (la Home chiede prima di cambiarla)
                is OpenResult.OtherOpen, OpenResult.Opened -> Status.READY
            }
        }
    }

    fun onWeightChange(text: String) { viewModelScope.launch { engine.onWeightChange(text) } }
    fun onRepsChange(text: String) { viewModelScope.launch { engine.onRepsChange(text) } }
    fun onCompleteSet() { viewModelScope.launch { engine.completeSet() } }
    fun onSkipRest() { viewModelScope.launch { engine.skipRest() } }
    fun onAddSet() { viewModelScope.launch { engine.addSet() } }
    fun onNextExercise() { viewModelScope.launch { engine.nextExercise() } }

    fun onFinish() {
        viewModelScope.launch {
            engine.finish()
            status.value = Status.FINISHED
        }
    }

    /** Serie ancora da fare ed esercizi coinvolti (per la conferma di "Termina"). */
    fun missingSets(): Pair<Int, Int> = engine.missingSets()

    /** Indietro: la seduta resta aperta in sottofondo (senza serie viene scartata). */
    fun onLeave(then: () -> Unit) {
        viewModelScope.launch {
            engine.leave()
            then()
        }
    }

    companion object {
        const val ARG_PLAN_DAY_ID = "planDayId"
        const val MAX_WEIGHT_KG = SessionEngine.MAX_WEIGHT_KG
        const val MAX_REPS = SessionEngine.MAX_REPS
    }
}
