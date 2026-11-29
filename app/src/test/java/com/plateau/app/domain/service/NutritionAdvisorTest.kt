package com.plateau.app.domain.service

import com.plateau.app.domain.model.GoalType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NutritionAdvisorTest {
    private fun male(goal: GoalType, adj: Int = 0) = NutritionAdvisor.target("M", 80.0, 180.0, 30, 3.0, goal, adj)

    @Test fun bmr_male30_80kg_180cm_is1780() = assertEquals(1780.0, NutritionAdvisor.bmr("M", 80.0, 180.0, 30), 1e-9)

    @Test fun bmr_female25_60kg_165cm_is1345_25() = assertEquals(1345.25, NutritionAdvisor.bmr("F", 60.0, 165.0, 25), 1e-9)

    @Test fun activityFactor_table() {
        assertEquals(1.2, NutritionAdvisor.activityFactor(0.5), 0.0)
        assertEquals(1.375, NutritionAdvisor.activityFactor(1.0), 0.0)
        assertEquals(1.375, NutritionAdvisor.activityFactor(2.9), 0.0)
        assertEquals(1.55, NutritionAdvisor.activityFactor(3.0), 0.0)
        assertEquals(1.725, NutritionAdvisor.activityFactor(5.0), 0.0)
        assertEquals(1.9, NutritionAdvisor.activityFactor(7.0), 0.0)
    }

    @Test fun tdee_male_3sessions_is2759() = assertEquals(2759.0, male(GoalType.MAINTENANCE).tdee, 1e-9)

    @Test fun cut_target_is2345_15() = assertEquals(2345.15, male(GoalType.CUT).targetKcal, 1e-9)

    @Test fun bulk_target_is2965_925() = assertEquals(2965.925, male(GoalType.BULK).targetKcal, 1e-9)

    @Test fun maintenance_target_equalsTdee() = assertEquals(male(GoalType.MAINTENANCE).tdee, male(GoalType.MAINTENANCE).targetKcal, 0.0)

    @Test fun adjustmentKcal_isAddedToTarget() =
        assertEquals(male(GoalType.CUT).targetKcal + 100, male(GoalType.CUT, 100).targetKcal, 1e-9)

    @Test fun proteinPerKg() {
        assertEquals(1.8, NutritionAdvisor.proteinPerKg(GoalType.BULK), 0.0)
        assertEquals(2.2, NutritionAdvisor.proteinPerKg(GoalType.CUT), 0.0)
        assertEquals(1.8, NutritionAdvisor.proteinPerKg(GoalType.MAINTENANCE), 0.0)
        assertEquals(176.0, male(GoalType.CUT).proteinGrams, 1e-9)
        assertTrue(listOf(1.8, 2.2).all { it in 1.6..2.2 })
    }

    @Test fun macros_sumToTarget() {
        GoalType.entries.forEach { g ->
            val t = male(g)
            assertTrue(kotlin.math.abs(t.proteinGrams * 4 + t.carbGrams * 4 + t.fatGrams * 9 - t.targetKcal) < 1)
            assertEquals(t.targetKcal * 0.25, t.fatGrams * 9, 1e-6)
            assertEquals(g.name, t.goalType)
        }
    }
}
