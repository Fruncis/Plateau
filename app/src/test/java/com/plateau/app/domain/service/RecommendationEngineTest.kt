package com.plateau.app.domain.service

import com.plateau.app.Fx
import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.domain.model.PlanExerciseWithDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationEngineTest {
    private val benchPlan = Fx.exercise("bench", "chest", pattern = "push", compound = true)
    private val row = Fx.exercise("row", "back", pattern = "pull", compound = true)
    private val chestPress = Fx.exercise("dbpress", "chest", pattern = "push", compound = true, equipment = "dumbbell")
    private val chestCompoundSquatPattern = Fx.exercise("chest_x", "chest", pattern = "lunge", compound = true, equipment = "dumbbell")
    private val fly = Fx.exercise("fly", "chest", pattern = "push", compound = false, equipment = "cable")

    private fun plan(vararg items: Pair<com.plateau.app.data.local.entity.Exercise, Int>) = PlanDetail(
        Fx.plan(),
        listOf(
            PlanDayWithExercises(
                Fx.day("d"),
                items.mapIndexed { i, (ex, sets) -> PlanExerciseWithDetails(Fx.pe("pe$i", "d", ex.id, i, sets = sets), ex, emptyList()) }
            )
        )
    )

    private fun ctx(plan: PlanDetail?, level: Int = 2, equipment: Set<String> = setOf("barbell", "dumbbell", "cable", "machine")) =
        RecommendationEngine.context(plan, level, equipment)

    @Test fun weeklyPrescribedSets_sumsSetsByPrimaryMuscle() =
        assertEquals(mapOf("chest" to 7, "back" to 4), RecommendationEngine.weeklyPrescribedSets(plan(benchPlan to 4, row to 4, chestPress to 3)))

    @Test fun scoreFormula_isWeightedSum() {
        val c = ctx(plan(benchPlan to 4))
        val recs = RecommendationEngine.recommend(listOf(chestCompoundSquatPattern, fly), c).associateBy { it.exercise.id }
        assertEquals(0.6 * (8.0 / 12.0) + 0.25 + 0.15, recs.getValue("chest_x").score, 1e-9)
        assertEquals(0.4, recs.getValue("fly").score, 1e-9)
    }

    @Test fun muscleAtOrAboveTarget_hasZeroGap() {
        val r = RecommendationEngine.recommend(listOf(fly), ctx(plan(benchPlan to 12))).single()
        assertTrue(RecommendationReason.MUSCLE_BELOW_TARGET !in r.reasons)
        assertEquals(0.0, r.score, 1e-9)
    }

    @Test fun excludesExercisesAlreadyInPlan() =
        assertTrue(RecommendationEngine.recommend(listOf(benchPlan, fly), ctx(plan(benchPlan to 4))).none { it.exercise.id == "bench" })

    @Test fun respectsLevel() {
        val hard = Fx.exercise("hard", difficulty = 3)
        assertTrue(RecommendationEngine.recommend(listOf(hard), ctx(null, level = 2)).isEmpty())
    }

    @Test fun respectsEquipment() {
        val bw = Fx.exercise("bw", equipment = "bodyweight")
        val recs = RecommendationEngine.recommend(listOf(fly, bw), ctx(null, equipment = setOf("dumbbell")))
        assertEquals(listOf("bw"), recs.map { it.exercise.id })
    }

    @Test fun noActivePlan_ranksCompoundsFirst_thenById() {
        val a = Fx.exercise("b_comp", compound = true)
        val b = Fx.exercise("a_comp", compound = true)
        val iso = Fx.exercise("0_iso", compound = false)
        assertEquals(listOf("a_comp", "b_comp", "0_iso"), RecommendationEngine.recommend(listOf(iso, a, b), ctx(null)).map { it.exercise.id })
    }

    @Test fun limitIsApplied() =
        assertEquals(2, RecommendationEngine.recommend((1..10).map { Fx.exercise("e$it") }, ctx(null), limit = 2).size)

    @Test fun reasonsMatchScoreComponents() {
        val r = RecommendationEngine.recommend(listOf(chestCompoundSquatPattern), ctx(plan(benchPlan to 4))).single()
        assertEquals(
            listOf(RecommendationReason.MUSCLE_BELOW_TARGET, RecommendationReason.MISSING_MOVEMENT_PATTERN, RecommendationReason.COMPOUND),
            r.reasons
        )
    }
}

class VolumeTargetsTest {
    @Test fun levels() {
        assertEquals(8..10, VolumeTargets.weeklySets(1))
        assertEquals(12..16, VolumeTargets.weeklySets(2))
        assertEquals(16..20, VolumeTargets.weeklySets(3))
    }

    @Test(expected = IllegalArgumentException::class) fun level0_throws() { VolumeTargets.weeklySets(0) }

    @Test(expected = IllegalArgumentException::class) fun level4_throws() { VolumeTargets.weeklySets(4) }
}
