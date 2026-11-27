package com.plateau.app.domain.service

import com.plateau.app.Fx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressionEngineTest {
    private fun s(session: String, idx: Int, w: Double, r: Int, at: Long) = Fx.log("$session-$idx", session, "a", idx, w, r, at)

    @Test fun e1rm_epley() {
        assertEquals(76.0, ProgressionEngine.e1rm(60.0, 8), 1e-9)
        assertEquals(79.1667, ProgressionEngine.e1rm(62.5, 8), 1e-4)
        assertEquals(126.667, ProgressionEngine.e1rm(100.0, 8), 1e-3)
    }

    @Test fun e1rm_singleRep_equalsWeight() = assertEquals(100.0, ProgressionEngine.e1rm(100.0, 1), 1e-9)

    @Test fun e1rm_zeroOrNegativeInput_isZero() {
        assertEquals(0.0, ProgressionEngine.e1rm(0.0, 8), 0.0)
        assertEquals(0.0, ProgressionEngine.e1rm(-10.0, 8), 0.0)
        assertEquals(0.0, ProgressionEngine.e1rm(60.0, 0), 0.0)
        assertEquals(0.0, ProgressionEngine.e1rm(60.0, -1), 0.0)
    }

    @Test fun volumeLoad_sumsWeightTimesReps() {
        val sets = listOf(s("x", 0, 60.0, 8, 1), s("x", 1, 60.0, 8, 2), s("x", 2, 60.0, 7, 3))
        assertEquals(1380.0, ProgressionEngine.volumeLoad(sets), 1e-9)
    }

    @Test fun prEvents_firstEverSet_isNotAPr() =
        assertTrue(ProgressionEngine.prEvents(listOf(s("x", 0, 60.0, 8, 1))).isEmpty())

    @Test fun prEvents_strictlyHigherE1rm_isAPr() {
        val prs = ProgressionEngine.prEvents(listOf(s("x", 0, 60.0, 8, 1), s("y", 0, 62.5, 8, 2)))
        assertEquals(listOf("y-0"), prs.map { it.id })
    }

    @Test fun prEvents_equalE1rm_isNotAPr() =
        assertTrue(ProgressionEngine.prEvents(listOf(s("x", 0, 60.0, 8, 1), s("y", 0, 60.0, 8, 2))).isEmpty())

    @Test fun prEvents_orderedByDate() {
        val sets = listOf(s("c", 0, 70.0, 8, 30), s("a", 0, 60.0, 8, 10), s("b", 0, 65.0, 8, 20))
        assertEquals(listOf("b-0", "c-0"), ProgressionEngine.prEvents(sets).map { it.id })
    }

    @Test fun doubleProgression_allSetsAtTop_raisesWeight() {
        val last = listOf(s("x", 0, 60.0, 10, 1), s("x", 1, 60.0, 10, 2), s("x", 2, 60.0, 10, 3))
        val sug = ProgressionEngine.doubleProgression("a", "A", 8, 10, last, emptyList())!!
        assertEquals(62.5, sug.suggestedWeight, 1e-9)
        assertEquals(8, sug.targetReps)
    }

    @Test fun doubleProgression_notAtTop_keepsWeightAndTargetsOneMoreRep() {
        val last = listOf(s("x", 0, 60.0, 10, 1), s("x", 1, 60.0, 10, 2), s("x", 2, 60.0, 9, 3))
        val sug = ProgressionEngine.doubleProgression("a", "A", 8, 10, last, emptyList())!!
        assertEquals(60.0, sug.suggestedWeight, 1e-9)
        assertEquals(10, sug.targetReps)
        assertEquals(0, sug.weeksAtTop)
    }

    @Test fun doubleProgression_weeksAtTop_countsConsecutiveSessionsAtTop() {
        val top = { id: String -> listOf(s(id, 0, 60.0, 10, 1), s(id, 1, 60.0, 10, 2)) }
        val notTop = listOf(s("old", 0, 60.0, 8, 0))
        val sug = ProgressionEngine.doubleProgression("a", "A", 8, 10, top("x"), listOf(top("y"), top("z"), notTop, top("w")))!!
        assertEquals(3, sug.weeksAtTop)
    }

    @Test fun doubleProgression_noSets_isNull() =
        assertNull(ProgressionEngine.doubleProgression("a", "A", 8, 10, emptyList(), emptyList()))
}
