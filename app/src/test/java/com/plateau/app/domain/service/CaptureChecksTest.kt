package com.plateau.app.domain.service

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureChecksTest {
    @Test fun lighting_thresholds() {
        assertEquals(LightingResult.TOO_DARK, LightingChecker.evaluate(69.0))
        assertEquals(LightingResult.OK, LightingChecker.evaluate(70.0))
        assertEquals(LightingResult.OK, LightingChecker.evaluate(190.0))
        assertEquals(LightingResult.TOO_BRIGHT, LightingChecker.evaluate(191.0))
    }

    @Test fun framing_withoutReference() {
        assertEquals(FramingResult.TOO_FAR, FramingChecker.evaluate(0.69))
        assertEquals(FramingResult.OK, FramingChecker.evaluate(0.70))
        assertEquals(FramingResult.OK, FramingChecker.evaluate(0.95))
        assertEquals(FramingResult.TOO_CLOSE, FramingChecker.evaluate(0.96))
    }

    @Test fun framing_withReference_within005_isOk() {
        assertEquals(FramingResult.OK, FramingChecker.evaluate(0.85, 0.80))
        assertEquals(FramingResult.OK, FramingChecker.evaluate(0.75, 0.80))
        assertEquals(FramingResult.TOO_FAR, FramingChecker.evaluate(0.74, 0.80))
        assertEquals(FramingResult.TOO_CLOSE, FramingChecker.evaluate(0.86, 0.80))
    }

    @Test fun tilt_within3Degrees_isLevel() {
        assertTrue(TiltChecker.isLevel(3.0)); assertTrue(TiltChecker.isLevel(-2.5)); assertFalse(TiltChecker.isLevel(3.1))
    }

    @Test fun rollDegrees_fromGravity_flatPortrait_isZero() {
        assertEquals(0.0, TiltSensorMath.rollDegrees(0.0, 9.81, 0.0), 1e-9)
        assertEquals(45.0, TiltSensorMath.rollDegrees(9.81, 9.81, 0.0), 1e-9)
    }
}

class PhotoQualityTest {
    @Test fun score_allOkAndConfidence09_is0_965() =
        assertEquals(0.965, PhotoQuality.score(LightingResult.OK, FramingResult.OK, true, 0.9), 1e-9)

    @Test fun darkPhoto_scoreBelowThreshold() {
        val s = PhotoQuality.score(LightingResult.TOO_DARK, FramingResult.OK, true, 1.0)
        assertTrue(s <= 0.5); assertTrue(s < PhotoQuality.COMPARISON_MIN_QUALITY)
    }

    @Test fun badFraming_scoreBelowThreshold() =
        assertTrue(PhotoQuality.score(LightingResult.OK, FramingResult.TOO_FAR, true, 1.0) < PhotoQuality.COMPARISON_MIN_QUALITY)
}

@OptIn(ExperimentalCoroutinesApi::class)
class CaptureTimerTest {
    @Test fun countdown_emits10To0() = runTest {
        assertEquals((10 downTo 0).toList(), CaptureTimer.countdown(10).toList())
        assertEquals(10_000L, currentTime)
    }
}
