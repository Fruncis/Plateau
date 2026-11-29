package com.plateau.app.domain.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitSelectorTest {
    @Test fun select_mapsDaysToSplit() {
        assertEquals(listOf(SplitType.FULL_BODY, SplitType.FULL_BODY, SplitType.FULL_BODY), (1..3).map(SplitSelector::select))
        assertEquals(SplitType.UPPER_LOWER, SplitSelector.select(4))
        assertEquals(listOf(SplitType.PPL, SplitType.PPL), (5..6).map(SplitSelector::select))
    }

    @Test fun select_rejects0And7() {
        listOf(0, 7).forEach { d ->
            try { SplitSelector.select(d); throw AssertionError("$d accettato") } catch (e: IllegalArgumentException) { }
        }
    }

    @Test fun weekdays_hasSizeOfDays_andIsStrictlyIncreasing() {
        for (d in 1..6) {
            val w = SplitSelector.weekdays(d)
            assertEquals(d, w.size)
            assertTrue(w.zipWithNext().all { (a, b) -> a < b })
        }
        assertEquals(listOf(1), SplitSelector.weekdays(1))
        assertEquals(listOf(1, 4), SplitSelector.weekdays(2))
        assertEquals(listOf(1, 3, 5), SplitSelector.weekdays(3))
        assertEquals(listOf(1, 2, 4, 5), SplitSelector.weekdays(4))
        assertEquals(listOf(1, 2, 3, 4, 5), SplitSelector.weekdays(5))
        assertEquals(listOf(1, 2, 3, 4, 5, 6), SplitSelector.weekdays(6))
    }

    @Test fun templates_everyRequestedMuscleAppears() {
        val requested = setOf("chest", "back", "quads", "biceps", "calves")
        for (d in 1..6) {
            val t = SplitSelector.templates(SplitSelector.select(d), d, requested)
            assertEquals(requested, t.flatMap { it.muscleIds }.toSet())
        }
    }

    @Test fun templates_neverContainsEmptyDay() {
        val t = SplitSelector.templates(SplitType.PPL, 5, setOf("chest"))
        assertEquals(5, t.size)
        assertTrue(t.all { it.muscleIds.isNotEmpty() })
    }

    @Test fun templates_fullBody3Days_eachMuscleAtLeastTwice() {
        val requested = setOf("chest", "back", "quads")
        val t = SplitSelector.templates(SplitType.FULL_BODY, 3, requested)
        requested.forEach { m -> assertTrue(t.count { m in it.muscleIds } >= 2) }
    }
}
