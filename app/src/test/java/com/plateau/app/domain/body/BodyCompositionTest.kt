package com.plateau.app.domain.body

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyCompositionTest {

    private val profile = BodyProfile(heightCm = 180.0, weightKg = 80.0, birthYear = 1996, sexMale = true)

    private fun measurements(waistPx: Double) = Measurements(
        bodyHeightPx = 1000.0, shoulderWidthPx = 260.0, chestWidthPx = 240.0, waistWidthPx = waistPx,
        hipWidthPx = 200.0, armWidthsPx = emptyList(), thighWidthsPx = emptyList(), calfWidthsPx = emptyList(),
    )

    private fun ffmiOf(bf: Double) = 80.0 * (1 - bf / 100) / (1.8 * 1.8)

    @Test fun soloDeurenbergSenzaVita() {
        val c = BodyComposition.estimate(measurements(0.0), profile, 1.0, currentYear = 2026)
        val bf = c.bodyFatPercent
        assertEquals(20.33, bf.value, 0.05)
        assertEquals(bf.value - 5, bf.low!!, 1e-9)
        assertEquals(bf.value + 5, bf.high!!, 1e-9)
        assertEquals("Deurenberg (BMI, età, sesso)", c.method)
        assertEquals(55, bf.reliability)
        assertEquals(50, c.ffmi.reliability)
        assertEquals(ffmiOf(bf.value), c.ffmi.value, 1e-9)
        assertEquals(ffmiOf(bf.high!!), c.ffmi.low!!, 1e-9)
        assertEquals(ffmiOf(bf.low!!), c.ffmi.high!!, 1e-9)
        assertEquals(c.ffmi.value + 6.1 * (1.8 - 1.8), c.normalizedFfmi.value, 1e-9)
    }

    @Test fun combinatoConVita() {
        val c = BodyComposition.estimate(measurements(170.0), profile, 1.0, currentYear = 2026)
        val bf = c.bodyFatPercent
        assertEquals("Deurenberg + RFM dalla foto", c.method)
        assertEquals(4.0, bf.high!! - bf.value, 1e-9)
        assertEquals(4.0, bf.value - bf.low!!, 1e-9)
        assertEquals(65, bf.reliability)
        // a = 15.3, b = 0.75 * a: circonferenza di Ramanujan, poi RFM
        val a = 170.0 * 0.18 / 2
        val b = 0.75 * a
        val circ = Math.PI * (3 * (a + b) - Math.sqrt((3 * a + b) * (a + 3 * b)))
        val rfm = 64 - 20 * (180.0 / circ)
        assertEquals((20.33 + rfm) / 2, bf.value, 0.05)
        assertEquals(ffmiOf(bf.value), c.ffmi.value, 1e-9)
    }

    @Test fun profonditaDiLatoUsataSeDisponibile() {
        val front = BodyComposition.estimate(measurements(170.0), profile, 1.0, currentYear = 2026)
        val side = BodyComposition.estimate(measurements(170.0), profile, 1.0, sideWaistDepthPx = 200.0, currentYear = 2026)
        assertTrue(side.bodyFatPercent.value != front.bodyFatPercent.value)
    }

    @Test fun grassoLimitato() {
        val tiny = BodyProfile(heightCm = 200.0, weightKg = 40.0, birthYear = 2010, sexMale = true)
        val c = BodyComposition.estimate(measurements(0.0), tiny, 1.0, currentYear = 2026)
        assertEquals(3.0, c.bodyFatPercent.value, 1e-9)
        assertTrue(c.bodyFatPercent.low!! >= 3.0)
    }
}
