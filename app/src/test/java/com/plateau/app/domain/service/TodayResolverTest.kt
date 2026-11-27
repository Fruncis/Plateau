package com.plateau.app.domain.service

import com.plateau.app.Fx
import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.domain.model.PlanDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TodayResolverTest {
    private fun plan(vararg weekdays: Int?) = PlanDetail(
        Fx.plan(),
        weekdays.mapIndexed { i, w -> PlanDayWithExercises(Fx.day("d$i", weekday = w, order = i), emptyList()) }
    )

    private val thursday = LocalDate.of(2026, 11, 26)
    private val sunday = LocalDate.of(2026, 11, 29)

    @Test fun resolve_noPlan() = assertEquals(TodayState.NoPlan, TodayResolver.resolve(null, thursday))

    @Test fun resolve_matchesWeekday() {
        val r = TodayResolver.resolve(plan(1, 4), thursday) as TodayState.Workout
        assertEquals("d1", r.day.day.id)
    }

    @Test fun resolve_restDay_returnsNextWorkoutAndDaysUntil() {
        val r = TodayResolver.resolve(plan(1, 3, 5), sunday) as TodayState.RestDay
        assertEquals("d0", r.next!!.day.id)
        assertEquals(1, r.daysUntilNext)
    }

    @Test fun resolve_dayWithoutWeekday_isNeverMatched() {
        val r = TodayResolver.resolve(plan(null, 1), thursday)
        assertTrue(r is TodayState.RestDay)
        assertEquals("d1", (r as TodayState.RestDay).next!!.day.id)
        assertEquals(4, r.daysUntilNext)
    }

    @Test fun resolve_planWithOnlyUnscheduledDays_isRestDayWithNoNext() {
        val r = TodayResolver.resolve(plan(null, null), thursday) as TodayState.RestDay
        assertNull(r.next)
        assertNull(r.daysUntilNext)
    }
}
