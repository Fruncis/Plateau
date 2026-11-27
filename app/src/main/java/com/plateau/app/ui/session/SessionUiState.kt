package com.plateau.app.ui.session

import com.plateau.app.domain.model.SetLogSummary
import java.time.Instant

data class SetRow(val index: Int, val weight: Double?, val reps: Int?, val completed: Boolean)

data class SessionUiState(
    val planDayLabel: String = "",
    val exerciseName: String = "",
    val muscleChips: List<String> = emptyList(),
    val lastTime: List<SetLogSummary> = emptyList(),
    val sets: List<SetRow> = emptyList(),
    val activeSetIndex: Int = 0,
    val weightInput: String = "",
    val repsInput: String = "",
    val restEndsAt: Instant? = null,
    val e1rm: Double? = null,
    val e1rmDelta: Double? = null,
    val exerciseIndex: Int = 0,
    val exerciseCount: Int = 0,
    val isFinished: Boolean = false,
    val isLoading: Boolean = true,
    /** Motivo per cui la serie non è stata salvata (input non valido); null se nessun errore. */
    val inputError: String? = null,
    /** Nessun giorno di scheda trovato per l'argomento di navigazione. */
    val notFound: Boolean = false
)

/** Accetta virgola o punto decimale ("62,5" e "62.5"); null se non è un numero. */
internal fun parseDecimal(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()

internal fun parseReps(text: String): Int? = text.trim().toIntOrNull()

/** "62,5" / "60": peso con virgola italiana, senza decimali inutili. */
internal fun formatWeight(weight: Double): String {
    val rounded = Math.round(weight * 100) / 100.0
    return if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString().replace('.', ',')
}
