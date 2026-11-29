package com.plateau.app.domain.service

import com.plateau.app.domain.model.Pose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Figura sintetica in posa ad "A" su una griglia 200 × 400, scalabile. */
object SyntheticFigure {
    fun analysis(scale: Double = 1.0, shoulderHalfWidth: Int = 50, drop: Set<Landmark> = emptySet(), torsoZero: Boolean = false): BodyAnalysis.Success {
        fun s(v: Int) = (v * scale).toInt()
        val w = s(200); val h = s(400)
        val rects = listOf(
            intArrayOf(s(100 - shoulderHalfWidth), s(55), s(100 + shoulderHalfWidth), s(75)), // spalle
            intArrayOf(s(70), s(55), s(130), s(222)),   // busto
            intArrayOf(s(38), s(80), s(56), s(180)),    // braccio sinistro (staccato)
            intArrayOf(s(144), s(80), s(162), s(180)),  // braccio destro
            intArrayOf(s(72), s(220), s(97), s(392)),   // gamba sinistra
            intArrayOf(s(103), s(220), s(128), s(392))  // gamba destra
        )
        val mask = rectMask(w, h, *rects.toTypedArray())
        fun p(x: Int, y: Int) = Point((x * scale).toFloat(), (y * scale).toFloat())
        val hipY = if (torsoZero) 60 else 220
        val lm = mapOf(
            Landmark.LEFT_SHOULDER to p(48, 60), Landmark.RIGHT_SHOULDER to p(152, 60),
            Landmark.LEFT_ELBOW to p(47, 150), Landmark.RIGHT_ELBOW to p(153, 150),
            Landmark.LEFT_HIP to p(48 + 37, hipY), Landmark.RIGHT_HIP to p(152 - 37, hipY),
            Landmark.LEFT_KNEE to p(85, 300), Landmark.RIGHT_KNEE to p(115, 300),
            Landmark.LEFT_ANKLE to p(85, 385), Landmark.RIGHT_ANKLE to p(115, 385)
        ).filterKeys { it !in drop }
        return BodyAnalysis.Success(lm, mask, 0.9, BlobCounter.heightFraction(mask))
    }
}

class RegionMetricsCalculatorTest {
    private fun compute(a: BodyAnalysis.Success, pose: Pose = Pose.FRONT) = RegionMetricsCalculator.compute(a, pose)

    @Test fun allSixRegions_onFrontPose() = assertEquals(Region.entries.toSet(), compute(SyntheticFigure.analysis()).keys)

    @Test fun scaleInvariance() {
        val base = compute(SyntheticFigure.analysis(1.0))
        val near = compute(SyntheticFigure.analysis(1.3))
        base.forEach { (r, m) -> assertEquals("$r", m.widthRatio, near.getValue(r).widthRatio, m.widthRatio * 0.01 + 0.01) }
    }

    @Test fun widerShoulders5Percent_raisesShouldersRatioBy5Percent() {
        val a = compute(SyntheticFigure.analysis(shoulderHalfWidth = 50)).getValue(Region.SHOULDERS).widthRatio
        val b = compute(SyntheticFigure.analysis(shoulderHalfWidth = 52)).getValue(Region.SHOULDERS).widthRatio
        val change = (b / a - 1) * 100
        assertTrue("change $change", change in 3.0..5.0 + 1.0)
    }

    @Test fun missingLandmark_omitsRegion_notNaN() {
        val m = compute(SyntheticFigure.analysis(drop = setOf(Landmark.LEFT_ANKLE, Landmark.RIGHT_ANKLE)))
        assertFalse(Region.CALVES in m)
        assertTrue(m.values.none { it.widthRatio.isNaN() })
    }

    @Test fun zeroTorsoLength_returnsEmptyMap() = assertTrue(compute(SyntheticFigure.analysis(torsoZero = true)).isEmpty())

    @Test fun sideAndBackPoses_returnEmptyMap() {
        assertTrue(compute(SyntheticFigure.analysis(), Pose.SIDE).isEmpty())
        assertTrue(compute(SyntheticFigure.analysis(), Pose.BACK).isEmpty())
    }
}
