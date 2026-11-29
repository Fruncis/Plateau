package com.plateau.app.domain.service

import com.plateau.app.data.local.entity.UserProfile
import com.plateau.app.domain.model.GoalType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class NutritionGuardTest {
    private val today = LocalDate.of(2026, 11, 26)
    private fun profile(sex: String = "M", year: Int = 1996, height: Double = 180.0) = UserProfile(sex = sex, birthYear = year, heightCm = height, level = 2, equipment = "[]")
    private fun advise(p: UserProfile?, w: Double? = 80.0, goal: GoalType = GoalType.MAINTENANCE, sessions: Double = 3.0) =
        NutritionGuard.advise(p, w, sessions, goal, 0, today)

    @Test fun missingProfile_isBlocked() = assertEquals(KcalAdvice.Blocked(BlockReason.MISSING_PROFILE), advise(null))

    @Test fun age17_isBlocked_forEveryGoal() = GoalType.entries.forEach {
        assertEquals(KcalAdvice.Blocked(BlockReason.UNDER_18), advise(profile(year = 2009), goal = it))
    }

    @Test fun missingWeight_needsWeight() = assertEquals(KcalAdvice.NeedsWeight, advise(profile(), w = null))

    @Test fun lowBmiCut_isBlocked() {
        val thin = profile(height = 185.0) // 60 kg → BMI 17,5
        assertEquals(KcalAdvice.Blocked(BlockReason.LOW_BMI_FOR_CUT), advise(thin, 60.0, GoalType.CUT))
        assertTrue(advise(thin, 60.0, GoalType.BULK) is KcalAdvice.Allowed)
    }

    @Test fun floorApplies() {
        val p = profile(sex = "F", year = 2001, height = 155.0)
        val t = (advise(p, 50.0, GoalType.CUT, sessions = 0.0) as KcalAdvice.Allowed).target
        assertEquals(1419.3, t.tdee, 1e-6)
        assertEquals(1200.0, t.targetKcal, 1e-9)
    }

    @Test fun floors_are1500Male_1200Female() {
        assertEquals(1500.0, NutritionGuard.floor("M"), 0.0)
        assertEquals(1200.0, NutritionGuard.floor("F"), 0.0)
    }
}
