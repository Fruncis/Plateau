package com.plateau.app.domain.service

import com.plateau.app.Fx
import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.domain.model.PlanExerciseWithDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderTextsTest {
    private fun day(n: Int) = PlanDayWithExercises(
        Fx.day("d1", weekday = 1, label = "Petto e spalle"),
        (0 until n).map { i -> PlanExerciseWithDetails(Fx.pe("pe$i", "d1", "e$i", order = i, sets = 3, rest = 90), Fx.exercise("e$i"), emptyList()) },
    )

    @Test fun morning_twoExercises() {
        val t = ReminderTexts.build(ReminderKind.MORNING, day(2))
        assertEquals("Oggi tocca Petto e spalle", t.title)
        assertEquals("2 esercizi · ≈ 19 min · tocca per iniziare", t.body)
    }

    @Test fun morning_singleExercise() =
        assertTrue(ReminderTexts.build(ReminderKind.MORNING, day(1)).body.startsWith("1 esercizio · "))

    @Test fun morning_noExercises() =
        assertEquals("Tocca per iniziare", ReminderTexts.build(ReminderKind.MORNING, day(0)).body)

    @Test fun evening_text() {
        val t = ReminderTexts.build(ReminderKind.EVENING, day(2))
        assertEquals("Non hai ancora fatto Petto e spalle", t.title)
        assertEquals("Hai ancora tempo: ≈ 19 min", t.body)
        assertEquals("Hai ancora tempo", ReminderTexts.build(ReminderKind.EVENING, day(0)).body)
    }
}
