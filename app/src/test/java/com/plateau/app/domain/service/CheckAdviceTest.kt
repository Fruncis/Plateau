package com.plateau.app.domain.service

import com.plateau.app.domain.body.CaptureCheck
import com.plateau.app.domain.body.CaptureConditions
import com.plateau.app.domain.body.CaptureQuality
import com.plateau.app.domain.body.CheckStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckAdviceTest {

    private fun c(id: String, status: CheckStatus) = CaptureCheck(id, id, status, "")

    @Test
    fun headlinePrefersFailOverWarn() {
        val checks = listOf(c("framing", CheckStatus.WARN), c("light", CheckStatus.FAIL))
        assertEquals(CheckAdvice.headline(listOf(c("light", CheckStatus.FAIL))), CheckAdvice.headline(checks))
    }

    @Test
    fun headlineFollowsPriority() {
        val checks = listOf(c("shadows", CheckStatus.FAIL), c("distance", CheckStatus.FAIL))
        assertEquals(CheckAdvice.headline(listOf(c("distance", CheckStatus.FAIL))), CheckAdvice.headline(checks))
    }

    @Test
    fun headlineAllOk() {
        assertEquals("Tutto a posto", CheckAdvice.headline(listOf(c("light", CheckStatus.OK), c("framing", CheckStatus.OK))))
    }

    @Test
    fun headlineEmpty() {
        assertEquals("Entra nell'inquadratura", CheckAdvice.headline(emptyList()))
    }

    @Test
    fun everyEmittedIdHasAdvice() {
        val cond = CaptureConditions(0.5, 0.5, 0.1, 0.8, 1.0, true, listOf(10.0), 9, 0.9, 0.7)
        val ids = CaptureQuality.checks(cond, cond).map { it.id }
        assertEquals(setOf("light", "shadows", "exposure", "framing", "distance", "pose", "time"), ids.toSet())
        ids.forEach { id ->
            assertTrue(id, CheckAdvice.advice(c(id, CheckStatus.WARN)).isNotBlank())
            assertTrue(id, CheckAdvice.headline(listOf(c(id, CheckStatus.WARN))).split(" ").size < 4)
        }
    }
}
