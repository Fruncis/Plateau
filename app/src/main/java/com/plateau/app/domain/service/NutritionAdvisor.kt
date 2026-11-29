package com.plateau.app.domain.service

import com.plateau.app.domain.model.GoalType
import com.plateau.app.domain.model.KcalTarget
import com.plateau.app.domain.service.NutritionThresholds as T

/** Obiettivo calorico globale (mai per singola parte del corpo). Stima indicativa, non è un consiglio medico. */
object NutritionAdvisor {
    /** Mifflin-St Jeor: 10·kg + 6,25·cm − 5·anni + 5 (M) / −161 (F). */
    fun bmr(sex: String, weightKg: Double, heightCm: Double, age: Int): Double =
        10 * weightKg + 6.25 * heightCm - 5 * age + if (sex == "F") -161.0 else 5.0

    /** Fattori di attività tipo Harris-Benedict, dalle sedute settimanali. */
    fun activityFactor(sessionsPerWeek: Double): Double = when {
        sessionsPerWeek < 1 -> 1.2
        sessionsPerWeek < 3 -> 1.375
        sessionsPerWeek < 5 -> 1.55
        sessionsPerWeek < 7 -> 1.725
        else -> 1.9
    }

    fun proteinPerKg(goal: GoalType): Double = when (goal) {
        GoalType.BULK -> T.PROTEIN_PER_KG_BULK
        GoalType.CUT -> T.PROTEIN_PER_KG_CUT
        GoalType.MAINTENANCE -> T.PROTEIN_PER_KG_MAINTENANCE
    }

    fun target(
        sex: String,
        weightKg: Double,
        heightCm: Double,
        age: Int,
        sessionsPerWeek: Double,
        goal: GoalType,
        adjustmentKcal: Int = 0
    ): KcalTarget {
        val bmr = bmr(sex, weightKg, heightCm, age)
        val tdee = bmr * activityFactor(sessionsPerWeek)
        val base = when (goal) {
            GoalType.CUT -> tdee - (tdee * T.CUT_DEFICIT_FRACTION).coerceIn(T.CUT_DEFICIT_MIN, T.CUT_DEFICIT_MAX)
            GoalType.BULK -> tdee + (tdee * T.BULK_SURPLUS_FRACTION).coerceIn(T.BULK_SURPLUS_MIN, T.BULK_SURPLUS_MAX)
            GoalType.MAINTENANCE -> tdee
        }
        return withMacros(bmr, tdee, base + adjustmentKcal, weightKg, goal)
    }

    /** Proteine per kg secondo l'obiettivo, grassi al 25% delle kcal, carboidrati il resto. */
    fun withMacros(bmr: Double, tdee: Double, targetKcal: Double, weightKg: Double, goal: GoalType): KcalTarget {
        val protein = proteinPerKg(goal) * weightKg
        val fat = targetKcal * T.FAT_FRACTION / 9.0
        val carbs = ((targetKcal - protein * 4 - fat * 9) / 4.0).coerceAtLeast(0.0)
        return KcalTarget(bmr, tdee, targetKcal, protein, carbs, fat, goal.name)
    }
}
