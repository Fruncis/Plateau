package com.plateau.app.domain.model

import com.plateau.app.data.local.entity.Exercise

enum class MatchStatus { EXACT, FUZZY, AMBIGUOUS, UNRESOLVED }

data class ImportedItem(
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
    val usedDefaults: Boolean
)

data class ImportedDay(val label: String, val weekdays: List<Int>, val items: List<ImportedItem>)

sealed interface ImportWarning {
    data class DefaultsApplied(val rawName: String) : ImportWarning
    data class UnparsedLine(val number: Int, val text: String) : ImportWarning
}

data class ImportedPlanDraft(
    val suggestedName: String?,
    val days: List<ImportedDay>,
    val notes: List<String>,
    val warnings: List<ImportWarning>
)
