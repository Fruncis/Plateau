package com.plateau.app.domain.body

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureQualityTest {

    private fun conditions(s: TestSilhouette.Scene, hour: Int = 9) = CaptureQuality.conditions(s.pose, s.mask, s.luma, hour)

    private fun status(checks: List<CaptureCheck>, id: String) = checks.first { it.id == id }.status

    @Test fun sagomaBenInquadrataTuttoOk() {
        val c = conditions(TestSilhouette.build())
        val checks = CaptureQuality.checks(c, null)
        listOf("light", "shadows", "exposure", "framing").forEach { assertEquals(it, CheckStatus.OK, status(checks, it)) }
        assertEquals(4, checks.size)
        assertTrue(c.headAndFeetInFrame)
        assertTrue(c.quality >= 0.9)
    }

    @Test fun etichetteEsatte() {
        val checks = CaptureQuality.checks(conditions(TestSilhouette.build()), conditions(TestSilhouette.build()))
        assertEquals(
            listOf(
                "light" to "Luce frontale e uniforme", "shadows" to "Niente ombre dure", "exposure" to "Esposizione",
                "framing" to "Corpo intero nell'inquadratura", "distance" to "Stessa distanza dell'ultima foto",
                "pose" to "Stessa posa", "time" to "Stesso orario",
            ),
            checks.map { it.id to it.label },
        )
        assertTrue(checks.all { it.status == CheckStatus.OK })
    }

    @Test fun metaCorpoScuraLuceFail() {
        val checks = CaptureQuality.checks(conditions(TestSilhouette.build(darkLeftHalf = true)), null)
        assertEquals(CheckStatus.FAIL, status(checks, "light"))
    }

    @Test fun corpoCheToccaIlBordo() {
        val c = conditions(TestSilhouette.build(dy = -40))
        assertFalse(c.headAndFeetInFrame)
        assertEquals(CheckStatus.FAIL, status(CaptureQuality.checks(c, null), "framing"))
        assertTrue(c.quality <= 0.30)
    }

    @Test fun orarioDiversoWarnEFail() {
        val ref = conditions(TestSilhouette.build(), hour = 9)
        assertEquals(CheckStatus.WARN, status(CaptureQuality.checks(conditions(TestSilhouette.build(), 12), ref), "time"))
        assertEquals(CheckStatus.FAIL, status(CaptureQuality.checks(conditions(TestSilhouette.build(), 14), ref), "time"))
        // differenza circolare: 23 e 1 distano 2 ore
        val late = conditions(TestSilhouette.build(), 23)
        assertEquals(CheckStatus.OK, status(CaptureQuality.checks(conditions(TestSilhouette.build(), 1), late), "time"))
    }

    @Test fun corrispondenzaCondizioni() {
        val ref = conditions(TestSilhouette.build())
        assertEquals(1.0, CaptureQuality.conditionMatch(ref, ref), 1e-9)
        val later = ref.copy(hourOfDay = ref.hourOfDay + 3)
        assertEquals((3 + 0.5) / 4, CaptureQuality.conditionMatch(later, ref), 1e-9)
    }

    @Test fun estensioneNasoTalloni() {
        val c = conditions(TestSilhouette.build())
        // naso a y 55, talloni a y 358, immagine alta 400
        assertEquals((358.0 - 55.0) / 400.0, c.landmarkSpanFraction, 1e-9)
        val s = TestSilhouette.build()
        val noHeels = PoseLandmarks(s.pose.points - Landmark.LEFT_HEEL - Landmark.RIGHT_HEEL, s.pose.visibility)
        assertEquals(0.0, CaptureQuality.landmarkSpanFraction(noHeels, 400), 0.0)
    }

    @Test fun distanzaDallEstensioneDeiLandmark() {
        val ref = conditions(TestSilhouette.build())
        // sagoma più alta (es. maschera dal vivo allargata) ma stessa estensione naso–talloni: stessa distanza
        val live = ref.copy(bodyHeightFraction = ref.bodyHeightFraction * 1.15)
        assertEquals(0.0, CaptureQuality.relativeDistance(live, ref), 1e-9)
        assertEquals(CheckStatus.OK, status(CaptureQuality.checks(live, ref), "distance"))
        assertEquals(1.0, CaptureQuality.conditionMatch(live, ref), 1e-9)
        // estensione diversa del 12%: distanza FAIL
        val farther = ref.copy(landmarkSpanFraction = ref.landmarkSpanFraction * 0.88)
        assertEquals(CheckStatus.FAIL, status(CaptureQuality.checks(farther, ref), "distance"))
        assertEquals((0.2 + 3) / 4, CaptureQuality.conditionMatch(farther, ref), 1e-9)
    }

    @Test fun distanzaRipiegaSullAltezzaDellaSagoma() {
        val cur = conditions(TestSilhouette.build())
        // riferimento salvato prima del nuovo campo: landmarkSpanFraction = 0
        val old = cur.copy(landmarkSpanFraction = 0.0, bodyHeightFraction = cur.bodyHeightFraction / 1.15)
        assertEquals(0.15, CaptureQuality.relativeDistance(cur, old), 1e-9)
        assertEquals(CheckStatus.FAIL, status(CaptureQuality.checks(cur, old), "distance"))
        assertEquals(0.75, CaptureQuality.conditionMatch(cur, old), 1e-9)
        val same = cur.copy(landmarkSpanFraction = 0.0)
        assertEquals(0.0, CaptureQuality.relativeDistance(cur, same), 1e-9)
    }

    @Test fun articoloElisoDavantiA8E11E80() {
        assertEquals("l'8%", CaptureQuality.withArticle("il", "l'", 0.08))
        assertEquals("sull'11%", CaptureQuality.withArticle("sul", "sull'", 0.11))
        (80..89).forEach { assertEquals("l'$it%", CaptureQuality.withArticle("il", "l'", it / 100.0)) }
        listOf(1, 7, 18, 79, 90, 100).forEach { assertEquals("il $it%", CaptureQuality.withArticle("il", "l'", it / 100.0)) }
        val base = conditions(TestSilhouette.build())
        val checks = CaptureQuality.checks(base.copy(shadowHardness = 0.08, bodyHeightFraction = 0.85), null)
        assertEquals("Bordi duri sull'8% del corpo", checks.first { it.id == "shadows" }.detail)
        assertEquals("Il corpo occupa l'85% dell'altezza", checks.first { it.id == "framing" }.detail)
        val plain = CaptureQuality.checks(base.copy(shadowHardness = 0.03, bodyHeightFraction = 0.75), null)
        assertEquals("Bordi duri sul 3% del corpo", plain.first { it.id == "shadows" }.detail)
        assertEquals("Il corpo occupa il 75% dell'altezza", plain.first { it.id == "framing" }.detail)
    }

    @Test fun affidabilita() {
        assertEquals(85, CaptureQuality.reliability(0.85, 1.0))
        assertEquals(5, CaptureQuality.reliability(0.85, 0.0))
        assertEquals(95, CaptureQuality.reliability(1.0, 1.0))
        for (b in 0..10) for (q in 0..10) for (m in 0..10) {
            val r = CaptureQuality.reliability(b / 10.0, q / 10.0, m / 10.0)
            assertTrue(r in 5..95)
        }
    }
}
