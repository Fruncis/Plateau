package com.plateau.app.domain.model

data class ManualPlanDraft(val name: String, val level: Int, val days: List<ManualDayDraft>, val goal: String = "MAINTENANCE")

data class ManualDayDraft(val weekday: Int?, val label: String, val items: List<ManualItemDraft>)

data class ManualItemDraft(
    val exerciseId: String,
    val sets: Int,
    val repsMin: Int,
    val repsMax: Int,
    val restSec: Int,
    val targetWeight: Double? = null,
    val notes: String? = null
)
