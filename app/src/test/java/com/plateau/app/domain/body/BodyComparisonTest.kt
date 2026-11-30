package com.plateau.app.domain.body

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test fun sviluppoNonMisuratoNienteDifferenza() {
        val prev = TestSilhouette.result()
        val s = TestSilhouette.build(joinLegs = true)
        val cur = BodyAnalysis.analyze(CapturePose.FRONT, s.pose, s.mask, s.luma, 9, null)!!
        val c = BodyComparison.compare(cur, prev)
        val legs = c.regions.first { it.region == BodyRegion.LEGS }
        assertNull(legs.developmentDelta)
        assertEquals(0.0, legs.definitionDelta, 1e-9)
        assertEquals(0.0, c.regions.first { it.region == BodyRegion.SHOULDERS }.developmentDelta!!, 1e-9)
        // anche al contrario (precedente non misurato)
        assertNull(BodyComparison.compare(prev, cur).regions.first { it.region == BodyRegion.LEGS }.developmentDelta)
    }

    @Test fun poseDiverse() {
        val c = BodyComparison.compare(TestSilhouette.result(CapturePose.FRONT), TestSilhouette.result(CapturePose.BACK))
        assertEquals(5, c.reliability)
        assertTrue("Pose diverse: confronto non possibile" in c.warnings)
        assertTrue(c.regions.all { it.developmentDelta == 0.0 && it.definitionDelta == 0.0 })
    }
}
