package com.plateau.app.domain.model

data class GeneratorRequest(
    val daysPerWeek: Int,
    val minutesPerSession: Int,
    val muscleIds: Set<String>,
    val level: Int,
    val goal: GoalType,
    val equipment: Set<String>
)

data class GeneratedPlan(val name: String, val level: Int, val goal: GoalType, val days: List<GeneratedDay>)

data class GeneratedDay(val weekday: Int, val label: String, val items: List<GeneratedItem>)

data class GeneratedItem(val exerciseId: String, val sets: Int, val repsMin: Int, val repsMax: Int, val restSec: Int)

sealed interface GeneratorResult {
    data class Success(val plan: GeneratedPlan, val warnings: List<GeneratorWarning>) : GeneratorResult
    data class Insufficient(val muscleIds: Set<String>) : GeneratorResult
}

sealed interface GeneratorWarning {
    data class TimeExceeded(val day: Int, val estimatedMinutes: Int) : GeneratorWarning
    data class BelowVolumeTarget(val muscleId: String, val sets: Int) : GeneratorWarning
}
