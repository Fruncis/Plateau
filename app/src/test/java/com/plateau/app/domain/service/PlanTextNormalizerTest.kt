package com.plateau.app.domain.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanTextNormalizerTest {
    private fun texts(raw: String) = PlanTextNormalizer.normalize(raw).map { it.text }

    @Test fun markdownHeading_isHeadingWithoutHashes() {
        val l = PlanTextNormalizer.normalize("## Lunedì - Petto").single()
        assertEquals("Lunedì - Petto", l.text)
        assertTrue(l.isHeading)
    }

    @Test fun bulletsAndNumberedMarkers_areStripped() =
        assertEquals(listOf("Panca", "Squat", "Stacco", "Rematore", "Dip"), texts("- Panca\n* Squat\n• Stacco\n1. Rematore\n2) Dip"))

    @Test fun boldItalicCodeAndLinks_areStripped() =
        assertEquals(listOf("Panca piana 4x8", "Squat 5x5 video"), texts("**Panca piana** `4x8`\n_Squat_ 5x5 [video](https://x.y/z)"))

    @Test fun tableRow_isJoinedByCells() =
        assertEquals(listOf("Panca piana 4x8-10 60kg"), texts("| Panca piana | 4x8-10 | 60kg |"))

    @Test fun tableSeparatorAndHeaderRows_areDropped() =
        assertEquals(listOf("Panca 4x8", "Squat 5x5"), texts("| Esercizio | Serie |\n|---|:---:|\n| Panca | 4x8 |\n| Squat | 5x5 |"))

    @Test fun crlfAndMixedLineEndings() {
        val lines = PlanTextNormalizer.normalize("A 3x8\r\nB 3x8\rC 3x8\nD 3x8")
        assertEquals(listOf("A 3x8", "B 3x8", "C 3x8", "D 3x8"), lines.map { it.text })
        assertEquals(listOf(1, 2, 3, 4), lines.map { it.number })
    }

    @Test fun nonBreakingSpacesAndTypographicDashes_areNormalized() =
        assertEquals(listOf("Panca 4 x 8-10 - note"), texts("Panca 4 × 8–10 — note"))

    @Test fun lineEndingWithColonAndNoDigits_isHeading() {
        val l = PlanTextNormalizer.normalize("Lunedì:").single()
        assertTrue(l.isHeading)
        assertEquals("Lunedì", l.text)
        assertFalse(PlanTextNormalizer.normalize("Recupero 2:").single().isHeading)
    }

    @Test fun emptyOrWhitespaceInput_returnsEmptyList() {
        assertTrue(PlanTextNormalizer.normalize("").isEmpty())
        assertTrue(PlanTextNormalizer.normalize("  \n\t\n ").isEmpty())
    }
}
