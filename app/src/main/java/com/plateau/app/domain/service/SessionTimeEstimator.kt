package com.plateau.app.domain.service

import com.plateau.app.data.local.entity.Exercise

data class PlannedItem(val exercise: Exercise, val sets: Int, val restSec: Int)

/** Durata stimata di una seduta (ADR-004): Σ serie × (45 s + recupero) + 5 min di riscaldamento, per eccesso. */
object SessionTimeEstimator {
    const val EXECUTION_SEC = 45
    const val WARMUP_SEC = 300

    fun seconds(items: List<PlannedItem>): Int =
        if (items.isEmpty()) 0 else items.sumOf { it.sets * (EXECUTION_SEC + it.restSec) } + WARMUP_SEC

    fun minutes(items: List<PlannedItem>): Int = (seconds(items) + 59) / 60

    fun defaultRestSec(isCompound: Boolean): Int = RestDefaults.restSec(isCompound)
}
