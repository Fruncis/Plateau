package com.plateau.app.domain.service

import com.plateau.app.Fx
import com.plateau.app.domain.model.ActiveSession
import com.plateau.app.domain.model.PlanExerciseWithDetails
import com.plateau.app.domain.model.SetRowSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutNotificationTextsTest {
    private val session = ActiveSession(
        planDayId = "d1",
        dayLabel = "Push A",
        items = (0 until 5).map { i ->
            PlanExerciseWithDetails(Fx.pe("x$i", "d1", "e$i", i, sets = 4), Fx.exercise("e$i", name = if (i == 1) "Panca piana" else "E$i"), emptyList())
        },
        exerciseIndex = 1,
        sets = listOf(SetRowSnapshot(0, 60.0, 8, true), SetRowSnapshot(1, 60.0, 8, true), SetRowSnapshot(2, null, null, false), SetRowSnapshot(3, null, null, false)),
        weightInput = "60", repsInput = "8", sessionId = "s", firstSetAtMs = 0, lastSetAtMs = 0, restEndsAtMs = null,
    )

    @Test fun ongoing_text() {
        val t = WorkoutNotificationTexts.ongoing(session)
        assertEquals("Push A · Esercizio 2 di 5", t.title)
        assertEquals("Panca piana · serie 3 di 4", t.body)
    }

    @Test fun restOver_text() {
        val t = WorkoutNotificationTexts.restOver(session)
        assertEquals("Recupero finito", t.title)
        assertEquals("Serie 3 di Panca piana", t.body)
    }

    @Test fun allSetsDone_showsLastSet() {
        val done = session.copy(sets = session.sets.map { it.copy(completed = true) })
        assertEquals("Panca piana · serie 4 di 4", WorkoutNotificationTexts.ongoing(done).body)
    }

    @Test fun mode_matrix() {
        assertEquals(WorkoutMode.SERVICE, workoutMode(33, false))
        assertEquals(WorkoutMode.FALLBACK, workoutMode(34, false))
        assertEquals(WorkoutMode.SERVICE, workoutMode(34, true))
    }
}
