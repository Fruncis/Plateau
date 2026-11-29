package com.plateau.app.domain.body

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyComparisonTest {

    @Test fun risultatiUguali() {
        val r = TestSilhouette.result()
        val c = BodyComparison.compare(r, r)
        assertTrue(c.regions.all { it.developmentDelta == 0.0 && it.definitionDelta == 0.0 })
        assertEquals(BodyRegion.entries.toList(), c.regions.map { it.region })
        assertEquals(0.0, c.shoulderToWaistDelta!!, 1e-9)
        assertEquals(0.0, c.symmetryDelta!!, 1e-9)
        assertEquals(1.0, c.conditionMatch, 1e-9)
        assertTrue(c.warnings.isEmpty())
        assertEquals(CaptureQuality.reliability(0.80, r.conditions.quality), c.reliability)
    }

    @Test fun orarioDiversoDiCinqueOre() {
        val prev = TestSilhouette.result(hourOfDay = 9)
        val cur = TestSilhouette.result(hourOfDay = 14)
        val same = BodyComparison.compare(prev, prev)
        val c = BodyComparison.compare(cur, prev)
        assertEquals(1, c.warnings.size)
        assertTrue(c.warnings.single().contains("orario", ignoreCase = true))
        assertTrue(c.conditionMatch < 1.0)
        assertTrue(c.reliability < same.reliability)
    }

    @Test fun poseDiverse() {
        val c = BodyComparison.compare(TestSilhouette.result(CapturePose.FRONT), TestSilhouette.result(CapturePose.BACK))
        assertEquals(5, c.reliability)
        assertTrue("Pose diverse: confronto non possibile" in c.warnings)
        assertTrue(c.regions.all { it.developmentDelta == 0.0 && it.definitionDelta == 0.0 })
    }
}
