package com.plateau.app.domain.service

import com.plateau.app.data.local.entity.SetLog
import com.plateau.app.domain.model.DoubleProgressionSuggestion

/** Calcoli di progressione puri (nessun accesso a database o orologio). */
object ProgressionEngine {
    const val DEFAULT_INCREMENT_KG = 2.5

    /**
     * e1RM con la formula di Epley: peso × (1 + ripetizioni / 30). Con una ripetizione l'e1RM è il carico;
     * input non positivi danno 0.
     */
    fun e1rm(weight: Double, reps: Int): Double {
        if (weight <= 0.0 || reps <= 0) return 0.0
        if (reps == 1) return weight
        return weight * (1 + reps / 30.0)
    }

    /** Somma di peso × ripetizioni. */
    fun volumeLoad(sets: List<SetLog>): Double = sets.sumOf { it.weight * it.reps }

    /**
     * Serie che migliorano strettamente il miglior e1RM precedente dello stesso esercizio, in ordine di data.
     * La prima serie in assoluto di un esercizio non è un record.
     */
    fun prEvents(sets: List<SetLog>): List<SetLog> {
        val best = mutableMapOf<String, Double>()
        val events = mutableListOf<SetLog>()
        for (set in sets.sortedWith(compareBy({ it.completedAt }, { it.setIndex }))) {
            val value = e1rm(set.weight, set.reps)
            val previous = best[set.exerciseId]
            if (previous != null && value > previous + EPS) events += set
            if (previous == null || value > previous) best[set.exerciseId] = value
        }
        return events
    }

    /**
     * Doppia progressione. "In cima" = tutte le serie di lavoro della sessione con reps >= [repsMax]:
     * peso + [increment] e obiettivo [repsMin]; altrimenti stesso peso (il massimo della sessione) e
     * obiettivo min(ripetizioni minime a quel peso + 1, [repsMax]).
     * [previousSessions] sono le sessioni precedenti, dalla più recente; weeksAtTop conta le sessioni
     * consecutive in cima a partire dall'ultima.
     */
    fun doubleProgression(
        exerciseId: String,
        exerciseName: String,
        repsMin: Int,
        repsMax: Int,
        lastSessionSets: List<SetLog>,
        previousSessions: List<List<SetLog>>,
        increment: Double = DEFAULT_INCREMENT_KG
    ): DoubleProgressionSuggestion? {
        if (lastSessionSets.isEmpty()) return null
        val atTop = isAtTop(lastSessionSets, repsMax)
        val workingWeight = lastSessionSets.maxOf { it.weight }
        val lastReps = lastSessionSets.filter { it.weight == workingWeight }.minOf { it.reps }
        val weeksAtTop = if (!atTop) 0 else 1 + previousSessions.takeWhile { isAtTop(it, repsMax) }.size
        return DoubleProgressionSuggestion(
            exerciseId = exerciseId,
            exerciseName = exerciseName,
            currentWeight = workingWeight,
            currentReps = lastReps,
            targetReps = if (atTop) repsMin else minOf(lastReps + 1, repsMax),
            suggestedWeight = if (atTop) workingWeight + increment else workingWeight,
            weeksAtTop = weeksAtTop
        )
    }

    private fun isAtTop(sets: List<SetLog>, repsMax: Int): Boolean =
        sets.isNotEmpty() && sets.all { it.reps >= repsMax }

    private const val EPS = 1e-9
}
