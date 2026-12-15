package com.plateau.app.domain.body

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyMeasurerTest {

    @Test fun misureDallaSagoma() {
        val s = TestSilhouette.build()
        val m = BodyMeasurer.measure(s.pose, s.mask)!!
        assertEquals(321.0, m.bodyHeightPx, 0.0)
        assertEquals(81.0, m.shoulderWidthPx, 0.0)
        assertEquals(81.0, m.chestWidthPx, 0.0)
        assertEquals(51.0, m.waistWidthPx, 0.0)
        assertEquals(61.0, m.hipWidthPx, 0.0)
        assertEquals(listOf(15.0, 15.0), m.armWidthsPx)
        assertEquals(listOf(25.0, 25.0), m.thighWidthsPx)
        assertEquals(listOf(25.0, 25.0), m.calfWidthsPx)
    }

    @Test fun bracciaAttaccateNonAllarganoIlPetto() {
        val s = TestSilhouette.build(armsTouchChest = true)
        val m = BodyMeasurer.measure(s.pose, s.mask)!!
        // senza taglio il petto prenderebbe anche le braccia: 121 px invece di 81
        assertTrue("petto ${m.chestWidthPx}", m.chestWidthPx <= 90.0)
        assertEquals(51.0, m.waistWidthPx, 0.0)
    }

    @Test fun braccioNascostoNonTagliaIlBusto() {
        // gomito dietro il busto (visibilità bassa): la sua linea non dice dove finisce il busto
        val s = TestSilhouette.build(armsTouchChest = true)
        val vis = s.pose.visibility + (Landmark.LEFT_ELBOW to 0.1f) + (Landmark.RIGHT_ELBOW to 0.1f)
        val m = BodyMeasurer.measure(PoseLandmarks(s.pose.points, vis), s.mask)!!
        assertEquals(121.0, m.chestWidthPx, 0.0)
    }

    @Test fun bracciaPerLato() {
        val s = TestSilhouette.build(leftArmExtra = 5)
        val m = BodyMeasurer.measure(s.pose, s.mask)!!
        assertEquals(listOf(20.0, 15.0), m.armWidthsPx)
    }

    /** Maschera 100x10 con i run [runs] nella riga 5. */
    private fun rowMask(vararg runs: IntRange): BodyMask {
        val v = FloatArray(100 * 10)
        runs.forEach { r -> for (x in r) v[5 * 100 + x] = 1f }
        return BodyMask(100, 10, v)
    }

    @Test fun artiSeparatiMisurati() {
        val mask = rowMask(10..19, 70..79)
        assertEquals(listOf(10.0, 10.0), BodyMeasurer.limbWidths(mask, listOf(Point(15f, 5f), Point(75f, 5f)), 50, 20.0))
    }

    @Test fun artiNelloStessoRunNonMisurati() {
        val mask = rowMask(10..39)
        assertEquals(emptyList<Double>(), BodyMeasurer.limbWidths(mask, listOf(Point(12f, 5f), Point(35f, 5f)), 50, null))
    }

    @Test fun runCheContieneIlCentroNonMisurato() {
        val mask = rowMask(10..19, 40..79)
        assertEquals(emptyList<Double>(), BodyMeasurer.limbWidths(mask, listOf(Point(15f, 5f), Point(75f, 5f)), 50, null))
    }

    @Test fun runTroppoLargoNonMisurato() {
        val mask = rowMask(10..19, 60..80)
        assertEquals(emptyList<Double>(), BodyMeasurer.limbWidths(mask, listOf(Point(15f, 5f), Point(70f, 5f)), 50, 20.0))
        assertEquals(listOf(10.0, 21.0), BodyMeasurer.limbWidths(mask, listOf(Point(15f, 5f), Point(70f, 5f)), 50, 21.0))
    }

    @Test fun gambeCheSiToccanoNessunaMisura() {
        val s = TestSilhouette.build(joinLegs = true)
        val m = BodyMeasurer.measure(s.pose, s.mask)!!
        assertEquals(emptyList<Double>(), m.thighWidthsPx)
        assertEquals(emptyList<Double>(), m.calfWidthsPx)
        assertEquals(listOf(15.0, 15.0), m.armWidthsPx)
        assertNull(BodyAnalysis.development(m).getValue(BodyRegion.LEGS))
    }

    @Test fun senzaSpalleENull() {
        val s = TestSilhouette.build()
        val pose = PoseLandmarks(s.pose.points - Landmark.LEFT_SHOULDER, s.pose.visibility)
        assertNull(BodyMeasurer.measure(pose, s.mask))
    }

    @Test fun mascheraVuotaENull() {
        val s = TestSilhouette.build()
        val empty = BodyMask(TestSilhouette.W, TestSilhouette.H, FloatArray(TestSilhouette.W * TestSilhouette.H))
        assertNull(BodyMeasurer.measure(s.pose, empty))
    }

    @Test fun simmetriaPienaSuSagomaSimmetrica() {
        val sym = TestSilhouette.result().symmetry!!
        assertEquals(100.0, sym.overall.value, 1e-9)
        listOf("Spalle", "Vita", "Braccia", "Cosce", "Polpacci", "Altezza spalle").forEach {
            assertEquals(it, 100.0, sym.items.getValue(it), 1e-9)
        }
    }

    @Test fun simmetriaMinoreConUnBraccioPiuLargo() {
        val s = TestSilhouette.build(leftArmExtra = 5)
        val sym = BodyAnalysis.analyze(CapturePose.FRONT, s.pose, s.mask, s.luma, 9, null)!!.symmetry!!
        assertTrue(sym.items.getValue("Braccia") < 100.0)
        assertTrue(sym.overall.value < 100.0)
    }

    @Test fun altezzaSpalleMinoreConSpalleAQuoteDiverse() {
        val s = TestSilhouette.build(leftShoulderDy = 15)
        val sym = BodyAnalysis.analyze(CapturePose.FRONT, s.pose, s.mask, s.luma, 9, null)!!.symmetry!!
        assertTrue(sym.items.getValue("Altezza spalle") < 100.0)
    }

    @Test fun angoliDellaPosa() {
        val angles = BodyMeasurer.poseAngles(TestSilhouette.build().pose)
        assertEquals(5, angles.size)
        assertEquals(0.0, angles[4], 1e-9) // spalle in orizzontale
        assertNotNull(angles[0])
        assertEquals(-angles[0], angles[1], 1e-9) // braccia speculari
    }
}
