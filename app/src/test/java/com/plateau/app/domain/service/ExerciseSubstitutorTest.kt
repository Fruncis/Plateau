package com.plateau.app.domain.service

import com.plateau.app.Fx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExerciseSubstitutorTest {
    private val original = Fx.exercise("bench", "chest", pattern = "push", equipment = "barbell", difficulty = 2, compound = true)
    private val all = setOf("barbell", "dumbbell", "machine", "cable")
    private fun pick(cands: List<com.plateau.app.data.local.entity.Exercise>, prev: Set<String> = emptySet(), level: Int = 3, eq: Set<String> = all) =
        ExerciseSubstitutor.pick(original, cands, prev, level, eq)

    @Test fun neverReturnsOriginal() = assertNull(pick(listOf(original)))

    @Test fun sameMuscleAndPattern() {
        val wrongMuscle = Fx.exercise("a", "back", pattern = "push", difficulty = 2)
        val wrongPattern = Fx.exercise("b", "chest", pattern = "pull", difficulty = 2)
        val ok = Fx.exercise("c", "chest", pattern = "push", difficulty = 2)
        assertEquals("c", pick(listOf(wrongMuscle, wrongPattern, ok))?.id)
    }

    @Test fun respectsEquipment() {
        val machine = Fx.exercise("m", "chest", equipment = "machine", difficulty = 2)
        val bw = Fx.exercise("z_bw", "chest", equipment = "bodyweight", difficulty = 2)
        assertEquals("z_bw", pick(listOf(machine, bw), eq = setOf("dumbbell"))?.id)
    }

    @Test fun difficultyWithinPlusMinusOne_andNotAboveUserLevel() {
        val tooHard = Fx.exercise("a", "chest", difficulty = 3)
        assertNull(pick(listOf(tooHard), level = 2))
        val far = Fx.exercise("b", "chest", difficulty = 1)
        val orig3 = original.copy(difficulty = 3)
        assertNull(ExerciseSubstitutor.pick(orig3, listOf(far), emptySet(), 3, all))
    }

    @Test fun keepsCompoundAsCompound() =
        assertNull(pick(listOf(Fx.exercise("iso", "chest", compound = false, difficulty = 2))))

    @Test fun prefersExerciseNotUsedInPreviousCycle() {
        val a = Fx.exercise("a", "chest", difficulty = 2)
        val b = Fx.exercise("b", "chest", difficulty = 2)
        assertEquals("b", pick(listOf(a, b), prev = setOf("a"))?.id)
    }

    @Test fun fallsBackToPreviousCycleExercise_whenOnlyOption() =
        assertEquals("a", pick(listOf(Fx.exercise("a", "chest", difficulty = 2)), prev = setOf("a"))?.id)

    @Test fun returnsNullWhenNoCandidate() = assertNull(pick(emptyList()))

    @Test fun deterministic_tieBreakById() {
        val c = Fx.exercise("c", "chest", difficulty = 2)
        val a = Fx.exercise("a", "chest", difficulty = 2)
        assertEquals("a", pick(listOf(c, a))?.id)
        val sameDiff = Fx.exercise("z", "chest", difficulty = 2)
        val otherDiff = Fx.exercise("b", "chest", difficulty = 1)
        assertEquals("z", pick(listOf(otherDiff, sameDiff))?.id)
    }
}
