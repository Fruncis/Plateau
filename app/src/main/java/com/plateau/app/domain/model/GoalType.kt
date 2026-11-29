package com.plateau.app.domain.model

/** Obiettivo: Volume (BULK), Definizione (CUT) o mantenimento. */
enum class GoalType {
    BULK, CUT, MAINTENANCE;

    companion object {
        /** Valori sconosciuti o null danno [MAINTENANCE]. */
        fun from(value: String?): GoalType = entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: MAINTENANCE
    }
}
