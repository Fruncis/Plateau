package com.plateau.app.domain.service

import org.junit.Assert.assertEquals
import org.junit.Test

class DaySegmenterTest {
    private fun segment(raw: String) = DaySegmenter.segment(PlanTextNormalizer.normalize(raw))

    @Test fun italianWeekdayHeading() {
        val d = segment("## Lunedì - Petto e Tricipiti\nPanca 4x8").single()
        assertEquals(listOf(1), d.weekdays)
        assertEquals("Lunedì - Petto e Tricipiti", d.label)
        assertEquals(listOf("Panca 4x8"), d.lines.map { it.text })
    }

    @Test fun giornoA_withoutWeekday() {
        val d = segment("Giorno A: Push\nPanca 4x8").single()
        assertEquals(emptyList<Int>(), d.weekdays)
        assertEquals("Giorno A: Push", d.label)
    }

    @Test fun englishWeekdays() {
        val days = segment("# Monday\nBench 3x8\n# Wed\nSquat 3x5")
        assertEquals(listOf(listOf(1), listOf(3)), days.map { it.weekdays })
    }

    @Test fun multipleWeekdaysInOneHeading() {
        assertEquals(listOf(1, 4), segment("## Lun/Gio - Upper\nPanca 3x8").single().weekdays)
        assertEquals(listOf(1, 4), segment("## Lunedì e Giovedì\nPanca 3x8").single().weekdays)
    }

    @Test fun dayLabelPatterns() {
        val days = segment("# Day 1\nA 3x8\n# Allenamento 2\nB 3x8\n# Workout B\nC 3x8\n# Seduta 3\nD 3x8")
        assertEquals(listOf("Day 1", "Allenamento 2", "Workout B", "Seduta 3"), days.map { it.label })
    }

    @Test fun noDayHeadings_returnsSingleDayGiorno1() {
        val d = segment("Panca 4x8\nSquat 5x5").single()
        assertEquals("Giorno 1", d.label)
        assertEquals(2, d.lines.size)
    }

    @Test fun nonDayHeadingBeforeFirstDay_isNotADay() {
        val lines = PlanTextNormalizer.normalize("# Scheda forza\n## Lunedì\nPanca 4x8")
        assertEquals(1, DaySegmenter.segment(lines).size)
        assertEquals(listOf("Scheda forza"), DaySegmenter.preamble(lines).map { it.text })
    }

    @Test fun abbreviationsOnlyAsWholeTokens() {
        assertEquals(listOf(3), segment("## Mercoledì\nA 3x8").single().weekdays)
        // "mercato" contiene "mer" ma non è un giorno.
        assertEquals("Giorno 1", segment("## Al mercato\nA 3x8").single().label)
    }
}
