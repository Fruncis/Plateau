package com.plateau.app.domain.service

/** Serie settimanali per gruppo muscolare in base al livello (ADR-004). */
object VolumeTargets {
    fun weeklySets(level: Int): IntRange = when (level) {
        1 -> 8..10
        2 -> 12..16
        3 -> 16..20
        else -> throw IllegalArgumentException("Livello non valido: $level")
    }
}
