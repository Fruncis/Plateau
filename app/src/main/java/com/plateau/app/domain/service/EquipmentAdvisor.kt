package com.plateau.app.domain.service

import com.plateau.app.data.local.entity.Exercise

/** Quale attrezzo aggiungere perché un muscolo abbia esercizi nel generatore. */
object EquipmentAdvisor {
    /** Ordine di preferenza a parità di esercizi: lo stesso delle scelte del profilo. */
    private val Order = listOf("bodyweight", "dumbbell", "barbell", "machine", "cable", "band")

    /** L'attrezzo non scelto con più esercizi per [muscleId] in [catalog]; null se nessun attrezzo aiuta. */
    fun suggest(muscleId: String, chosen: Set<String>, catalog: List<Exercise>): String? =
        catalog.asSequence()
            .filter { it.primaryMuscleId == muscleId && it.equipment !in chosen && it.equipment != RecommendationEngine.BODYWEIGHT }
            .groupingBy { it.equipment }.eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { Order.indexOf(it.key).let { i -> if (i < 0) Order.size else i } })
            .firstOrNull()?.key
}
