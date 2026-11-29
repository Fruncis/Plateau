package com.plateau.app.domain.service

import com.plateau.app.data.local.entity.SetLog
import com.plateau.app.data.local.entity.WorkoutSession
import com.plateau.app.domain.model.SetLogSummary

/** Esercizio svolto in una sessione, con le serie in ordine. */
data class ExerciseDone(val exerciseId: String, val name: String, val sets: List<SetLogSummary>)

/** Allenamento svolto: per lo storico dei giorni passati in Home. */
data class SessionSummary(
    val sessionId: String,
    val date: Long,
    val label: String,
    val durationSec: Int,
    val exercises: List<ExerciseDone>
) {
    val totalSets: Int get() = exercises.sumOf { it.sets.size }
}

object WorkoutHistory {
    /**
     * Riassume le sessioni con le loro serie (esercizi nell'ordine della prima serie, serie per setIndex).
     * Le sessioni senza serie vengono scartate; l'etichetta è quella del giorno della scheda o "Allenamento".
     */
    fun summarize(
        sessions: List<WorkoutSession>,
        logs: List<SetLog>,
        exerciseNames: Map<String, String>,
        dayLabels: Map<String, String>
    ): List<SessionSummary> {
        val bySession = logs.groupBy { it.sessionId }
        return sessions.sortedBy { it.date }.mapNotNull { session ->
            val sessionLogs = bySession[session.id].orEmpty()
            if (sessionLogs.isEmpty()) return@mapNotNull null
            val exercises = sessionLogs.groupBy { it.exerciseId }
                .entries.sortedBy { (_, sets) -> sets.minOf { it.completedAt } }
                .map { (exerciseId, sets) ->
                    ExerciseDone(
                        exerciseId,
                        exerciseNames[exerciseId] ?: exerciseId,
                        sets.sortedBy { it.setIndex }.map { SetLogSummary(it.weight, it.reps, it.completedAt) }
                    )
                }
            SessionSummary(
                sessionId = session.id,
                date = session.date,
                label = session.planDayId?.let { dayLabels[it] } ?: "Allenamento",
                durationSec = session.durationSec,
                exercises = exercises
            )
        }
    }
}
