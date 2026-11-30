package com.plateau.app.domain.body

import com.plateau.app.domain.body.BodyConstants as C
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Qualità dello scatto, controlli dal vivo e affidabilità delle stime. */
object CaptureQuality {

    fun conditions(pose: PoseLandmarks, mask: BodyMask, luma: LumaImage, hourOfDay: Int): CaptureConditions {
        val top = MaskGeometry.bodyTop(mask)
        val bottom = MaskGeometry.bodyBottom(mask)
        val h = if (top == null || bottom == null) 0.0 else (bottom - top + 1).toDouble() / mask.height
        val margin = C.EDGE_MARGIN * mask.height
        val inFrame = top != null && bottom != null && top >= margin && (mask.height - 1 - bottom) >= margin
        val exposure = LumaStats.mean(luma, PixelRect(0, 0, luma.width - 1, luma.height - 1), mask).toDouble()
        val balance = LumaStats.leftRightBalance(luma, mask, centerX(pose, mask)).toDouble()
        val hardness = LumaStats.shadowHardness(luma, mask).toDouble()
        val visibility = Landmark.entries.map { (pose.visibility[it] ?: 0f).toDouble() }.average()
        val span = landmarkSpanFraction(pose, mask.height)

        val framingScore = if (inFrame) trapezoid(h, C.FRAMING_ZERO_LOW, C.FRAMING_OK_LOW, C.FRAMING_OK_HIGH, C.FRAMING_ZERO_HIGH) else 0.0
        var quality = C.WEIGHT_BALANCE * clamp01((balance - C.BALANCE_ZERO) / (C.BALANCE_FULL - C.BALANCE_ZERO)) +
            C.WEIGHT_SHADOWS * clamp01(1 - (hardness - C.SHADOW_FULL) / (C.SHADOW_ZERO - C.SHADOW_FULL)) +
            C.WEIGHT_EXPOSURE * trapezoid(exposure, C.EXPOSURE_ZERO_LOW, C.EXPOSURE_OK_LOW, C.EXPOSURE_OK_HIGH, C.EXPOSURE_ZERO_HIGH) +
            C.WEIGHT_FRAMING * framingScore +
            C.WEIGHT_VISIBILITY * visibility
        if (framingScore == 0.0) quality = min(quality, C.QUALITY_CAP_NO_FRAMING)

        return CaptureConditions(
            exposure = exposure, balance = balance, shadowHardness = hardness, bodyHeightFraction = h,
            visibility = visibility, headAndFeetInFrame = inFrame, poseAngles = BodyMeasurer.poseAngles(pose),
            hourOfDay = hourOfDay, quality = quality, landmarkSpanFraction = span,
        )
    }

    /** [reference]: condizioni dell'ultimo scatto della stessa posa, se esiste. */
    fun checks(current: CaptureConditions, reference: CaptureConditions?): List<CaptureCheck> {
        val c = current
        val checks = mutableListOf(
            check(
                "light", "Luce frontale e uniforme",
                grade(c.balance >= C.LIGHT_OK, c.balance >= C.LIGHT_WARN),
                "Equilibrio tra i due lati ${percent(c.balance)}",
            ),
            check(
                "shadows", "Niente ombre dure",
                grade(c.shadowHardness <= C.SHADOWS_OK, c.shadowHardness <= C.SHADOWS_WARN),
                "Bordi duri ${withArticle("sul", "sull'", c.shadowHardness)} del corpo",
            ),
            check(
                "exposure", "Esposizione",
                grade(c.exposure in C.EXPOSURE_OK_LOW..C.EXPOSURE_OK_HIGH, c.exposure in C.EXPOSURE_WARN_LOW..C.EXPOSURE_WARN_HIGH),
                "Luminosità del corpo ${percent(c.exposure)}",
            ),
            check(
                "framing", "Corpo intero nell'inquadratura",
                grade(
                    c.headAndFeetInFrame && c.bodyHeightFraction in C.FRAMING_OK_LOW..C.FRAMING_OK_HIGH,
                    c.headAndFeetInFrame && c.bodyHeightFraction in C.FRAMING_WARN_LOW..C.FRAMING_WARN_HIGH,
                ),
                if (c.headAndFeetInFrame) "Il corpo occupa ${withArticle("il", "l'", c.bodyHeightFraction)} dell'altezza" else "Testa o piedi fuori dall'inquadratura",
            ),
        )
        if (reference != null) {
            val dist = relativeDistance(c, reference)
            val angle = angleDifference(c, reference)
            val hours = hourDifference(c, reference)
            checks += check("distance", "Stessa distanza dell'ultima foto", grade(dist <= C.DISTANCE_OK, dist <= C.DISTANCE_WARN), "Differenza ${percent(dist)}")
            checks += check("pose", "Stessa posa", grade(angle <= C.POSE_OK_DEG, angle <= C.POSE_WARN_DEG), "Differenza media ${angle.roundToInt()}°")
            checks += check("time", "Stesso orario", grade(hours <= C.TIME_OK_HOURS, hours <= C.TIME_WARN_HOURS), if (hours == 1) "Differenza di 1 ora" else "Differenza di $hours ore")
        }
        return checks
    }

