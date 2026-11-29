package com.plateau.app.domain.body

import com.plateau.app.domain.body.BodyConstants as C
import kotlin.math.PI
import kotlin.math.sqrt

/** Stima di grasso corporeo e FFMI dal profilo e, se misurabile, dalla vita nella foto. */
object BodyComposition {

    /** [sideWaistDepthPx]: profondità della vita da una foto di lato, già nella scala in pixel di [m]. */
    fun estimate(
        m: Measurements, profile: BodyProfile, quality: Double, sideWaistDepthPx: Double? = null, currentYear: Int,
    ): Composition {
        val heightM = profile.heightCm / 100
        val bmi = profile.weightKg / (heightM * heightM)
        val age = currentYear - profile.birthYear
        val deurenberg = C.DEURENBERG_BMI * bmi + C.DEURENBERG_AGE * age -
            (if (profile.sexMale) C.DEURENBERG_MALE else 0.0) - C.DEURENBERG_CONST

        val rfm = rfm(m, profile, sideWaistDepthPx)
        val combined = rfm != null
        val raw = if (rfm != null) (deurenberg + rfm) / 2 else deurenberg
        val range = if (combined) C.FAT_RANGE_COMBINED else C.FAT_RANGE_DEURENBERG
        val base = if (combined) C.BASE_FAT_COMBINED else C.BASE_FAT_DEURENBERG
        fun fat(v: Double) = v.coerceIn(C.FAT_MIN, C.FAT_MAX)
        val bf = fat(raw)
        val bfLow = fat(raw - range)
        val bfHigh = fat(raw + range)

        fun ffmi(fatPercent: Double) = profile.weightKg * (1 - fatPercent / 100) / (heightM * heightM)
        val norm = C.FFMI_NORM_FACTOR * (C.FFMI_NORM_HEIGHT_M - heightM)
        val ffmiRel = CaptureQuality.reliability(base - C.BASE_FFMI_OFFSET, quality)
        // più grasso → meno massa magra: gli estremi si invertono
        val ffmi = Estimate(ffmi(bf), ffmiRel, ffmi(bfHigh), ffmi(bfLow))
        return Composition(
            bodyFatPercent = Estimate(bf, CaptureQuality.reliability(base, quality), bfLow, bfHigh),
            ffmi = ffmi,
            normalizedFfmi = Estimate(ffmi.value + norm, ffmiRel, ffmi.low!! + norm, ffmi.high!! + norm),
            method = if (combined) "Deurenberg + RFM dalla foto" else "Deurenberg (BMI, età, sesso)",
        )
    }

    /** RFM dalla circonferenza della vita (ellisse di Ramanujan); null se la vita non è misurabile. */
    private fun rfm(m: Measurements, profile: BodyProfile, sideWaistDepthPx: Double?): Double? {
        if (m.waistWidthPx <= 0 || m.bodyHeightPx <= 0) return null
        val scale = profile.heightCm / m.bodyHeightPx
        val width = m.waistWidthPx * scale
        val depth = sideWaistDepthPx?.takeIf { it > 0 }?.let { it * scale } ?: (C.WAIST_DEPTH_RATIO * width)
        val a = width / 2
        val b = depth / 2
        val circ = PI * (3 * (a + b) - sqrt((3 * a + b) * (a + 3 * b)))
        return C.RFM_BASE - C.RFM_FACTOR * (profile.heightCm / circ) + (if (profile.sexMale) 0.0 else C.RFM_FEMALE)
    }
}
