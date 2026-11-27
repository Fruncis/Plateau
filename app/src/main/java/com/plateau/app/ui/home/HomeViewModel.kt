package com.plateau.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.ProgressRepository
import com.plateau.app.data.repository.SessionRepository
import com.plateau.app.domain.model.PR
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.domain.service.TodayResolver
import com.plateau.app.domain.service.TodayState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

data class WeekDayStatus(
    val weekday: Int,
    val label: String,
    val dayOfMonth: Int,
    val isToday: Boolean,
    val isScheduled: Boolean,
    val isTrained: Boolean
)

data class HomeUiState(
    val today: TodayState = TodayState.NoPlan,
    val weekStrip: List<WeekDayStatus> = emptyList(),
    val lastPr: PR? = null,
    val date: LocalDate? = null,
    val isLoading: Boolean = true
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    planRepository: PlanRepository,
    progressRepository: ProgressRepository,
    sessionRepository: SessionRepository,
    private val clock: Clock
) : ViewModel() {

    private val today: LocalDate = LocalDate.now(clock)
    private val monday: LocalDate = today.with(DayOfWeek.MONDAY)

    val uiState: StateFlow<HomeUiState> = combine(
        planRepository.getActivePlanDetail(),
        sessionRepository.observeSessionsBetween(
            monday.atStartOfDay(clock.zone).toInstant().toEpochMilli(),
            monday.plusDays(7).atStartOfDay(clock.zone).toInstant().toEpochMilli() - 1
        ).map { sessions ->
            sessions.map { Instant.ofEpochMilli(it.date).atZone(clock.zone).toLocalDate() }.toSet()
        },
        progressRepository.getRecentPRs(limit = 1, now = clock.millis())
    ) { plan, trainedDates, prs ->
        HomeUiState(
            today = TodayResolver.resolve(plan, today),
            weekStrip = weekStrip(plan, trainedDates),
            lastPr = prs.firstOrNull(),
            date = today,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    private fun weekStrip(plan: PlanDetail?, trained: Set<LocalDate>): List<WeekDayStatus> {
        val scheduled = plan?.days?.mapNotNull { it.day.weekday }?.toSet().orEmpty()
        return (0 until 7).map { offset ->
            val date = monday.plusDays(offset.toLong())
            WeekDayStatus(
                weekday = date.dayOfWeek.value,
                label = SHORT_DAYS[offset],
                dayOfMonth = date.dayOfMonth,
                isToday = date == today,
                isScheduled = date.dayOfWeek.value in scheduled,
                isTrained = date in trained
            )
        }
    }

    private companion object {
        val SHORT_DAYS = listOf("Lun", "Mar", "Mer", "Gio", "Ven", "Sab", "Dom")
    }
}
