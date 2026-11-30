package com.plateau.app.domain.service

import com.plateau.app.Fx
import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.domain.model.ReminderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class ReminderPlannerTest {
    private fun plan(vararg weekdays: Int?) = PlanDetail(
        Fx.plan(),
        weekdays.mapIndexed { i, w -> PlanDayWithExercises(Fx.day("d$i", weekday = w, order = i), emptyList()) }
    )

    private val s = ReminderSettings()
    private fun mon(h: Int, m: Int = 0) = LocalDateTime.of(2026, 11, 30, h, m) // lunedì
    private fun wed(h: Int) = LocalDateTime.of(2026, 12, 2, h, 0)
    private fun morning(at: LocalDateTime) = ScheduledReminder(ReminderKind.MORNING, at)
    private fun evening(at: LocalDateTime) = ScheduledReminder(ReminderKind.EVENING, at)

    @Test fun nextAfter_disabled_isNull() =
        assertNull(ReminderPlanner.nextAfter(mon(7), s.copy(enabled = false), plan(1), false))

    @Test fun nextAfter_restDay_jumpsToNextWorkoutMorning() =
        assertEquals(morning(wed(8)), ReminderPlanner.nextAfter(mon(7), s, plan(3), false))

    @Test fun nextAfter_afterMorning_isEveningSameDay() =
        assertEquals(evening(mon(18)), ReminderPlanner.nextAfter(mon(8, 30), s, plan(1), false))

    @Test fun nextAfter_sessionToday_skipsToNextWorkoutDay() =
        assertEquals(morning(wed(8)), ReminderPlanner.nextAfter(mon(8, 30), s, plan(1, 3), true))

    @Test fun nextAfter_eveningDisabled_orNotAfterMorning_onlyMornings() {
        val nextMonday = morning(LocalDateTime.of(2026, 12, 7, 8, 0))
        assertEquals(nextMonday, ReminderPlanner.nextAfter(mon(8, 30), s.copy(eveningEnabled = false), plan(1), false))
        assertEquals(nextMonday, ReminderPlanner.nextAfter(mon(8, 30), s.copy(eveningMinute = 480), plan(1), false))
    }

    @Test fun nextAfter_noWeekdays_isNull() =
        assertNull(ReminderPlanner.nextAfter(mon(7), s, plan(null), false))

    @Test fun decide_onTime_notifies() {
        val due = morning(mon(8))
        val d = ReminderPlanner.decide(mon(8, 5), due, s, plan(1), false, null)
        assertEquals(due, d.notify)
        assertEquals(evening(mon(18)), d.next)
    }

    @Test fun decide_sessionToday_doesNotNotify() =
        assertNull(ReminderPlanner.decide(mon(8, 5), morning(mon(8)), s, plan(1), true, null).notify)

    @Test fun decide_lateMoreThan2h_skipsAndSchedulesNext() {
        val d = ReminderPlanner.decide(mon(10, 1), morning(mon(8)), s, plan(1), false, null)
        assertNull(d.notify)
        assertEquals(evening(mon(18)), d.next)
    }

    @Test fun decide_dueDayNoLongerWorkout_doesNotNotify() =
        assertNull(ReminderPlanner.decide(mon(8, 5), morning(mon(8)), s, plan(3), false, null).notify)

    @Test fun decide_alreadySent_doesNotNotify() =
        assertNull(ReminderPlanner.decide(mon(8, 5), morning(mon(8)), s, plan(1), false, "2026-11-30:MORNING").notify)

    @Test fun decide_eveningTurnedOff_doesNotNotifyEvening() =
        assertNull(ReminderPlanner.decide(mon(18, 5), evening(mon(18)), s.copy(eveningEnabled = false), plan(1), false, null).notify)

    @Test fun pending_justAfterDue_keepsUnsentMorning() =
        assertEquals(morning(mon(8)), ReminderPlanner.pending(mon(8, 1), s, plan(1), false, null))

    @Test fun pending_morningAlreadySent_isEvening() =
        assertEquals(evening(mon(18)), ReminderPlanner.pending(mon(8, 1), s, plan(1), false, "2026-11-30:MORNING"))

    @Test fun pending_tooLate_isEvening() =
        assertEquals(evening(mon(18)), ReminderPlanner.pending(mon(10, 5), s, plan(1), false, null))
}
