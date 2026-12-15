package com.plateau.app.ui.photo

import com.plateau.app.data.local.entity.BodyPhoto
import com.plateau.app.data.repository.PhotoReport
import com.plateau.app.domain.body.BodyAnalysisResult
import com.plateau.app.domain.body.BodyComparison
import com.plateau.app.domain.body.BodyComposition
import com.plateau.app.domain.body.BodyProfile
import com.plateau.app.domain.body.CapturePose
import com.plateau.app.domain.body.Measurements
import com.plateau.app.domain.body.TestSilhouette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PhotoReportStateTest {

    private val day = 24L * 60 * 60 * 1000
    private val front = TestSilhouette.result(CapturePose.FRONT)
    private val side = TestSilhouette.result(CapturePose.SIDE)
    private val back = TestSilhouette.result(CapturePose.BACK)
    private val profile = BodyProfile(heightCm = 180.0, weightKg = 80.0, birthYear = 1995, sexMale = true)

    private fun report(id: String, pose: CapturePose, date: Long, result: BodyAnalysisResult?) = PhotoReport(
        BodyPhoto(id, date, pose.name.lowercase(), "/nessun/file/$id.jpg", 0.8, "BULK"),
        result,
    )

    private fun measurements(height: Double, waist: Double) = Measurements(
        bodyHeightPx = height, shoulderWidthPx = 1.0, chestWidthPx = 1.0, waistWidthPx = waist, hipWidthPx = 1.0,
        armWidthsPx = emptyList(), thighWidthsPx = emptyList(), calfWidthsPx = emptyList(),
    )

    @Test fun ultimaEPrecedenteSoloDellaPosaEConRisultato() {
        val reports = listOf(
            report("f3", CapturePose.FRONT, 30 * day, null), // analisi non riuscita: resta nello storico
            report("b1", CapturePose.BACK, 25 * day, back),
            report("f2", CapturePose.FRONT, 20 * day, front),
            report("f1", CapturePose.FRONT, 10 * day, front),
        )
        val s = buildPhotoUiState(reports, null, CapturePose.FRONT, 2026)
        assertFalse(s.loading)
        assertEquals("f2", s.latest?.photo?.id)
        assertEquals("f1", s.previous?.photo?.id)
        assertEquals(listOf("f3", "f2", "f1"), s.history.map { it.photo.id })
        assertEquals(BodyComparison.compare(front, front), s.comparison)
    }

    @Test fun ordinaPerDataAncheSeLaListaNonLoE() {
        val reports = listOf(
            report("f1", CapturePose.FRONT, 10 * day, front),
            report("f2", CapturePose.FRONT, 20 * day, front),
        )
        val s = buildPhotoUiState(reports, null, CapturePose.FRONT, 2026)
        assertEquals("f2", s.latest?.photo?.id)
        assertEquals(listOf("f2", "f1"), s.history.map { it.photo.id })
    }

    @Test fun unaSolaFotoNienteConfronto() {
        val s = buildPhotoUiState(listOf(report("b1", CapturePose.BACK, day, back)), null, CapturePose.BACK, 2026)
        assertEquals("b1", s.latest?.photo?.id)
        assertNull(s.previous)
        assertNull(s.comparison)
    }

    @Test fun posaSenzaFoto() {
        val s = buildPhotoUiState(listOf(report("f1", CapturePose.FRONT, day, front)), profile, CapturePose.SIDE, 2026)
        assertNull(s.latest)
        assertEquals(emptyList<PhotoReport>(), s.history)
        assertEquals(CapturePose.SIDE, s.selectedPose)
    }

    @Test fun profonditàDellaVitaScalataAllaFotoFrontale() {
        val f = measurements(height = 2000.0, waist = 300.0)
        val l = measurements(height = 1000.0, waist = 120.0)
        assertEquals(240.0, sideWaistDepthPx(f, l)!!, 1e-9)
    }

    @Test fun profonditàNonMisurabile() {
        assertNull(sideWaistDepthPx(measurements(2000.0, 300.0), measurements(0.0, 120.0)))
        assertNull(sideWaistDepthPx(measurements(2000.0, 300.0), measurements(1000.0, 0.0)))
        assertNull(sideWaistDepthPx(measurements(0.0, 300.0), measurements(1000.0, 120.0)))
    }

    @Test fun fotoDiLatoEntro14Giorni() {
        val f = report("f", CapturePose.FRONT, 100 * day, front)
        val far = report("far", CapturePose.SIDE, 85 * day, side) // 15 giorni prima
        val near = report("near", CapturePose.SIDE, 90 * day, side) // 10 giorni prima
        val after = report("after", CapturePose.SIDE, 114 * day, side) // 14 giorni dopo: ancora valida
        val failed = report("ko", CapturePose.SIDE, 100 * day, null)
        assertEquals("near", sidePhotoFor(f, listOf(after, failed, far, near))?.photo?.id)
        assertEquals("after", sidePhotoFor(f, listOf(after, far))?.photo?.id)
        assertNull(sidePhotoFor(f, listOf(far, failed)))
    }

    @Test fun composizioneDallaFrontalePiuRecenteConLato() {
        val f = report("f", CapturePose.FRONT, 100 * day, front)
        val l = report("l", CapturePose.SIDE, 95 * day, side)
        val s = buildPhotoUiState(listOf(f, l), profile, CapturePose.BACK, 2026)
        val expected = BodyComposition.estimate(
            front.measurements, profile, front.conditions.quality,
            sideWaistDepthPx = sideWaistDepthPx(front.measurements, side.measurements), currentYear = 2026,
        )
        assertEquals(expected, s.composition)
        assertSame(profile, s.profile)
    }

    @Test fun composizioneSenzaLatoRecente() {
        val f = report("f", CapturePose.FRONT, 100 * day, front)
        val l = report("l", CapturePose.SIDE, 60 * day, side)
        val s = buildPhotoUiState(listOf(f, l), profile, CapturePose.FRONT, 2026)
        assertEquals(BodyComposition.estimate(front.measurements, profile, front.conditions.quality, null, 2026), s.composition)
    }

    @Test fun senzaProfiloOFrontaleNienteComposizione() {
        val f = report("f", CapturePose.FRONT, day, front)
        assertNull(buildPhotoUiState(listOf(f), null, CapturePose.FRONT, 2026).composition)
        assertNull(buildPhotoUiState(listOf(report("b", CapturePose.BACK, day, back)), profile, CapturePose.BACK, 2026).composition)
    }
}
