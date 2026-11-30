package com.plateau.app.domain.service

import com.plateau.app.domain.model.PlanDayWithExercises

data class ReminderText(val title: String, val body: String)

/** Testi dei promemoria: il nome del giorno nel titolo, perché il problema è dimenticare cosa tocca. */
object ReminderTexts {
    fun build(kind: ReminderKind, day: PlanDayWithExercises): ReminderText {
        val label = day.day.label
        val count = day.exercises.size
        val minutes = SessionTimeEstimator.minutes(day.exercises.map { PlannedItem(it.exercise, it.planExercise.sets, it.planExercise.restSec) })
        return when (kind) {
            ReminderKind.MORNING -> ReminderText(
                "Oggi tocca $label",
                if (count == 0) "Tocca per iniziare"
                else "$count ${if (count == 1) "esercizio" else "esercizi"} · ≈ $minutes min · tocca per iniziare",
            )
            ReminderKind.EVENING -> ReminderText(
                "Non hai ancora fatto $label",
                if (count == 0) "Hai ancora tempo" else "Hai ancora tempo: ≈ $minutes min",
            )
        }
    }
}
