package com.plateau.app.domain.model

import kotlinx.serialization.Serializable

/**
 * Seduta in corso, salvata a ogni modifica: sopravvive all'uscita dalla Sessione e alla chiusura del processo.
 * [items] è la lista degli esercizi congelata all'apertura (le modifiche alla scheda valgono dalla seduta dopo).
 */
@Serializable
data class ActiveSession(
    val planDayId: String,
    val dayLabel: String,
    val items: List<PlanExerciseWithDetails>,
    val exerciseIndex: Int,
    val sets: List<SetRowSnapshot>,
    val weightInput: String,
    val repsInput: String,
    val sessionId: String?,
    val firstSetAtMs: Long?,
    val lastSetAtMs: Long?,
    val restEndsAtMs: Long?,
)

@Serializable
data class SetRowSnapshot(val index: Int, val weight: Double?, val reps: Int?, val completed: Boolean)
