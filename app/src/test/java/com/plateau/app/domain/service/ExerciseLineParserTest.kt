package com.plateau.app.domain.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseLineParserTest {
    private fun ex(line: String) = (ExerciseLineParser.parse(line) as LineResult.Exercise).parsed

    @Test fun fullLine_withRangeWeightAndRest() {
        val p = ex("Panca piana 4x8-10 @60kg rest 90s")
        assertEquals("Panca piana", p.rawName)
        assertEquals(listOf(4, 8, 10), listOf(p.sets, p.repsMin, p.repsMax))
        assertEquals(60.0, p.weightKg!!, 0.0)
        assertEquals(90, p.restSec)
    }

    @Test fun prescriptionFirst() {
        val p = ex("4x8-10 Panca piana")
        assertEquals("Panca piana", p.rawName)
        assertEquals(listOf(4, 8, 10), listOf(p.sets, p.repsMin, p.repsMax))
        assertNull(p.weightKg); assertNull(p.restSec)
    }

    @Test fun italianWords_serieDa() {
        val p = ex("3 serie da 12 squat")
        assertEquals("squat", p.rawName)
        assertEquals(listOf(3, 12, 12), listOf(p.sets, p.repsMin, p.repsMax))
    }

    @Test fun fiveByFive() = assertEquals(listOf(5, 5, 5), ex("Squat 5x5").let { listOf(it.sets, it.repsMin, it.repsMax) })

    @Test fun spacedWithEnDash() = assertEquals(listOf(4, 8, 10), ex("Panca 4 x 8–10").let { listOf(it.sets, it.repsMin, it.repsMax) })

    @Test fun restInParenthesesWithSecondsMark() {
        val p = ex("Curl manubri 3x12 (rec 60\")")
        assertEquals("Curl manubri", p.rawName)
        assertEquals(60, p.restSec)
    }

    @Test fun emDashAndTimesSign() {
        val p = ex("Leg press — 4 serie × 15 reps")
        assertEquals("Leg press", p.rawName)
        assertEquals(listOf(4, 15, 15), listOf(p.sets, p.repsMin, p.repsMax))
    }

    @Test fun durationSets() {
        val p = ex("Plank 3x45s")
        assertEquals(3, p.sets); assertEquals(45, p.durationSec); assertNull(p.repsMin)
    }

    @Test fun weightAndRpe() {
        val p = ex("Stacco 3x5 @100kg RPE 8")
        assertEquals(100.0, p.weightKg!!, 0.0); assertEquals(8.0, p.rpe!!, 0.0)
    }

    @Test fun atNumberWithoutUnit_isRpe() {
        val p = ex("Rematore 4x10 @8")
        assertEquals(8.0, p.rpe!!, 0.0); assertNull(p.weightKg)
        assertEquals("Rematore", p.rawName)
    }

    @Test fun weightWithSpaceAndDecimalComma() {
        assertEquals(60.0, ex("Military press 3x8 60 kg").weightKg!!, 0.0)
        assertEquals(62.5, ex("Dip 3x8 62,5kg").weightKg!!, 0.0)
        assertEquals("Military press", ex("Military press 3x8 60 kg").rawName)
    }

    @Test fun restClockAndMinutes() {
        assertEquals(90, ex("Alzate laterali 4x12-15 recupero 1:30").restSec)
        assertEquals(120, ex("Alzate laterali 4x12-15 rest 2 min").restSec)
        assertEquals("Alzate laterali", ex("Alzate laterali 4x12-15 recupero 1:30").rawName)
    }

    @Test fun supersetMarker() {
        val p = ex("A1. Panca piana 4x8")
        assertEquals("A", p.supersetGroup); assertEquals(4, p.sets); assertEquals("Panca piana", p.rawName)
    }

    @Test fun amrap() {
        val a = ex("Trazioni 3 x max")
        assertTrue(a.isAmrap); assertNull(a.repsMin); assertEquals(3, a.sets); assertEquals("Trazioni", a.rawName)
        assertTrue(ex("Curl 3xAMRAP").isAmrap)
    }

    @Test fun noteLine_isNote() {
        assertTrue(ExerciseLineParser.parse("Note: riposo 2 minuti tra le serie") is LineResult.Note)
        assertTrue(ExerciseLineParser.parse("Riscaldamento 10 minuti") is LineResult.Note)
    }

    @Test fun nameOnly() {
        val p = ex("Panca piana")
        assertNull(p.sets); assertNull(p.repsMin)
    }

    @Test fun empty_isUnparsed() = assertTrue(ExerciseLineParser.parse("") is LineResult.Unparsed)

    @Test(timeout = 1_000) fun veryLongLineWithoutNumbers_doesNotHang() {
        ExerciseLineParser.parse("panca ".repeat(2_000))
    }
}
