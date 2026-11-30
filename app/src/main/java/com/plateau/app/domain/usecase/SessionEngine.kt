package com.plateau.app.domain.usecase

import com.plateau.app.data.local.entity.SetLog
import com.plateau.app.data.repository.ActiveSessionStore
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.SessionRepository
import com.plateau.app.domain.model.ActiveSession
import com.plateau.app.domain.model.SetLogSummary
import com.plateau.app.domain.model.SetRowSnapshot
import com.plateau.app.domain.service.ProgressionEngine
import com.plateau.app.ui.session.SessionUiState
import com.plateau.app.ui.session.SetRow
import com.plateau.app.ui.session.formatWeight
import com.plateau.app.ui.session.parseDecimal
import com.plateau.app.ui.session.parseReps
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

sealed interface OpenResult {
    data object Opened : OpenResult
    data class OtherOpen(val openDayLabel: String, val newDayLabel: String) : OpenResult
    data object NotFound : OpenResult
}

/**
 * La seduta in corso, fuori dalla schermata: sopravvive all'uscita dalla Sessione e (tramite [ActiveSessionStore])
 * alla chiusura del processo. La sessione nel database nasce alla prima serie completata e la sua data è quella
 * della prima serie. Uscire senza serie scarta la seduta; senza attività da [STALE_AFTER_MS] si chiude da sola.
 */