    /** 0..1: quanto le condizioni dei due scatti si somigliano. */
    fun conditionMatch(current: CaptureConditions, reference: CaptureConditions): Double = listOf(
        clamp01(1 - relativeDistance(current, reference) / C.MATCH_DISTANCE),
        clamp01(1 - angleDifference(current, reference) / C.MATCH_POSE_DEG),
        clamp01(1 - abs(current.exposure - reference.exposure) / C.MATCH_EXPOSURE),
        clamp01(1 - hourDifference(current, reference) / C.MATCH_HOURS),
    ).average()

    fun reliability(base: Double, quality: Double, match: Double = 1.0): Int =
        (100 * base * quality * match).roundToInt().coerceIn(C.RELIABILITY_MIN, C.RELIABILITY_MAX)

    internal fun clamp01(v: Double): Double = v.coerceIn(0.0, 1.0)

    /** 1 tra okLow e okHigh, lineare fino a 0 a zeroLow e zeroHigh. */
    private fun trapezoid(v: Double, zeroLow: Double, okLow: Double, okHigh: Double, zeroHigh: Double): Double = when {
        v < okLow -> clamp01((v - zeroLow) / (okLow - zeroLow))
        v > okHigh -> clamp01((zeroHigh - v) / (zeroHigh - okHigh))
        else -> 1.0
    }

    private fun centerX(pose: PoseLandmarks, mask: BodyMask): Int {
        val xs = listOf(Landmark.LEFT_SHOULDER, Landmark.RIGHT_SHOULDER, Landmark.LEFT_HIP, Landmark.RIGHT_HIP).mapNotNull { pose[it]?.x }
        return if (xs.isEmpty()) mask.width / 2 else xs.average().roundToInt()
    }

    /**
     * Differenza relativa di distanza: con l'estensione naso–talloni se ce l'hanno entrambi gli scatti
     * (stessa misura dal vivo e nella foto), altrimenti con l'altezza della sagoma (analisi salvate prima).
     */
    internal fun relativeDistance(c: CaptureConditions, ref: CaptureConditions): Double {
        val useSpan = c.landmarkSpanFraction > 0 && ref.landmarkSpanFraction > 0
        val cur = if (useSpan) c.landmarkSpanFraction else c.bodyHeightFraction
        val old = if (useSpan) ref.landmarkSpanFraction else ref.bodyHeightFraction
        return if (old <= 0) 1.0 else abs(cur - old) / old
    }

    /** (y media dei talloni − y del naso) / altezza immagine; 0 se mancano i landmark o l'estensione non è positiva. */
    internal fun landmarkSpanFraction(pose: PoseLandmarks, imageHeight: Int): Double {
        val nose = pose[Landmark.NOSE] ?: return 0.0
        val heels = listOfNotNull(pose[Landmark.LEFT_HEEL], pose[Landmark.RIGHT_HEEL])
        if (heels.isEmpty() || imageHeight <= 0) return 0.0
        val span = heels.map { it.y.toDouble() }.average() - nose.y
        return if (span > 0) span / imageHeight else 0.0
    }

    private fun angleDifference(c: CaptureConditions, ref: CaptureConditions): Double =
        c.poseAngles.zip(ref.poseAngles) { a, b -> abs(a - b) }.takeIf { it.isNotEmpty() }?.average() ?: 0.0

    private fun hourDifference(c: CaptureConditions, ref: CaptureConditions): Int {
        val d = Math.floorMod(c.hourOfDay - ref.hourOfDay, 24)
        return min(d, 24 - d)
    }

    private fun grade(ok: Boolean, warn: Boolean) = when {
        ok -> CheckStatus.OK
        warn -> CheckStatus.WARN
        else -> CheckStatus.FAIL
    }

    private fun check(id: String, label: String, status: CheckStatus, detail: String) = CaptureCheck(id, label, status, detail)

    private fun percent(v: Double) = "${(v * 100).roundToInt()}%"

    /** "il 7%" / "l'8%": l'articolo si elide davanti a 8, 11 e 80–89 (otto, undici, ottanta…). */
    internal fun withArticle(article: String, elided: String, v: Double): String {
        val n = (v * 100).roundToInt()
        return if (n == 8 || n == 11 || n in 80..89) "$elided$n%" else "$article $n%"
    }
}
