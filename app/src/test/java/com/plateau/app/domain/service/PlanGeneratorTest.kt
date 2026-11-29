package com.plateau.app.domain.service

import com.plateau.app.Fx
import com.plateau.app.data.local.seed.CatalogSeed
import com.plateau.app.domain.model.GeneratorRequest
import com.plateau.app.domain.model.GeneratorResult
import com.plateau.app.domain.model.GeneratorWarning
import com.plateau.app.domain.model.GoalType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanGeneratorTest {
    private val catalog = CatalogSeed.exercises
    private val byId = catalog.associateBy { it.id }
    private val allEquipment = setOf("barbell", "dumbbell", "machine", "cable", "bodyweight", "band")
    private fun req(days: Int = 3, minutes: Int = 60, muscles: Set<String> = setOf("chest", "back", "quads"), level: Int = 1, goal: GoalType = GoalType.MAINTENANCE, equipment: Set<String> = allEquipment) =
        GeneratorRequest(days, minutes, muscles, level, goal, equipment)

    private fun success(r: GeneratorRequest, c: List<com.plateau.app.data.local.entity.Exercise> = catalog) = PlanGenerator.generate(r, c) as GeneratorResult.Success

    private fun minutes(day: com.plateau.app.domain.model.GeneratedDay) =
        SessionTimeEstimator.minutes(day.items.map { PlannedItem(byId.getValue(it.exerciseId), it.sets, it.restSec) })

    @Test fun beginner3Days_fullBody_coversRequestedMuscles() {
        val r = req(minutes = 60)
        val s = success(r)
        assertEquals(3, s.plan.days.size)
        val muscles = s.plan.days.flatMap { d -> d.items.map { byId.getValue(it.exerciseId).primaryMuscleId } }.toSet()
        assertEquals(r.muscleIds, muscles)
        assertTrue(s.plan.days.all { minutes(it) <= 60 })
        assertEquals(listOf(1, 3, 5), s.plan.days.map { it.weekday })
    }

    @Test fun equipmentFilter_excludesBarbellWhenOnlyDumbbells() {
        val s = success(req(equipment = setOf("dumbbell")))
        val eq = s.plan.days.flatMap { d -> d.items.map { byId.getValue(it.exerciseId).equipment } }.toSet()
        assertTrue(eq.all { it == "dumbbell" || it == "bodyweight" })
    }

    @Test fun difficultyFilter_neverExceedsLevel() {
        val s = success(req(level = 1, muscles = setOf("quads", "hamstrings", "chest")))
        assertTrue(s.plan.days.flatMap { it.items }.all { byId.getValue(it.exerciseId).difficulty <= 1 })
    }

    @Test fun noExercisesForMuscle_returnsInsufficient() {
        val noCalves = catalog.filter { it.primaryMuscleId != "calves" }
        assertEquals(GeneratorResult.Insufficient(setOf("calves")), PlanGenerator.generate(req(muscles = setOf("chest", "calves")), noCalves))
    }

    @Test fun tightTime15min_trimsButKeepsEveryDayNonEmpty() {
        val s = success(req(days = 3, minutes = 15, muscles = setOf("chest", "back", "quads", "biceps", "triceps", "shoulders", "calves", "abs")))
        assertTrue(s.plan.days.all { it.items.isNotEmpty() })
        assertTrue(s.warnings.any { it is GeneratorWarning.BelowVolumeTarget || it is GeneratorWarning.TimeExceeded })
    }

    @Test fun sameRequest_sameOutput() = assertEquals(success(req(days = 5, level = 2)), success(req(days = 5, level = 2)))

    @Test fun repRangesByGoal() {
        assertEquals(6..10, PlanGenerator.repRange(GoalType.BULK, true)); assertEquals(10..15, PlanGenerator.repRange(GoalType.BULK, false))
        assertEquals(8..12, PlanGenerator.repRange(GoalType.CUT, true)); assertEquals(12..15, PlanGenerator.repRange(GoalType.CUT, false))
        assertEquals(8..12, PlanGenerator.repRange(GoalType.MAINTENANCE, true)); assertEquals(10..15, PlanGenerator.repRange(GoalType.MAINTENANCE, false))
        val item = success(req(goal = GoalType.BULK)).plan.days[0].items.first()
        val compound = byId.getValue(item.exerciseId).isCompound
        assertEquals(PlanGenerator.repRange(GoalType.BULK, compound), item.repsMin..item.repsMax)
    }

    @Test fun weeklySetsPerMuscle_withinTargetRange_orWarnedWhenTrimmed() {
        for (level in 1..3) for (days in 1..6) {
            val r = req(days = days, minutes = 120, level = level, muscles = setOf("chest", "back", "quads", "biceps"))
            val s = success(r)
            val weekly = s.plan.days.flatMap { it.items }.groupBy { byId.getValue(it.exerciseId).primaryMuscleId }.mapValues { (_, v) -> v.sumOf { it.sets } }
            val range = VolumeTargets.weeklySets(level)
            r.muscleIds.forEach { m ->
                val sets = weekly[m] ?: 0
                val warned = s.warnings.contains(GeneratorWarning.BelowVolumeTarget(m, sets))
                assertTrue("level $level days $days $m: $sets", sets in range || warned)
            }
        }
    }

    @Test fun compoundsComeBeforeIsolation() {
        val s = success(req(muscles = setOf("chest", "biceps")))
        s.plan.days.forEach { d ->
            val flags = d.items.map { byId.getValue(it.exerciseId).isCompound }
            assertEquals(flags.sortedDescending(), flags)
        }
    }

    @Test fun customCatalog_singleExercise_stillWorks() {
        val only = listOf(Fx.exercise("x", "chest", equipment = "bodyweight"))
        val s = success(req(days = 2, muscles = setOf("chest")), only)
        assertTrue(s.plan.days.all { it.items.isNotEmpty() })
    }
}
