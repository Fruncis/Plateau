package com.plateau.app.ui.plans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.local.entity.Plan
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.domain.model.PlanDetail
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PlansUiState(
    val active: PlanDetail? = null,
    val archived: List<Plan> = emptyList(),
    val drafts: List<Plan> = emptyList(),
    val isLoading: Boolean = true
)

@HiltViewModel
class PlansViewModel @Inject constructor(
    private val planRepository: PlanRepository
) : ViewModel() {

    val uiState: StateFlow<PlansUiState> = combine(
        planRepository.getActivePlanDetail(),
        planRepository.observePlansByStatus(PlanRepository.STATUS_ARCHIVED),
        planRepository.observePlansByStatus(PlanRepository.STATUS_DRAFT)
    ) { active, archived, drafts ->
        PlansUiState(active, archived, drafts, isLoading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlansUiState())

    fun activate(planId: String) {
        viewModelScope.launch { planRepository.activate(planId) }
    }

    fun delete(planId: String) {
        viewModelScope.launch { planRepository.deletePlan(planId) }
    }
}
