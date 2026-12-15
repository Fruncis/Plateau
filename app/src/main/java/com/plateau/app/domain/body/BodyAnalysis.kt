package com.plateau.app.domain.body

import com.plateau.app.domain.body.BodyConstants as C
import kotlin.math.roundToInt

/** Analisi completa di uno scatto: regioni, separazione, proporzioni, simmetria e qualità. */
object BodyAnalysis {

    /** [reference]: condizioni dell'ultimo scatto della stessa posa, se esiste. Null se le misure mancano. */
    fun analyze(
        pose: CapturePose, landmarks: PoseLandmarks, mask: BodyMask, luma: LumaImage, hourOfDay: Int,
        reference: CaptureConditions?,
    ): BodyAnalysisResult? {
        val m = BodyMeasurer.measure(landmarks, mask) ?: return null
        val f = BodyMeasurer.frame(landmarks, mask) ?: return null
        val conditions = CaptureQuality.conditions(landmarks, mask, luma, hourOfDay)
        val q = conditions.quality
        fun estimate(value: Double?, base: Double) =
            if (value == null) Estimate(0.0, C.RELIABILITY_MIN) else Estimate(value, CaptureQuality.reliability(base, q))

        val definitions = definitions(landmarks, mask, luma, f)
        // Di lato le larghezze sono profondità: lo sviluppo in larghezza non ha senso e resta non misurato.
        val widthDevelopment = if (pose == CapturePose.SIDE) emptyMap() else development(m)
        val development = widthDevelopment + (BodyRegion.ABS to definitions.getValue(BodyRegion.ABS))
        val regions = BodyRegion.entries.map { r ->
            val base = if (r == BodyRegion.ABS) C.BASE_DEFINITION else C.BASE_DEVELOPMENT
            RegionEstimate(
                region = r,
                development = development[r]?.let { Estimate(it, CaptureQuality.reliability(base, q)) },
                definition = estimate(definitions[r], C.BASE_DEFINITION),
            )
        }
        val separationValue = definitions.values.average()
        val separation = estimate(separationValue, C.BASE_SEPARATION)

        val frontOrBack = pose != CapturePose.SIDE
        val proportions = if (frontOrBack) {
            Proportions(
                shoulderToWaist = estimate(ratio(m.shoulderWidthPx, m.waistWidthPx), C.BASE_PROPORTIONS),
                chestToWaist = estimate(ratio(m.chestWidthPx, m.waistWidthPx), C.BASE_PROPORTIONS),
                waistToHip = estimate(ratio(m.waistWidthPx, m.hipWidthPx), C.BASE_PROPORTIONS),
                upperToLower = estimate(ratio(f.yHip - f.top, f.bottom - f.yHip), C.BASE_PROPORTIONS),
            )
        } else null
        val symmetry = if (frontOrBack) {
            val items = BodyMeasurer.symmetryItems(landmarks, mask, m, f)
            Symmetry(estimate(items.values.takeIf { it.isNotEmpty() }?.average(), C.BASE_SYMMETRY), items)
        } else null

        val reliabilities = regions.flatMap { listOfNotNull(it.development?.reliability, it.definition.reliability) } +
            separation.reliability +
            listOfNotNull(proportions).flatMap { p -> listOf(p.shoulderToWaist, p.chestToWaist, p.waistToHip, p.upperToLower).map { it.reliability } } +
            listOfNotNull(symmetry?.overall?.reliability)

        return BodyAnalysisResult(
            pose = pose,
            regions = regions,
            separation = separation,
            separationGrade = separationGrade(separationValue),
            proportions = proportions,
            symmetry = symmetry,
            measurements = m,
            conditions = conditions,
            checks = CaptureQuality.checks(conditions, reference),
            overallReliability = reliabilities.average().roundToInt(),
        )
    }

    /** Sviluppo 0..100 delle regioni misurabili in larghezza (l'addome dipende dalla definizione); null se manca il dato. */
    internal fun development(m: Measurements): Map<BodyRegion, Double?> = mapOf(
        BodyRegion.SHOULDERS to score(ratio(m.shoulderWidthPx, m.waistWidthPx), C.SHOULDER_DEV_LOW, C.SHOULDER_DEV_HIGH),
        BodyRegion.CHEST to score(ratio(m.chestWidthPx, m.waistWidthPx), C.CHEST_DEV_LOW, C.CHEST_DEV_HIGH),
        BodyRegion.ARMS to score(m.armWidthsPx.averageOrNull()?.let { ratio(it, m.shoulderWidthPx) }, C.ARM_DEV_LOW, C.ARM_DEV_HIGH),
        BodyRegion.LEGS to score(m.thighWidthsPx.averageOrNull()?.let { ratio(it, m.hipWidthPx) }, C.LEG_DEV_LOW, C.LEG_DEV_HIGH),
    )

