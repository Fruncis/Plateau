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
