package com.plateau.app.domain.service

import com.plateau.app.Fx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanDetailAssemblerTest {
    private val plan = Fx.plan()
    private val ex = listOf(Fx.exercise("a"), Fx.exercise("b")).associateBy { it.id }

    @Test fun assemble_ordersDaysAndExercisesByOrder() {
        val days = listOf(Fx.day("d2", order = 1), Fx.day("d1", order = 0))
        val pes = listOf(Fx.pe("x2", "d1", "b", order = 1), Fx.pe("x1", "d1", "a", order = 0), Fx.pe("y", "d2", "a"))
        val detail = PlanDetailAssembler.assemble(plan, days, pes, ex, emptyList())
        assertEquals(listOf("d1", "d2"), detail.days.map { it.day.id })
        assertEquals(listOf("x1", "x2"), detail.days[0].exercises.map { it.planExercise.id })
    }

    @Test fun assemble_keepsLastThreeSetsMostRecentFirst() {
        val logs = (1..5).map { Fx.log("l$it", "s", "a", it, 50.0 + it, 8, at = it * 1000L) }
        val detail = PlanDetailAssembler.assemble(plan, listOf(Fx.day("d1")), listOf(Fx.pe("x", "d1", "a")), ex, logs)
        assertEquals(listOf(5000L, 4000L, 3000L), detail.days[0].exercises[0].lastSets.map { it.date })
    }

    @Test fun assemble_skipsPlanExerciseWithMissingExercise() {
        val pes = listOf(Fx.pe("x", "d1", "missing"), Fx.pe("y", "d1", "a", 1))
        val detail = PlanDetailAssembler.assemble(plan, listOf(Fx.day("d1")), pes, ex, emptyList())
        assertEquals(listOf("y"), detail.days[0].exercises.map { it.planExercise.id })
    }

    @Test fun assemble_planWithoutDays_hasEmptyDays() {
        assertTrue(PlanDetailAssembler.assemble(plan, emptyList(), emptyList(), ex, emptyList()).days.isEmpty())
    }
}
