package com.plateau.app.domain.body

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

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
        assertEquals(45, abs.development!!.reliability)
        assertEquals(60, r.regions.first { it.region == BodyRegion.SHOULDERS }.development!!.reliability)
        assertTrue(r.regions.all { it.development != null })
        assertEquals(BodyAnalysisResult.MODEL_VERSION, r.modelVersion)
        assertTrue(r.overallReliability in 5..95)
    }

    private fun checker(block: Int): LumaImage {
        val w = TestSilhouette.W
        return LumaImage(w, TestSilhouette.H, FloatArray(w * TestSilhouette.H) { i -> if ((i % w / block + i / w / block) % 2 == 0) 0.2f else 0.8f })
    }

    @Test fun lumaConTramaDaDefinizione() {
        // trama marcata a scala dei muscoli (blocchi di 6 px su un torso di 115)
        val s = TestSilhouette.build()
        val r = BodyAnalysis.analyze(CapturePose.FRONT, s.pose, s.mask, checker(6), 9, null)!!
        assertTrue(r.regions.all { it.definition.value > 0.0 })
        assertEquals("Molto alta", r.separationGrade)
    }

    @Test fun ilRumoreDeiPixelNonEDefinizione() {
        // scacchiera a pixel singoli = rumore del sensore: nessuna definizione
        val s = TestSilhouette.build()
        val r = BodyAnalysis.analyze(CapturePose.FRONT, s.pose, s.mask, checker(1), 9, null)!!
        assertEquals(0.0, r.separation.value, 1.0)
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

    @Test fun diLatoSviluppoInLarghezzaNonMisurato() {
        val r = TestSilhouette.result(CapturePose.SIDE)
        listOf(BodyRegion.SHOULDERS, BodyRegion.CHEST, BodyRegion.ARMS, BodyRegion.LEGS).forEach {
            assertNull(it.name, r.regions.first { reg -> reg.region == it }.development)
        }
        // l'addome dipende dalla definizione: resta misurato, e la definizione c'è per tutte le regioni
        assertNotNull(r.regions.first { it.region == BodyRegion.ABS }.development)
        assertEquals(BodyRegion.entries.toList(), r.regions.map { it.region })
    }

    @Test fun affidabilitaComplessivaIgnoraINonMisurati() {
        val r = TestSilhouette.result(CapturePose.SIDE)
        val present = r.regions.flatMap { listOfNotNull(it.development?.reliability, it.definition.reliability) } +
            r.separation.reliability
        assertEquals(present.average().roundToInt(), r.overallReliability)
        // con i nulli contati come 5 la media sarebbe più bassa
        val withPlaceholders = present + List(4) { 5 }
        assertTrue(r.overallReliability > withPlaceholders.average().roundToInt())
    }

    @Test fun gambeCheSiToccanoSviluppoNonMisurato() {
        val s = TestSilhouette.build(joinLegs = true)
        val r = BodyAnalysis.analyze(CapturePose.FRONT, s.pose, s.mask, s.luma, 9, null)!!
        assertNull(r.regions.first { it.region == BodyRegion.LEGS }.development)
        assertNotNull(r.regions.first { it.region == BodyRegion.ARMS }.development)
        assertFalse("Cosce" in r.symmetry!!.items)
        assertFalse("Polpacci" in r.symmetry!!.items)
        assertTrue("Braccia" in r.symmetry!!.items)
    }

    @Test fun jsonVecchioSenzaCampiNuoviSiLegge() {
        val r = TestSilhouette.result()
        val json = Json { ignoreUnknownKeys = true }
        val old = json.encodeToString(BodyAnalysisResult.serializer(), r).replace(Regex(""",\s*"landmarkSpanFraction":[^,}]+"""), "")
        assertFalse(old.contains("landmarkSpanFraction"))
        val decoded = json.decodeFromString(BodyAnalysisResult.serializer(), old)
        assertEquals(0.0, decoded.conditions.landmarkSpanFraction, 0.0)
        assertEquals(r.regions, decoded.regions)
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
