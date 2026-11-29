package com.plateau.app.domain.service

import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.seed.CatalogSeed
import com.plateau.app.domain.model.PhotoComparison
import com.plateau.app.domain.model.WeakArea

/**
 * Zone carenti: una regione cresce meno delle altre (oltre 1 punto sotto la mediana) E almeno un suo gruppo
 * ha poche serie settimanali. Il consiglio è sempre di allenamento (serie ed esercizi), mai di kcal.
 */
object WeakAreaDetector {
    const val LAG_POINTS = 1.0
    const val MAX_EXERCISES = 3

    /** Vita, glutei e dorso non sono misurabili dalla posa frontale. */
    val REGION_TO_MUSCLES: Map<Region, List<String>> = mapOf(
        Region.SHOULDERS to listOf("shoulders", "rear_delts"),
        Region.CHEST to listOf("chest"),
        Region.ARMS to listOf("biceps", "triceps"),
        Region.THIGHS to listOf("quads", "hamstrings"),
        Region.CALVES to listOf("calves")
    )

    fun detect(
        comparison: PhotoComparison,
        weeklySetsByMuscle: Map<String, Int>,
        level: Int,
        planExerciseIds: Set<String>,
        catalog: List<Exercise>
    ): List<WeakArea> {
        val changes = REGION_TO_MUSCLES.keys.mapNotNull { r -> comparison.regionMetrics[r.name]?.let { r to it.changePercent } }.toMap()
        if (changes.size < 2) return emptyList()
        val median = median(changes.values.toList())
        val target = VolumeTargets.weeklySets(level.coerceIn(1, 3)).first
        return changes.filter { (_, change) -> change < median - LAG_POINTS }.mapNotNull { (region, change) ->
            val lowMuscle = REGION_TO_MUSCLES.getValue(region)
                .map { it to (weeklySetsByMuscle[it] ?: 0) }
                .filter { it.second < target }
                .minByOrNull { it.second } ?: return@mapNotNull null
            val (muscle, sets) = lowMuscle
            val missing = target - sets
            val exercises = catalog.filter { it.primaryMuscleId == muscle && it.id !in planExerciseIds }
                .sortedWith(compareByDescending<Exercise> { it.isCompound }.thenBy { it.difficulty }.thenBy { it.id })
                .take(MAX_EXERCISES)
            WeakArea(
                regionName = region.name,
                growthPercent = change,
                targetGrowthPercent = median,
                weeklyVolume = sets,
                targetWeeklyVolume = target,
                suggestion = "Aggiungi $missing serie settimanali per ${muscleName(muscle).lowercase()}",
                recommendedExercises = exercises.map { it.id }
            )
        }
    }

    fun muscleOf(weakArea: WeakArea): String? =
        Region.entries.firstOrNull { it.name == weakArea.regionName }?.let { REGION_TO_MUSCLES[it]?.firstOrNull() }

    private fun muscleName(id: String) = CatalogSeed.muscleGroups.firstOrNull { it.id == id }?.name ?: id

    private fun median(values: List<Double>): Double {
        val s = values.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }
}
