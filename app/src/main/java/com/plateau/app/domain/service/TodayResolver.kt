package com.plateau.app.domain.service

import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.domain.model.PlanDetail
import java.time.LocalDate

sealed interface TodayState {
    data class Workout(val day: PlanDayWithExercises) : TodayState
    data class RestDay(val next: PlanDayWithExercises?, val daysUntilNext: Int?) : TodayState
    data object NoPlan : TodayState
}

/** Quale allenamento tocca oggi: PlanDay.weekday 1 = lunedì ... 7 = domenica (= DayOfWeek.value). */
object TodayResolver {
    fun resolve(plan: PlanDetail?, today: LocalDate): TodayState {
        plan ?: return TodayState.NoPlan
        val scheduled = plan.days.filter { it.day.weekday != null }.sortedBy { it.day.order }
        val todayValue = today.dayOfWeek.value
        scheduled.firstOrNull { it.day.weekday == todayValue }?.let { return TodayState.Workout(it) }
        for (offset in 1..7) {
            val weekday = today.plusDays(offset.toLong()).dayOfWeek.value
            scheduled.firstOrNull { it.day.weekday == weekday }?.let { return TodayState.RestDay(it, offset) }
        }
        return TodayState.RestDay(null, null)
    }
}
