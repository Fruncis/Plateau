package com.plateau.app.domain.service

import com.plateau.app.Fx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseMatcherTest {
    private val panca = Fx.exercise("panca", name = "Panca piana", aliases = "[\"Bench press\", \"Panca bilanciere\"]")
    private val squat = Fx.exercise("squat", "quads", name = "Squat", aliases = "[\"Back squat\"]")
    private val curl = Fx.exercise("curl", "biceps", name = "Curl manubri", aliases = "[\"DB curl\"]")
    private val rem = Fx.exercise("rem", "back", name = "Rematore", aliases = "not json")
    private val leg = Fx.exercise("leg", "quads", name = "Leg press", aliases = "[]")
    private val catalog = listOf(panca, squat, curl, rem, leg)

    @Test fun normalize_lowercasesRemovesAccentsAndPunctuation() =
        assertEquals("panca piana", ExerciseMatcher.normalize("Pànca  Piana!"))

    @Test fun exactName_caseInsensitive() =
        assertEquals(MatchResult.Exact(panca), ExerciseMatcher.match("PANCA PIANA", catalog))

    @Test fun exactAlias_enToIt() =
        assertEquals(MatchResult.Exact(panca), ExerciseMatcher.match("Bench press", catalog))

    @Test fun accentsIgnored() =
        assertEquals(MatchResult.Exact(panca), ExerciseMatcher.match("Pànca piàna", catalog))

    @Test fun aliasesWithInvalidJson_areIgnoredWithoutCrash() =
        assertEquals(MatchResult.Exact(rem), ExerciseMatcher.match("rematore", catalog))

    @Test fun typoWithinThreshold_isFuzzy_withConfidenceAtLeast07() {
        val r = ExerciseMatcher.match("Panca pina", catalog) as MatchResult.Fuzzy
        assertEquals(panca, r.exercise)
        assertTrue(r.confidence >= 0.7)
    }

    @Test fun inputWithExtraWords_matchesByTokens() {
        val r = ExerciseMatcher.match("Panca piana con bilanciere", catalog) as MatchResult.Fuzzy
        assertEquals(panca, r.exercise)
        assertEquals(0.8, r.confidence, 1e-9)
    }

    @Test fun belowThreshold_isNone_withUpToThreeSuggestions() {
        val r = ExerciseMatcher.match("Croci ai cavi alti", catalog) as MatchResult.None
        assertTrue(r.suggestions.size in 1..3)
    }

    @Test fun ambiguous_returnsCandidates() {
        val a = Fx.exercise("a", name = "Curl A")
        val b = Fx.exercise("b", name = "Curl B")
        val r = ExerciseMatcher.match("Curl C", listOf(a, b)) as MatchResult.Ambiguous
        assertEquals(setOf(a, b), r.candidates.toSet())
    }

    @Test fun emptyInput_isNone() = assertTrue(ExerciseMatcher.match("  ", catalog) is MatchResult.None)

    @Test(timeout = 2_000) fun veryLongInput_doesNotHang() {
        val r = ExerciseMatcher.match("x".repeat(10_000), catalog)
        assertTrue(r is MatchResult.None)
    }
}
