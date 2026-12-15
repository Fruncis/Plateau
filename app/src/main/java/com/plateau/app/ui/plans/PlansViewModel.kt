package com.plateau.app.ui.plans

import com.plateau.app.domain.usecase.RecommendationsUseCase
import com.plateau.app.domain.usecase.DiscoverSummary
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.local.entity.Plan
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.domain.model.PlanDetail
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Bozza da rivedere: per una rotazione, le coppie "esercizio vecchio → nuovo". */
data class DraftReview(val plan: Plan, val changes: List<Pair<String, String>>)

data class PlansUiState(
    val active: PlanDetail? = null,
    val archived: List<Plan> = emptyList(),
    val drafts: List<Plan> = emptyList(),
    val draftReviews: List<DraftReview> = emptyList(),
    val isLoading: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlansViewModel @Inject constructor(
    private val planRepository: PlanRepository,
    recommendations: RecommendationsUseCase,
) : ViewModel() {

    /** Card "Scopri esercizi": quanti esercizi e quanti consigliati (gli stessi di Scopri). */
    val discoverSummary: StateFlow<DiscoverSummary?> = recommendations.summary()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val reviews = planRepository.observePlansByStatus(PlanRepository.STATUS_DRAFT).mapLatest { drafts ->
        drafts.map { draft -> DraftReview(draft, changesOf(draft)) }
    }

    val uiState: StateFlow<PlansUiState> = combine(
        planRepository.getActivePlanDetail(),
        planRepository.observePlansByStatus(PlanRepository.STATUS_ARCHIVED),
        reviews
    ) { active, archived, draftReviews ->
        PlansUiState(active, archived, draftReviews.map { it.plan }, draftReviews, isLoading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlansUiState())

    /** Schede archiviate con giorni ed esercizi, per le card dell'archivio (numero di giorni, periodo). */
    val archivedDetails: StateFlow<List<PlanDetail>> = planRepository.observeArchivedPlans()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private suspend fun changesOf(draft: Plan): List<Pair<String, String>> {
        val parentId = draft.parentPlanId ?: return emptyList()
        val parent = planRepository.getDetailOnce(parentId) ?: return emptyList()
        val child = planRepository.getDetailOnce(draft.id) ?: return emptyList()
        return parent.days.zip(child.days).flatMap { (old, new) ->
            old.exercises.zip(new.exercises).filter { (a, b) -> a.exercise.id != b.exercise.id }
                .map { (a, b) -> a.exercise.name to b.exercise.name }
        }
    }

    fun activate(planId: String) {
        viewModelScope.launch { planRepository.activate(planId) }
    }

    fun activateDraft(planId: String) {
        viewModelScope.launch { planRepository.activateDraft(planId) }
    }

    fun discardDraft(planId: String) {
        viewModelScope.launch { planRepository.discardDraft(planId) }
    }

    /** Salva serie, ripetizioni, recupero e carico di un esercizio della scheda; false se i valori non sono validi. */
    fun updateExercise(planExerciseId: String, sets: Int, repsMin: Int, repsMax: Int, restSec: Int, targetWeight: Double?): Boolean {
        val valid = sets in 1..20 && repsMin in 1..100 && repsMax in repsMin..100 && restSec in 0..900 &&
            (targetWeight == null || targetWeight in 0.0..1000.0)
        if (!valid) return false
        viewModelScope.launch { planRepository.updateExercise(planExerciseId, sets, repsMin, repsMax, restSec, targetWeight) }
        return true
    }

    fun delete(planId: String) {
        viewModelScope.launch { planRepository.deletePlan(planId) }
    }
}
