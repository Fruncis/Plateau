package com.plateau.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.domain.usecase.GetActivePlanUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.util.Calendar
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    getActivePlanUseCase: GetActivePlanUseCase
) : ViewModel() {

    val activePlan: StateFlow<PlanDetail?> = getActivePlanUseCase()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Giorno ISO come in PlanDay.weekday: 1 = lunedì … 7 = domenica. */
    val isoWeekday: Int = Calendar.getInstance().get(Calendar.DAY_OF_WEEK).let { (it + 5) % 7 + 1 }

    fun getTodaysWorkout(plan: PlanDetail?): PlanDayWithExercises? =
        plan?.days?.find { it.day.weekday == isoWeekday }
}
