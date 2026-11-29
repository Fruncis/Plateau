package com.plateau.app.domain.service

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.math.abs
import kotlin.math.atan2

/** Soglie della cattura e della qualità, da calibrare su foto reali. */
object PhotoThresholds {
    const val LUMA_MIN = 70.0
    const val LUMA_MAX = 190.0
    const val FRAMING_MIN = 0.70
    const val FRAMING_MAX = 0.95
    const val FRAMING_REFERENCE_TOLERANCE = 0.05
    const val MAX_ROLL_DEGREES = 3.0
    const val WEIGHT_LIGHT = 0.25
    const val WEIGHT_FRAMING = 0.25
    const val WEIGHT_LEVEL = 0.15
    const val WEIGHT_POSE = 0.35
    /** Con luce o inquadratura non OK il punteggio non supera questo valore (blocco rigido). */
    const val HARD_CAP = 0.5
    const val GHOST_ALPHA = 0.35f
    const val TIMER_SECONDS = 10
}

enum class LightingResult { OK, TOO_DARK, TOO_BRIGHT }

object LightingChecker {
    /** [meanLuma] media del piano Y su scala 0-255. */
    fun evaluate(meanLuma: Double): LightingResult = when {
        meanLuma < PhotoThresholds.LUMA_MIN -> LightingResult.TOO_DARK
        meanLuma > PhotoThresholds.LUMA_MAX -> LightingResult.TOO_BRIGHT
        else -> LightingResult.OK
    }
}

enum class FramingResult { OK, TOO_FAR, TOO_CLOSE }

object FramingChecker {
    /** [bodyHeightFraction]: altezza della sagoma / altezza dell'immagine. Con [reference] deve restare entro ±0,05. */
    fun evaluate(bodyHeightFraction: Double, reference: Double? = null): FramingResult {
        val (min, max) = if (reference == null) PhotoThresholds.FRAMING_MIN to PhotoThresholds.FRAMING_MAX
        else (reference - PhotoThresholds.FRAMING_REFERENCE_TOLERANCE) to (reference + PhotoThresholds.FRAMING_REFERENCE_TOLERANCE)
        return when {
            bodyHeightFraction < min - EPS -> FramingResult.TOO_FAR
            bodyHeightFraction > max + EPS -> FramingResult.TOO_CLOSE
            else -> FramingResult.OK
        }
    }

    private const val EPS = 1e-9
}

object TiltChecker {
    fun isLevel(rollDegrees: Double): Boolean = abs(rollDegrees) <= PhotoThresholds.MAX_ROLL_DEGREES
}

object TiltSensorMath {
    /** Rollio del telefono in verticale dal vettore gravità (accelerometro): 0 con il telefono dritto. */
    fun rollDegrees(gx: Double, gy: Double, gz: Double): Double = Math.toDegrees(atan2(gx, gy))
}

object CaptureTimer {
    /** Emette da [seconds] a 0, uno al secondo. */
    fun countdown(seconds: Int = PhotoThresholds.TIMER_SECONDS): Flow<Int> = flow {
        for (s in seconds downTo 0) {
            emit(s)
            if (s > 0) delay(1_000)
        }
    }
}

object PhotoQuality {
    const val COMPARISON_MIN_QUALITY = 0.6

    fun score(lighting: LightingResult, framing: FramingResult, isLevel: Boolean, poseConfidence: Double): Double {
        val raw = PhotoThresholds.WEIGHT_LIGHT * (if (lighting == LightingResult.OK) 1 else 0) +
            PhotoThresholds.WEIGHT_FRAMING * (if (framing == FramingResult.OK) 1 else 0) +
            PhotoThresholds.WEIGHT_LEVEL * (if (isLevel) 1 else 0) +
            PhotoThresholds.WEIGHT_POSE * poseConfidence.coerceIn(0.0, 1.0)
        return if (lighting != LightingResult.OK || framing != FramingResult.OK) minOf(raw, PhotoThresholds.HARD_CAP) else raw
    }
}
