package com.plateau.app.ui.plans

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.entity.PlanDay
import com.plateau.app.data.local.entity.PlanExercise
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.domain.model.PlanDetail
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Stato di caricamento: distingue "non ancora letto" da "nessuna scheda". */
sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>
}

@HiltViewModel
class PlansViewModel @Inject constructor(repository: PlanRepository) : ViewModel() {
    val active: StateFlow<Loadable<PlanDetail?>> = repository.getActivePlanDetail()
        .map<PlanDetail?, Loadable<PlanDetail?>> { Loadable.Ready(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Loadable.Loading)

    val archived: StateFlow<List<PlanDetail>> = repository.observeArchivedPlans()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

/** Dettaglio di una scheda per id: la stessa UI per la scheda attiva e per quelle in archivio. */
@HiltViewModel
class PlanDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: PlanRepository,
) : ViewModel() {
    val planId: String = checkNotNull(savedStateHandle["planId"])

    val plan: StateFlow<Loadable<PlanDetail?>> = repository.observePlanDetail(planId)
        .map<PlanDetail?, Loadable<PlanDetail?>> { Loadable.Ready(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Loadable.Loading)

    fun activate() = viewModelScope.launch { repository.activatePlan(planId) }
    fun archive() = viewModelScope.launch { repository.archivePlan(planId) }
}

/** Modifica scheda: ogni cambio si salva subito su Room (vedi docs/adr/ADR-001). */
@HiltViewModel
class PlanEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: PlanRepository,
    exerciseRepository: ExerciseRepository,
) : ViewModel() {
    val planId: String = checkNotNull(savedStateHandle["planId"])

    val plan: StateFlow<Loadable<PlanDetail?>> = repository.observePlanDetail(planId)
        .map<PlanDetail?, Loadable<PlanDetail?>> { Loadable.Ready(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Loadable.Loading)

    val catalog: StateFlow<List<Exercise>> = exerciseRepository.getAllExercises()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun rename(name: String) = viewModelScope.launch { if (name.isNotBlank()) repository.renamePlan(planId, name) }
    fun updateDay(day: PlanDay) = viewModelScope.launch { repository.updateDay(day) }
    fun deleteDay(dayId: String) = viewModelScope.launch { repository.deleteDay(dayId) }
    fun addDay(label: String) = viewModelScope.launch { repository.addDay(planId, label, null) }
    fun update(exercise: PlanExercise) = viewModelScope.launch { repository.updatePlanExercise(exercise) }
    fun remove(id: String) = viewModelScope.launch { repository.removePlanExercise(id) }
    fun addExercise(dayId: String, exerciseId: String) = viewModelScope.launch {
        repository.addExerciseToDay(dayId, exerciseId, sets = 3, repsMin = 8, repsMax = 10)
    }
}

/** Struttura proposta per una scheda nuova. */
enum class PlanTemplate(val label: String, val dayLabels: List<String>) {
    Empty("Vuota", listOf("Giorno 1", "Giorno 2", "Giorno 3", "Giorno 4", "Giorno 5", "Giorno 6", "Giorno 7")),
    FullBody("Full body", listOf("Full body A", "Full body B", "Full body C", "Full body D", "Full body E", "Full body F", "Full body G")),
    UpperLower("Upper/Lower", listOf("Upper A", "Lower A", "Upper B", "Lower B", "Upper C", "Lower C", "Upper D")),
    PushPullLegs("Push/Pull/Legs", listOf("Push A", "Pull A", "Legs A", "Push B", "Pull B", "Legs B", "Push C")),
    ;

    val defaultDays: Int get() = when (this) { Empty -> 3; FullBody -> 3; UpperLower -> 4; PushPullLegs -> 6 }
}

/** Giorni ISO proposti in base a quanti allenamenti a settimana (1 = lunedì). */
fun defaultWeekdays(count: Int): List<Int> = when (count) {
    1 -> listOf(1); 2 -> listOf(1, 4); 3 -> listOf(1, 3, 5); 4 -> listOf(1, 2, 4, 5)
    5 -> listOf(1, 2, 3, 5, 6); 6 -> listOf(1, 2, 3, 4, 5, 6); else -> (1..7).toList()
}

@HiltViewModel
class NewPlanViewModel @Inject constructor(private val repository: PlanRepository) : ViewModel() {
    /** Crea la scheda e ritorna il suo id a [onCreated] (per aprire subito Modifica scheda). */
    fun create(name: String, goal: String, days: List<Pair<String, Int?>>, activate: Boolean, onCreated: (String) -> Unit) {
        viewModelScope.launch { onCreated(repository.createPlan(name, goal, days, activate)) }
    }
}
