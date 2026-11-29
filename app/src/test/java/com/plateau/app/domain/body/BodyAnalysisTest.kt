package com.plateau.app.domain.body

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyAnalysisTest {

    private fun m(shoulder: Double, waist: Double) = Measurements(
        bodyHeightPx = 1000.0, shoulderWidthPx = shoulder, chestWidthPx = waist, waistWidthPx = waist,
        hipWidthPx = 100.0, armWidthsPx = emptyList(), thighWidthsPx = emptyList(), calfWidthsPx = emptyList(),
    )

    @Test fun sviluppoSpalle() {
        assertEquals(100.0, BodyAnalysis.development(m(165.0, 100.0)).getValue(BodyRegion.SHOULDERS)!!, 1e-9)
        assertEquals(0.0, BodyAnalysis.development(m(120.0, 100.0)).getValue(BodyRegion.SHOULDERS)!!, 1e-9)
        assertEquals(50.0, BodyAnalysis.development(m(142.5, 100.0)).getValue(BodyRegion.SHOULDERS)!!, 1e-9)
    }

    @Test fun risultatoDiFronte() {
        val r = TestSilhouette.result()
        assertEquals(BodyRegion.entries.toList(), r.regions.map { it.region })
        assertNotNull(r.proportions)
        assertNotNull(r.symmetry)
        assertEquals(81.0 / 51.0, r.proportions!!.shoulderToWaist.value, 1e-9)
        // luma uniforme: nessuna definizione
        assertEquals(0.0, r.separation.value, 1e-9)
        assertEquals("Bassa", r.separationGrade)
        val abs = r.regions.first { it.region == BodyRegion.ABS }
        assertEquals(abs.definition, abs.development)
        assertEquals(45, abs.development.reliability)
        assertEquals(60, r.regions.first { it.region == BodyRegion.SHOULDERS }.development.reliability)
        assertEquals("plateau-body-1", r.modelVersion)
        assertTrue(r.overallReliability in 5..95)
    }

    @Test fun lumaConTramaDaDefinizione() {
        val s = TestSilhouette.build()
        val w = TestSilhouette.W
        val checker = LumaImage(w, TestSilhouette.H, FloatArray(s.luma.luma.size) { i -> if ((i % w + i / w) % 2 == 0) 0.4f else 0.6f })
        val r = BodyAnalysis.analyze(CapturePose.FRONT, s.pose, s.mask, checker, 9, null)!!
        assertTrue(r.regions.all { it.definition.value > 0.0 })
        assertEquals("Molto alta", r.separationGrade)
    }

    @Test fun nessunaDefinizioneDalBordoDelCorpo() {
        val s = TestSilhouette.build(background = 0.1f)
        val r = BodyAnalysis.analyze(CapturePose.FRONT, s.pose, s.mask, s.luma, 9, null)!!
        r.regions.forEach { assertEquals(it.region.name, 0.0, it.definition.value, 0.0) }
        assertEquals(0.0, r.separation.value, 0.0)
    }

    @Test fun diLatoSenzaProporzioniESimmetria() {
        val r = TestSilhouette.result(CapturePose.SIDE)
        assertNull(r.proportions)
        assertNull(r.symmetry)
        assertNotNull(TestSilhouette.result(CapturePose.BACK).symmetry)
    }

    @Test fun nullSenzaMisure() {
        val s = TestSilhouette.build()
        val pose = PoseLandmarks(s.pose.points - Landmark.LEFT_HIP, s.pose.visibility)
        assertNull(BodyAnalysis.analyze(CapturePose.FRONT, pose, s.mask, s.luma, 9, null))
    }

    @Test fun gradoSeparazione() {
        assertEquals("Bassa", BodyAnalysis.separationGrade(24.9))
        assertEquals("Media", BodyAnalysis.separationGrade(25.0))
        assertEquals("Alta", BodyAnalysis.separationGrade(50.0))
        assertEquals("Molto alta", BodyAnalysis.separationGrade(75.0))
    }

    @Test fun serializzazioneAndataERitorno() {
        val r = TestSilhouette.result()
        val json = Json.encodeToString(BodyAnalysisResult.serializer(), r)
        assertEquals(r, Json.decodeFromString(BodyAnalysisResult.serializer(), json))
    }
}
