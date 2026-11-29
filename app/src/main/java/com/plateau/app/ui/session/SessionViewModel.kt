package com.plateau.app.ui.session

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.local.entity.SetLog
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.SessionRepository
import com.plateau.app.domain.model.PlanExerciseWithDetails
import com.plateau.app.domain.model.SetLogSummary
import com.plateau.app.domain.service.ProgressionEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/**
 * Sessione di un giorno della scheda. La sessione nel database nasce alla prima serie completata
 * (uscire senza serie non lascia righe vuote) e la sua data è quella della prima serie.
 */
@HiltViewModel
class SessionViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val planRepository: PlanRepository,
    private val sessionRepository: SessionRepository,
    private val exerciseRepository: ExerciseRepository,
    private val clock: Clock
) : ViewModel() {

    private val planDayId: String? = savedStateHandle.get<String>(ARG_PLAN_DAY_ID)

    private val _uiState = MutableStateFlow(SessionUiState())
    val uiState: StateFlow<SessionUiState> = _uiState.asStateFlow()

    private var items: List<PlanExerciseWithDetails> = emptyList()
    private var lastSessionSets: List<SetLog> = emptyList()
    private var sessionId: String? = null
    private var firstSetAt: Instant? = null
    private val mutex = Mutex()

    init {
        viewModelScope.launch {
            val plan = planRepository.getActivePlanDetail().first()
            val day = plan?.days?.firstOrNull { it.day.id == planDayId }
            if (day == null || day.exercises.isEmpty()) {
                _uiState.update { it.copy(isLoading = false, notFound = true) }
                return@launch
            }
            items = day.exercises
            _uiState.update { it.copy(planDayLabel = day.day.label, exerciseCount = items.size) }
            loadExercise(0)
        }
    }

    private suspend fun loadExercise(index: Int) {
        val item = items[index]
        val pe = item.planExercise
        lastSessionSets = sessionRepository.getLastSessionSets(item.exercise.id).sortedBy { it.setIndex }
        val chips = listOfNotNull(item.exercise.primaryMuscleId, item.exercise.secondaryMuscleId)
            .map { exerciseRepository.getMuscleGroupName(it) ?: it }
        val rows = List(pe.sets.coerceAtLeast(1)) { SetRow(it, null, null, false) }
        val (weight, reps) = prefill(pe, 0)
        _uiState.update {
            it.copy(
                exerciseName = item.exercise.name,
                muscleChips = chips,
                lastTime = lastSessionSets.map { s -> SetLogSummary(s.weight, s.reps, s.completedAt) },
                sets = rows,
                activeSetIndex = 0,
                weightInput = weight,
                repsInput = reps,
                restEndsAt = null,
                e1rm = null,
                e1rmDelta = null,
                exerciseIndex = index,
                isLoading = false,
                inputError = null
            )
        }
    }

    /** Valori proposti per la serie [setIndex]: ultima sessione, poi carico obiettivo, poi repsMin. */
    private fun prefill(pe: com.plateau.app.data.local.entity.PlanExercise, setIndex: Int): Pair<String, String> {
        val last = lastSessionSets.getOrNull(setIndex) ?: lastSessionSets.lastOrNull()
        val weight = last?.weight ?: pe.targetWeight
        val reps = last?.reps ?: pe.repsMin
        return (weight?.let(::formatWeight) ?: "") to reps.toString()
    }

    fun onWeightChange(text: String) = _uiState.update { it.copy(weightInput = text, inputError = null) }

    fun onRepsChange(text: String) = _uiState.update { it.copy(repsInput = text, inputError = null) }

    fun onCompleteSet() {
        viewModelScope.launch {
            mutex.withLock { completeSet() }
        }
    }

    private suspend fun completeSet() {
        val state = _uiState.value
        if (items.isEmpty() || state.isFinished) return
        val row = state.sets.getOrNull(state.activeSetIndex) ?: return
        val weight = parseDecimal(state.weightInput)
        val reps = parseReps(state.repsInput)
        val error = when {
            weight == null -> "Inserisci un peso valido"
            weight < 0.0 -> "Il peso non può essere negativo"
            weight > MAX_WEIGHT_KG -> "Peso troppo alto (massimo ${MAX_WEIGHT_KG.toInt()} kg)"
            reps == null || reps <= 0 -> "Inserisci almeno una ripetizione"
            reps > MAX_REPS -> "Ripetizioni troppo alte"
            else -> null
        }
        if (error != null) {
            _uiState.update { it.copy(inputError = error) }
            return
        }
        weight!!; reps!!
        val now = clock.instant()
        val id = sessionId ?: sessionRepository.startSession(planDayId, now.toEpochMilli()).id.also {
            sessionId = it
            firstSetAt = now
        }
        val item = items[state.exerciseIndex]
        sessionRepository.logSet(
            SetLog(
                id = UUID.randomUUID().toString(),
                sessionId = id,
                exerciseId = item.exercise.id,
                setIndex = row.index,
                reps = reps,
                weight = weight,
                rpe = null,
                completedAt = now.toEpochMilli()
            )
        )
        val updatedRows = state.sets.map { if (it.index == row.index) SetRow(it.index, weight, reps, true) else it }
        val best = updatedRows.filter { it.completed }.maxOf { ProgressionEngine.e1rm(it.weight ?: 0.0, it.reps ?: 0) }
        val lastBest = lastSessionSets.maxOfOrNull { ProgressionEngine.e1rm(it.weight, it.reps) }
        val nextIndex = updatedRows.indexOfFirst { !it.completed }.let { if (it == -1) updatedRows.size else it }
        _uiState.update {
            it.copy(
                sets = updatedRows,
                activeSetIndex = nextIndex,
                // la serie successiva parte dai valori appena fatti
                weightInput = formatWeight(weight),
                repsInput = reps.toString(),
                restEndsAt = now.plusSeconds(item.planExercise.restSec.toLong()),
                e1rm = best,
                e1rmDelta = lastBest?.let { best - it },
                inputError = null
            )
        }
    }

    fun onSkipRest() = _uiState.update { it.copy(restEndsAt = null) }

    fun onAddSet() = _uiState.update { s ->
        val rows = s.sets + SetRow(s.sets.size, null, null, false)
        s.copy(sets = rows, activeSetIndex = rows.indexOfFirst { !it.completed })
    }

    fun onNextExercise() {
        val next = _uiState.value.exerciseIndex + 1
        if (next > items.lastIndex) return
        viewModelScope.launch { mutex.withLock { loadExercise(next) } }
    }

    fun onFinish() {
        viewModelScope.launch {
            mutex.withLock {
                val id = sessionId
                val start = firstSetAt
                if (id != null && start != null) {
                    val seconds = ((clock.millis() - start.toEpochMilli()) / 1000).toInt()
                    sessionRepository.endSession(id, seconds)
                }
                _uiState.update { it.copy(isFinished = true, restEndsAt = null) }
            }
        }
    }

    companion object {
        const val ARG_PLAN_DAY_ID = "planDayId"
        const val MAX_WEIGHT_KG = 1000.0
        const val MAX_REPS = 200
    }
}