@Singleton
class SessionEngine @Inject constructor(
    private val store: ActiveSessionStore,
    private val planRepository: PlanRepository,
    private val sessionRepository: SessionRepository,
    private val exerciseRepository: ExerciseRepository,
    private val clock: Clock,
) {
    private val _state = MutableStateFlow<SessionUiState?>(null)
    /** Stato per la schermata; null = nessuna seduta aperta. */
    val state: StateFlow<SessionUiState?> = _state.asStateFlow()

    private val _active = MutableStateFlow<ActiveSession?>(null)
    /** La seduta salvata (per servizio, notifica e barra); null = nessuna. */
    val active: StateFlow<ActiveSession?> = _active.asStateFlow()

    private val mutex = Mutex()

    private val _restored = MutableStateFlow(false)
    /** true dopo il primo [restore] (anche senza seduta salvata): prima, "nessuna seduta" non è ancora una risposta. */
    val restored: StateFlow<Boolean> = _restored.asStateFlow()

    /** Chiude la seduta se è senza serie da più di [STALE_AFTER_MS], con la durata fino all'ultima serie. */
    suspend fun closeIfStale() = mutex.withLock { closeIfStaleLocked() }

    private suspend fun closeIfStaleLocked(): Boolean {
        val a = _active.value ?: return false
        val lastActivity = a.lastSetAtMs ?: a.firstSetAtMs ?: return false
        if (clock.millis() - lastActivity <= STALE_AFTER_MS) return false
        endInDb(a, until = lastActivity)
        discard()
        return true
    }
    private var lastSessionSets: List<SetLog> = emptyList()

    suspend fun open(planDayId: String): OpenResult = mutex.withLock { openLocked(planDayId) }

    suspend fun finishAndOpen(planDayId: String): OpenResult = mutex.withLock {
        finishLocked()
        openLocked(planDayId)
    }

    private suspend fun openLocked(planDayId: String): OpenResult {
        closeIfStaleLocked()
        val current = _active.value
        if (current != null) {
            if (current.planDayId == planDayId) return OpenResult.Opened
            val newLabel = planRepository.getActivePlanDetail().first()?.days?.firstOrNull { it.day.id == planDayId }?.day?.label ?: ""
            return OpenResult.OtherOpen(current.dayLabel, newLabel)
        }
        val day = planRepository.getActivePlanDetail().first()?.days?.firstOrNull { it.day.id == planDayId }
        if (day == null || day.exercises.isEmpty()) return OpenResult.NotFound
        val session = ActiveSession(
            planDayId = planDayId,
            dayLabel = day.day.label,
            items = day.exercises,
            exerciseIndex = 0,
            sets = emptyList(),
            weightInput = "",
            repsInput = "",
            sessionId = null,
            firstSetAtMs = null,
            lastSetAtMs = null,
            restEndsAtMs = null,
        )
        loadExercise(session, 0)
        return OpenResult.Opened
    }

    /** Ricarica la seduta salvata all'avvio: recupero già finito = niente recupero; troppo vecchia = chiusa. */
    suspend fun restore() = mutex.withLock {
        try { restoreLocked() } finally { _restored.value = true }
    }

    private suspend fun restoreLocked() {
        if (_active.value != null) return
        val saved = store.load() ?: return
        // senza nessuna serie (app chiusa prima di uscire dalla Sessione) la seduta si scarta, come all'uscita
        if (saved.sessionId == null) { store.clear(); return }
        val now = clock.millis()
        val lastActivity = saved.lastSetAtMs ?: saved.firstSetAtMs
        if (lastActivity != null && now - lastActivity > STALE_AFTER_MS) {
            endInDb(saved, until = saved.lastSetAtMs ?: lastActivity)
            store.clear()
            return
        }
        if (saved.items.isEmpty()) { store.clear(); return }
        val resumed = saved.copy(restEndsAtMs = saved.restEndsAtMs?.takeIf { it > now })
        publish(resumed, buildState(resumed))
    }

    suspend fun onWeightChange(text: String) = edit { it.copy(weightInput = text) }

    suspend fun onRepsChange(text: String) = edit { it.copy(repsInput = text) }

    suspend fun skipRest() = mutex.withLock {
        val a = _active.value ?: return@withLock
        val s = _state.value ?: return@withLock
        publish(a.copy(restEndsAtMs = null), s.copy(restEndsAt = null))
    }

    suspend fun addSet() = mutex.withLock {
        val a = _active.value ?: return@withLock
        val s = _state.value ?: return@withLock
        val rows = s.sets + SetRow(s.sets.size, null, null, false)
        val ns = s.copy(sets = rows, activeSetIndex = rows.indexOfFirst { !it.completed }.let { if (it == -1) rows.size else it })
        publish(a.copy(sets = rows.map { it.snapshot() }), ns)
    }

    suspend fun nextExercise() = mutex.withLock {
        val a = _active.value ?: return@withLock
        val next = a.exerciseIndex + 1
        if (next > a.items.lastIndex) return@withLock
        loadExercise(a, next)
    }

    suspend fun completeSet() = mutex.withLock {
        val a = _active.value ?: return@withLock
        val state = _state.value ?: return@withLock
        val row = state.sets.getOrNull(state.activeSetIndex) ?: return@withLock
        // doppio tocco: un secondo completamento entro un secondo dall'ultimo è lo stesso gesto
        val lastSet = a.lastSetAtMs
        if (lastSet != null && clock.millis() - lastSet < DOUBLE_TAP_MS) return@withLock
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
            _state.value = state.copy(inputError = error)
            return@withLock
        }
        weight!!; reps!!
        val now = clock.instant()
        val id = a.sessionId ?: sessionRepository.startSession(a.planDayId, now.toEpochMilli()).id
        val item = a.items[a.exerciseIndex]
        sessionRepository.logSet(
            SetLog(
                id = UUID.randomUUID().toString(),
                sessionId = id,
                exerciseId = item.exercise.id,
                setIndex = row.index,
                reps = reps,
                weight = weight,
                rpe = null,
                completedAt = now.toEpochMilli(),
            )
        )
        val updatedRows = state.sets.map { if (it.index == row.index) SetRow(it.index, weight, reps, true) else it }
        val best = bestE1rm(updatedRows)
        val lastBest = lastSessionSets.maxOfOrNull { ProgressionEngine.e1rm(it.weight, it.reps) }
        val nextIndex = updatedRows.indexOfFirst { !it.completed }.let { if (it == -1) updatedRows.size else it }
        val restEnd = now.plusSeconds(item.planExercise.restSec.toLong())
        val ns = state.copy(
            sets = updatedRows,
            activeSetIndex = nextIndex,
            // la serie successiva parte dai valori appena fatti
            weightInput = formatWeight(weight),
            repsInput = reps.toString(),
            restEndsAt = restEnd,
            e1rm = best,
            e1rmDelta = lastBest?.let { best?.minus(it) },
            inputError = null,
        )
        publish(
            a.copy(
                sets = updatedRows.map { it.snapshot() },
                weightInput = ns.weightInput,
                repsInput = ns.repsInput,
                sessionId = id,
                firstSetAtMs = a.firstSetAtMs ?: now.toEpochMilli(),
                lastSetAtMs = now.toEpochMilli(),
                restEndsAtMs = restEnd.toEpochMilli(),
            ),
            ns,
        )
    }

    /** Uscita dalla Sessione: senza nessuna serie la seduta si scarta, altrimenti resta aperta in sottofondo. */
    suspend fun leave() = mutex.withLock {
        val a = _active.value ?: return@withLock
        if (a.sessionId == null) discard()
    }

    suspend fun finish() = mutex.withLock { finishLocked() }

    private suspend fun finishLocked() {
        val a = _active.value ?: return
        endInDb(a, until = clock.millis())
        discard()
    }

    /** Serie ancora da fare (esercizio corrente con le righe reali, gli altri con le serie in scheda) ed esercizi coinvolti. */
    fun missingSets(): Pair<Int, Int> {
        val a = _active.value ?: return 0 to 0
        val s = _state.value ?: return 0 to 0
        var sets = 0
        var exercises = 0
        a.items.forEachIndexed { i, item ->
            val missing = when {
                i < a.exerciseIndex -> 0
                i == a.exerciseIndex -> s.sets.count { !it.completed }
                else -> item.planExercise.sets.coerceAtLeast(1)
            }
            if (missing > 0) { sets += missing; exercises++ }
        }
        return sets to exercises
    }

    private suspend fun endInDb(a: ActiveSession, until: Long) {
        val id = a.sessionId ?: return
        val start = a.firstSetAtMs ?: return
        sessionRepository.endSession(id, ((until - start) / 1000).toInt())
    }

    private suspend fun discard() {
        store.clear()
        _active.value = null
        _state.value = null
    }

    private suspend fun loadExercise(a: ActiveSession, index: Int) {
        val pe = a.items[index].planExercise
        lastSessionSets = sessionRepository.getLastSessionSets(a.items[index].exercise.id, a.sessionId).sortedBy { it.setIndex }
        val rows = List(pe.sets.coerceAtLeast(1)) { SetRow(it, null, null, false) }
        val (weight, reps) = prefill(index, a)
        val next = a.copy(exerciseIndex = index, sets = rows.map { it.snapshot() }, weightInput = weight, repsInput = reps, restEndsAtMs = null)
        publish(next, buildState(next, loadHistory = false))
    }

    /** Valori proposti: ultima sessione, poi carico obiettivo, poi repsMin. */
    private fun prefill(index: Int, a: ActiveSession): Pair<String, String> {
        val pe = a.items[index].planExercise
        val last = lastSessionSets.firstOrNull() ?: lastSessionSets.lastOrNull()
        val weight = last?.weight ?: pe.targetWeight
        val reps = last?.reps ?: pe.repsMin
        return (weight?.let(::formatWeight) ?: "") to reps.toString()
    }

    private suspend fun buildState(a: ActiveSession, loadHistory: Boolean = true): SessionUiState {
        val item = a.items[a.exerciseIndex]
        if (loadHistory) lastSessionSets = sessionRepository.getLastSessionSets(item.exercise.id, a.sessionId).sortedBy { it.setIndex }
        val chips = listOfNotNull(item.exercise.primaryMuscleId, item.exercise.secondaryMuscleId)
            .map { exerciseRepository.getMuscleGroupName(it) ?: it }
        val rows = a.sets.map { SetRow(it.index, it.weight, it.reps, it.completed) }
        val best = bestE1rm(rows)
        val lastBest = lastSessionSets.maxOfOrNull { ProgressionEngine.e1rm(it.weight, it.reps) }
        return SessionUiState(
            planDayLabel = a.dayLabel,
            exerciseName = item.exercise.name,
            muscleChips = chips,
            lastTime = lastSessionSets.map { s -> SetLogSummary(s.weight, s.reps, s.completedAt) },
            sets = rows,
            activeSetIndex = rows.indexOfFirst { !it.completed }.let { if (it == -1) rows.size else it },
            weightInput = a.weightInput,
            repsInput = a.repsInput,
            restEndsAt = a.restEndsAtMs?.let(Instant::ofEpochMilli),
            e1rm = best,
            e1rmDelta = if (best != null && lastBest != null) best - lastBest else null,
            exerciseIndex = a.exerciseIndex,
            exerciseCount = a.items.size,
            isLoading = false,
        )
    }

    private fun bestE1rm(rows: List<SetRow>): Double? =
        rows.filter { it.completed }.maxOfOrNull { ProgressionEngine.e1rm(it.weight ?: 0.0, it.reps ?: 0) }

    private suspend fun edit(transform: (ActiveSession) -> ActiveSession) = mutex.withLock {
        val a = _active.value ?: return@withLock
        val s = _state.value ?: return@withLock
        val na = transform(a)
        publish(na, s.copy(weightInput = na.weightInput, repsInput = na.repsInput, inputError = null))
    }

    private suspend fun publish(a: ActiveSession, s: SessionUiState) {
        _active.value = a
        _state.value = s
        store.save(a)
    }

    private fun SetRow.snapshot() = SetRowSnapshot(index, weight, reps, completed)

    companion object {
        const val STALE_AFTER_MS = 6L * 3600_000
        const val DOUBLE_TAP_MS = 1_000L
        const val MAX_WEIGHT_KG = 1000.0
        const val MAX_REPS = 200
    }
}
