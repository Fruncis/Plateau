package com.plateau.app.domain.service

import com.plateau.app.data.local.entity.UserProfile
import com.plateau.app.domain.model.GoalType
import com.plateau.app.domain.model.KcalTarget
import java.time.LocalDate
import com.plateau.app.domain.service.NutritionThresholds as T

enum class BlockReason { UNDER_18, LOW_BMI_FOR_CUT, MISSING_PROFILE }

sealed interface KcalAdvice {
    data class Allowed(val target: KcalTarget) : KcalAdvice
    data class Blocked(val reason: BlockReason) : KcalAdvice
    data object NeedsWeight : KcalAdvice
}

/** Protezioni sui consigli calorici: profilo → età → peso → BMI (solo Definizione) → calcolo → pavimento. */
object NutritionGuard {
    fun advise(
        profile: UserProfile?,
        weightKg: Double?,
        sessionsPerWeek: Double,
        goal: GoalType,
        adjustmentKcal: Int,
        today: LocalDate
    ): KcalAdvice {
        profile ?: return KcalAdvice.Blocked(BlockReason.MISSING_PROFILE)
        val age = today.year - profile.birthYear
        if (age < T.MIN_AGE) return KcalAdvice.Blocked(BlockReason.UNDER_18)
        weightKg ?: return KcalAdvice.NeedsWeight
        val meters = profile.heightCm / 100.0
        val bmi = weightKg / (meters * meters)
        if (goal == GoalType.CUT && bmi < T.MIN_BMI_FOR_CUT) return KcalAdvice.Blocked(BlockReason.LOW_BMI_FOR_CUT)
        val target = NutritionAdvisor.target(profile.sex, weightKg, profile.heightCm, age, sessionsPerWeek, goal, adjustmentKcal)
        val floor = floor(profile.sex)
        if (target.targetKcal >= floor) return KcalAdvice.Allowed(target)
        return KcalAdvice.Allowed(NutritionAdvisor.withMacros(target.bmr, target.tdee, floor, weightKg, goal))
    }

    fun floor(sex: String): Double = if (sex == "F") T.FLOOR_KCAL_FEMALE else T.FLOOR_KCAL_MALE
}
