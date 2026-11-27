package com.plateau.app.ui.importreview

import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.domain.model.ImportWarning
import com.plateau.app.domain.model.ImportedItem
import com.plateau.app.domain.model.MatchStatus

data class ReviewItem(
    val rawName: String,
    val exercise: Exercise?,
    val match: MatchStatus,
    val candidates: List<Exercise>,
    val sets: Int,
    val repsMin: Int,
    val repsMax: Int,
    val weightKg: Double?,
    val restSec: Int,
    val notes: String?,
    val usedDefaults: Boolean,
    val ignored: Boolean = false
) {
    val isResolved: Boolean get() = exercise != null && !ignored

    companion object {
        fun from(item: ImportedItem) = ReviewItem(
            item.rawName, item.exercise, item.match, item.candidates, item.sets, item.repsMin, item.repsMax,
            item.weightKg, item.restSec, item.notes, item.usedDefaults
        )
    }
}

/** [sourceIndex]: giorno del testo da cui deriva ("Lun/Gio" → due giorni con lo stesso indice e gli stessi esercizi). */
data class ReviewDay(val label: String, val weekday: Int?, val items: List<ReviewItem>, val sourceIndex: Int = -1)

sealed interface ReviewError {
    data object UnknownImport : ReviewError
    data class DuplicateWeekday(val dayIndex: Int, val weekday: Int) : ReviewError
    data class InvalidPrescription(val dayIndex: Int, val itemIndex: Int) : ReviewError
    data object SaveFailed : ReviewError
}

data class ImportReviewUiState(
    val isLoading: Boolean = true,
    val name: String = "",
    val days: List<ReviewDay> = emptyList(),
    val notes: List<String> = emptyList(),
    val warnings: List<ImportWarning> = emptyList(),
    val errors: List<ReviewError> = emptyList(),
    val canImport: Boolean = false,
    val importedPlanId: String? = null,
    /** Proposta per "attiva subito": vera se non c'è già una scheda attiva. */
    val activateByDefault: Boolean = true,
    val isSaving: Boolean = false,
    val catalog: List<Exercise> = emptyList()
) {
    val resolvedCount: Int get() = days.sumOf { d -> d.items.count { it.isResolved } }
    val toReviewCount: Int get() = days.sumOf { d -> d.items.count { !it.ignored && (it.exercise == null || it.match == MatchStatus.FUZZY) } }
}

internal fun reviewErrorMessage(error: ReviewError): String = when (error) {
    ReviewError.UnknownImport -> "Il testo da importare non è più disponibile. Riprova l'import."
    is ReviewError.DuplicateWeekday -> "Un altro giorno è già assegnato a questo giorno della settimana"
    is ReviewError.InvalidPrescription -> "Serie e ripetizioni non valide"
    ReviewError.SaveFailed -> "Salvataggio non riuscito. Riprova."
}