    internal fun separationGrade(v: Double): String = when {
        v < C.SEPARATION_MEDIUM -> "Bassa"
        v < C.SEPARATION_HIGH -> "Media"
        v < C.SEPARATION_VERY_HIGH -> "Alta"
        else -> "Molto alta"
    }

    /** Definizione 0..100 per ciascuna delle 5 regioni, dalla nitidezza della luma nei rettangoli. */
    private fun definitions(pose: PoseLandmarks, mask: BodyMask, luma: LumaImage, f: BodyMeasurer.Frame): Map<BodyRegion, Double> {
        val t = f.t
        fun boxes(points: List<Point>, side: Double) = points.map { square(it.x.toDouble(), it.y.toDouble(), side * t) }
        val shoulders = listOfNotNull(pose[Landmark.LEFT_SHOULDER], pose[Landmark.RIGHT_SHOULDER])
        val xs = shoulders.map { it.x.toDouble() }
        val chest = PixelRect(
            xs.min().roundToInt(), (f.yShoulder + C.CHEST_BOX_TOP * t).roundToInt(),
            xs.max().roundToInt(), (f.yShoulder + C.CHEST_BOX_BOTTOM * t).roundToInt(),
        )
        val absRect = BodyMeasurer.torsoRun(pose, mask, f.waistRow, f.centerX, f.t)?.let { run ->
            val margin = (1 - C.ABS_BOX_WIDTH) / 2 * (run.last - run.first + 1)
            PixelRect(
                (run.first + margin).roundToInt(), (f.yShoulder + C.ABS_BOX_TOP * t).roundToInt(),
                (run.last - margin).roundToInt(), (f.yHip - C.ABS_BOX_BOTTOM * t).roundToInt(),
            )
        }
        val rects = mapOf(
            BodyRegion.SHOULDERS to boxes(shoulders.map { shoulderBoxCenter(it, f) }, C.SHOULDER_BOX),
            BodyRegion.CHEST to listOf(chest),
            BodyRegion.ARMS to boxes(BodyMeasurer.armPoints(pose), C.ARM_BOX),
            BodyRegion.ABS to listOfNotNull(absRect),
            BodyRegion.LEGS to boxes(BodyMeasurer.thighPoints(pose, f), C.LEG_BOX),
        )
        return BodyRegion.entries.associateWith { r ->
            rects.getValue(r).map { definition(luma, mask, it, t) }.averageOrNull() ?: 0.0
        }
    }

    /** Il landmark della spalla sta sul bordo: il riquadro va verso il centro e un po' più in basso. */
    private fun shoulderBoxCenter(p: Point, f: BodyMeasurer.Frame): Point {
        val inward = Math.signum(f.centerX - p.x.toDouble()) * C.SHOULDER_BOX_INWARD * f.t
        return Point((p.x + inward).toFloat(), (p.y + C.SHOULDER_BOX_DOWN * f.t).toFloat())
    }

    /** Trama alla scala del corpo (celle di t / TEXTURE_TORSO_CELLS): non cambia con la distanza né col rumore dei pixel. */
    internal fun definition(luma: LumaImage, mask: BodyMask, rect: PixelRect, t: Double): Double {
        val cell = (t / C.TEXTURE_TORSO_CELLS).roundToInt().coerceAtLeast(1)
        val lap = LumaStats.laplacianVariance(luma, rect, mask, cell).toDouble()
        val mean = LumaStats.mean(luma, rect, mask).toDouble()
        val texture = lap / (mean * mean + C.DEFINITION_EPS)
        return score(texture, C.DEFINITION_LOW, C.DEFINITION_HIGH) ?: 0.0
    }

    private fun square(cx: Double, cy: Double, side: Double): PixelRect {
        val h = side / 2
        return PixelRect((cx - h).roundToInt(), (cy - h).roundToInt(), (cx + h).roundToInt(), (cy + h).roundToInt())
    }

    private fun score(r: Double?, low: Double, high: Double): Double? =
        r?.let { CaptureQuality.clamp01((it - low) / (high - low)) * 100 }

    private fun ratio(a: Double, b: Double): Double? = if (b > 0) a / b else null

    private fun List<Double>.averageOrNull(): Double? = if (isEmpty()) null else average()
}
