package com.plateau.app.ui.discover

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.entity.MuscleGroup
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.UserProfileRepository
import com.plateau.app.domain.service.RecommendationEngine
import com.plateau.app.domain.service.RecommendationReason
import com.plateau.app.domain.service.RestDefaults
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DiscoverFilters(
    val muscleId: String? = null,
    val equipment: String? = null,
    val maxDifficulty: Int? = null,
    val movementPattern: String? = null,
    val searchQuery: String = ""
) {
    val hasActiveFilters: Boolean
        get() = muscleId != null || equipment != null || maxDifficulty != null || movementPattern != null || searchQuery.isNotBlank()
}

data class ExerciseCardModel(val exercise: Exercise, val muscleName: String, val secondaryMuscleName: String?, val inPlan: Boolean)

data class RecommendationCard(val card: ExerciseCardModel, val reasons: List<RecommendationReason>, val score: Double)

data class PlanDayOption(val planDayId: String, val label: String)

data class AddToPlanDefaults(val sets: Int, val repsMin: Int, val repsMax: Int, val restSec: Int)

data class DiscoverUiState(
    val filteredExercises: List<ExerciseCardModel> = emptyList(),
    val recommendations: List<RecommendationCard> = emptyList(),
    val activeFilters: DiscoverFilters = DiscoverFilters(),
    val planDays: List<PlanDayOption> = emptyList(),
    val isEmptyForFilters: Boolean = false,
    val hasActivePlan: Boolean = false,
    val muscles: List<MuscleGroup> = emptyList(),
    val isLoading: Boolean = true,
    /** Senza scheda attiva "Aggiungi alla scheda" mostra l'invito a crearne una. */
    val showCreatePlanPrompt: Boolean = false
)

@HiltViewModel
class DiscoverViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val exerciseRepository: ExerciseRepository,
    private val planRepository: PlanRepository,
    profileRepository: UserProfileRepository
) : ViewModel() {
    /** Filtro iniziale da un link (es. zone carenti del report foto). */
    private val filters = MutableStateFlow(DiscoverFilters(muscleId = savedStateHandle.get<String>(ARG_MUSCLE)))
    private val prompt = MutableStateFlow(false)
    val equipmentOptions = listOf("barbell", "dumbbell", "machine", "cable", "bodyweight", "band")

    @OptIn(ExperimentalCoroutinesApi::class)
    private val filtered = filters.flatMapLatest { f ->
        exerciseRepository.getFilteredExercises(
            muscleId = f.muscleId,
            equipment = f.equipment,
            difficulty = f.maxDifficulty,
            movementPattern = f.movementPattern,
            searchQuery = f.searchQuery.trim().takeIf(String::isNotEmpty)
        )
    }

    private val context = combine(
        planRepository.getActivePlanDetail(),
        profileRepository.getProfile(),
        exerciseRepository.getAllExercises(),
        exerciseRepository.getMuscleGroups()
    ) { plan, profile, catalog, muscles -> Quad(plan, profile, catalog, muscles) }

    val uiState: StateFlow<DiscoverUiState> = combine(filters, filtered, context, prompt) { f, list, ctx, showPrompt ->
        val (plan, profile, catalog, muscles) = ctx
        val names = muscles.associate { it.id to it.name }
        val inPlan = plan?.days?.flatMap { d -> d.exercises.map { it.exercise.id } }?.toSet().orEmpty()
        fun card(ex: Exercise) = ExerciseCardModel(ex, names[ex.primaryMuscleId] ?: ex.primaryMuscleId, ex.secondaryMuscleId?.let { names[it] ?: it }, ex.id in inPlan)
        val level = profile?.level ?: 1
        val equipment = profileRepository.equipmentOf(profile).ifEmpty { setOf(RecommendationEngine.BODYWEIGHT) }
        val recs = RecommendationEngine.recommend(catalog, RecommendationEngine.context(plan, level, equipment), limit = MAX_RECOMMENDATIONS)
        DiscoverUiState(
            filteredExercises = list.map(::card),
            recommendations = recs.map { RecommendationCard(card(it.exercise), it.reasons, it.score) },
            activeFilters = f,
            planDays = plan?.days?.map { PlanDayOption(it.day.id, it.day.label) }.orEmpty(),
            isEmptyForFilters = list.isEmpty() && f.hasActiveFilters,
            hasActivePlan = plan != null,
            muscles = muscles,
            isLoading = false,
            showCreatePlanPrompt = showPrompt
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverUiState())

    fun onMuscleSelected(muscleId: String?) = filters.update { it.copy(muscleId = muscleId) }
    fun onEquipmentSelected(equipment: String?) = filters.update { it.copy(equipment = equipment) }
    fun onDifficultySelected(maxDifficulty: Int?) = filters.update { it.copy(maxDifficulty = maxDifficulty) }
    fun onMovementPatternSelected(pattern: String?) = filters.update { it.copy(movementPattern = pattern) }
    fun onSearchChanged(query: String) = filters.update { it.copy(searchQuery = query) }
    fun clearFilters() { filters.value = DiscoverFilters() }

    /** Chiamato quando l'utente chiede di aggiungere un esercizio: senza scheda attiva mostra l'invito. */
    fun onAddRequested(): Boolean {
        val hasPlan = uiState.value.hasActivePlan
        prompt.value = !hasPlan
        return hasPlan
    }

    fun dismissPrompt() { prompt.value = false }

    fun onAddToPlan(exerciseId: String, planDayId: String, sets: Int, repsMin: Int, repsMax: Int, restSec: Int) {
        if (!uiState.value.hasActivePlan) {
            prompt.value = true
            return
        }
        viewModelScope.launch { planRepository.addExercise(planDayId, exerciseId, sets, repsMin, repsMax, restSec) }
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    companion object {
        const val MAX_RECOMMENDATIONS = 10
        const val ARG_MUSCLE = "muscle"

        /** Valori proposti nel foglio "Aggiungi alla scheda". */
        fun addToPlanDefaults(exercise: Exercise) = AddToPlanDefaults(
            sets = 3,
            repsMin = if (exercise.isCompound) 6 else 10,
            repsMax = if (exercise.isCompound) 10 else 15,
            restSec = RestDefaults.restSec(exercise.isCompound)
        )
    }
}
