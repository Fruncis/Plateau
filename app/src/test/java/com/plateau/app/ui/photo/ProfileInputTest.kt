package com.plateau.app.ui.photo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileInputTest {

    @Test
    fun valoriValidi() {
        val r = parseProfileInput("180", "80", "1995", 2026)
        assertTrue(r.isValid)
        assertEquals(180.0, r.heightCm!!, 0.0)
        assertEquals(80.0, r.weightKg!!, 0.0)
        assertEquals(1995, r.birthYear)
        assertNull(r.heightError)
        assertNull(r.weightError)
        assertNull(r.birthYearError)
    }

    @Test
    fun virgolaDecimaleAccettata() {
        val r = parseProfileInput(" 175,5 ", "72,5", "1990", 2026)
        assertTrue(r.isValid)
        assertEquals(72.5, r.weightKg!!, 0.0)
        assertEquals(175.5, r.heightCm!!, 0.0)
    }

    @Test
    fun puntoDecimaleAccettato() {
        assertEquals(72.5, parseProfileInput("180", "72.5", "1990", 2026).weightKg!!, 0.0)
    }

    @Test
    fun altezzaFuoriIntervalloDaErroreSoloAllAltezza() {
        val r = parseProfileInput("100", "80", "1995", 2026)
        assertFalse(r.isValid)
        assertNotNull(r.heightError)
        assertNull(r.weightError)
        assertNull(r.birthYearError)
        assertNull(r.heightCm)
    }

    @Test
    fun estremiInclusi() {
        assertTrue(parseProfileInput("120", "35", "1930", 2026).isValid)
        assertTrue(parseProfileInput("230", "250", "2012", 2026).isValid)
        assertFalse(parseProfileInput("119", "80", "1995", 2026).isValid)
        assertFalse(parseProfileInput("231", "80", "1995", 2026).isValid)
        assertNotNull(parseProfileInput("180", "34,9", "1995", 2026).weightError)
        assertNotNull(parseProfileInput("180", "250,1", "1995", 2026).weightError)
        assertNotNull(parseProfileInput("180", "80", "1929", 2026).birthYearError)
    }

    @Test
    fun annoTroppoRecenteDaErroreAnno() {
        val r = parseProfileInput("180", "80", "2013", 2026)
        assertFalse(r.isValid)
        assertNotNull(r.birthYearError)
        assertNull(r.heightError)
    }

    @Test
    fun campoVuotoODiTestoDaErrore() {
        val r = parseProfileInput("", "  ", "abc", 2026)
        assertFalse(r.isValid)
        assertNotNull(r.heightError)
        assertNotNull(r.weightError)
        assertNotNull(r.birthYearError)
    }

    @Test
    fun annoConDecimaliNonValido() {
        assertNotNull(parseProfileInput("180", "80", "1995,5", 2026).birthYearError)
    }
}
