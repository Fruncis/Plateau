package com.plateau.app.domain.service

import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.domain.model.PlanDetail

enum class RecommendationReason { MUSCLE_BELOW_TARGET, MISSING_MOVEMENT_PATTERN, COMPOUND }

data class Recommendation(val exercise: Exercise, val score: Double, val reasons: List<RecommendationReason>)

data class RecommendationContext(
    val planExerciseIds: Set<String>,
    val weeklyPrescribedSets: Map<String, Int>,
    val patternsInPlan: Set<String>,
    val level: Int,
    val equipment: Set<String>
)

/**
 * Consigli di Scopri sui "buchi" della scheda: il volume deriva dalle serie prescritte (non dai log),
 * così funziona dal primo giorno.
 */
object RecommendationEngine {
    const val WEIGHT_DEFICIT = 0.6
    const val WEIGHT_PATTERN = 0.25
    const val WEIGHT_COMPOUND = 0.15
    const val BODYWEIGHT = "bodyweight"

    /** Serie settimanali prescritte per gruppo primario. */
    fun weeklyPrescribedSets(plan: PlanDetail): Map<String, Int> =
        plan.days.flatMap { it.exercises }
            .groupBy { it.exercise.primaryMuscleId }
            .mapValues { (_, items) -> items.sumOf { it.planExercise.sets } }

    fun context(plan: PlanDetail?, level: Int, equipment: Set<String>): RecommendationContext {
        val items = plan?.days?.flatMap { it.exercises }.orEmpty()
        return RecommendationContext(
            planExerciseIds = items.map { it.exercise.id }.toSet(),
            weeklyPrescribedSets = plan?.let(::weeklyPrescribedSets).orEmpty(),
            patternsInPlan = items.map { it.exercise.movementPattern }.toSet(),
            level = level,
            equipment = equipment
        )
    }

    fun recommend(catalog: List<Exercise>, context: RecommendationContext, limit: Int = 20): List<Recommendation> {
        val target = VolumeTargets.weeklySets(context.level.coerceIn(1, 3)).first.toDouble()
        return catalog.asSequence()
            .filter { it.id !in context.planExerciseIds }
            .filter { it.difficulty <= context.level }
            .filter { it.equipment == BODYWEIGHT || it.equipment in context.equipment }
            .map { ex ->
                val prescribed = context.weeklyPrescribedSets[ex.primaryMuscleId] ?: 0
                val deficit = ((target - prescribed) / target).coerceIn(0.0, 1.0)
                val missingPattern = ex.movementPattern !in context.patternsInPlan
                val reasons = buildList {
                    if (deficit > 0.0) add(RecommendationReason.MUSCLE_BELOW_TARGET)
                    if (missingPattern) add(RecommendationReason.MISSING_MOVEMENT_PATTERN)
                    if (ex.isCompound) add(RecommendationReason.COMPOUND)
                }
                val score = WEIGHT_DEFICIT * deficit +
                    (if (missingPattern) WEIGHT_PATTERN else 0.0) +
                    (if (ex.isCompound) WEIGHT_COMPOUND else 0.0)
                Recommendation(ex, score, reasons)
            }
            .sortedWith(compareByDescending<Recommendation> { it.score }.thenBy { it.exercise.id })
            .take(limit)
            .toList()
    }
}
