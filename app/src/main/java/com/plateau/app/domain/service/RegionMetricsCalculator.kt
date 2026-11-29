package com.plateau.app.domain.service

import com.plateau.app.domain.model.Pose
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class Region(val label: String) {
    SHOULDERS("Spalle"), CHEST("Petto"), ARMS("Braccia"), WAIST("Vita"), THIGHS("Cosce"), CALVES("Polpacci")
}

/** Riquadro in frazioni dell'immagine (0..1). */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** Larghezza della silhouette alla riga della regione ÷ lunghezza del busto: indipendente dalla distanza dalla fotocamera. */
data class RegionMeasure(val widthRatio: Double)

/**
 * Misure per regione dalla posa frontale (v1: laterale e dorsale non producono metriche).
 * Le braccia richiedono la posa ad "A" (braccia leggermente staccate dal busto).
 */
object RegionMetricsCalculator {
    private const val CHEST_AT = 0.25
    private const val WAIST_AT = 0.80
    private const val SEARCH_FRACTION = 0.05

    fun compute(analysis: BodyAnalysis.Success, pose: Pose): Map<Region, RegionMeasure> {
        if (pose != Pose.FRONT) return emptyMap()
        val lm = analysis.landmarks
        val ls = lm[Landmark.LEFT_SHOULDER] ?: return emptyMap()
        val rs = lm[Landmark.RIGHT_SHOULDER] ?: return emptyMap()
        val lh = lm[Landmark.LEFT_HIP] ?: return emptyMap()
        val rh = lm[Landmark.RIGHT_HIP] ?: return emptyMap()
        val shoulders = mid(ls, rs)
        val hips = mid(lh, rh)
        val torso = hypot((hips.x - shoulders.x).toDouble(), (hips.y - shoulders.y).toDouble())
        if (torso < 1.0) return emptyMap()
        val mask = analysis.mask
        val result = linkedMapOf<Region, RegionMeasure>()
        fun put(region: Region, width: Int?) { if (width != null && width > 0) result[region] = RegionMeasure(width / torso) }

        put(Region.SHOULDERS, runWidth(mask, shoulders.x, shoulders.y))
        put(Region.CHEST, runWidth(mask, lerp(shoulders, hips, CHEST_AT).x, lerp(shoulders, hips, CHEST_AT).y))
        put(Region.WAIST, runWidth(mask, lerp(shoulders, hips, WAIST_AT).x, lerp(shoulders, hips, WAIST_AT).y))
        put(Region.ARMS, pair(mask, ls, lm[Landmark.LEFT_ELBOW], rs, lm[Landmark.RIGHT_ELBOW]))
        put(Region.THIGHS, pair(mask, lh, lm[Landmark.LEFT_KNEE], rh, lm[Landmark.RIGHT_KNEE]))
        put(Region.CALVES, pair(mask, lm[Landmark.LEFT_KNEE], lm[Landmark.LEFT_ANKLE], lm[Landmark.RIGHT_KNEE], lm[Landmark.RIGHT_ANKLE]))
        return result
    }

    /**
     * Riquadri delle regioni per l'overlay, in frazioni dell'immagine (0..1): larghezza del tratto di maschera
     * alla riga della regione, altezza fissa del 6% dell'immagine.
     */
    fun boxes(analysis: BodyAnalysis.Success, pose: Pose): Map<Region, Box> {
        if (pose != Pose.FRONT) return emptyMap()
        val lm = analysis.landmarks
        val ls = lm[Landmark.LEFT_SHOULDER] ?: return emptyMap()
        val rs = lm[Landmark.RIGHT_SHOULDER] ?: return emptyMap()
        val lh = lm[Landmark.LEFT_HIP] ?: return emptyMap()
        val rh = lm[Landmark.RIGHT_HIP] ?: return emptyMap()
        val shoulders = mid(ls, rs)
        val hips = mid(lh, rh)
        val points = mapOf(
            Region.SHOULDERS to shoulders,
            Region.CHEST to lerp(shoulders, hips, CHEST_AT),
            Region.WAIST to lerp(shoulders, hips, WAIST_AT),
            Region.ARMS to lm[Landmark.LEFT_ELBOW]?.let { mid(ls, it) },
            Region.THIGHS to lm[Landmark.LEFT_KNEE]?.let { mid(lh, it) },
            Region.CALVES to lm[Landmark.LEFT_KNEE]?.let { k -> lm[Landmark.LEFT_ANKLE]?.let { mid(k, it) } }
        )
        val mask = analysis.mask
        return points.mapNotNull { (region, p) ->
            p ?: return@mapNotNull null
            val run = runRange(mask, p.x, p.y) ?: return@mapNotNull null
            val half = 0.03f
            region to Box(
                run.first.toFloat() / mask.width, (p.y / mask.height - half).coerceAtLeast(0f),
                (run.last + 1).toFloat() / mask.width, (p.y / mask.height + half).coerceAtMost(1f)
            )
        }.toMap()
    }

    private fun runRange(mask: BooleanMask, x: Float, y: Float): IntRange? {
        val row = y.roundToInt()
        if (row !in 0 until mask.height) return null
        val px = x.roundToInt().coerceIn(0, mask.width - 1)
        if (!mask[px, row]) return null
        var a = px; var b = px
        while (a > 0 && mask[a - 1, row]) a--
        while (b < mask.width - 1 && mask[b + 1, row]) b++
        return a..b
    }

    /** Media delle larghezze ai punti medi dei due segmenti (sinistro e destro); un solo lato se l'altro manca. */
    private fun pair(mask: BooleanMask, a1: Point?, b1: Point?, a2: Point?, b2: Point?): Int? {
        val widths = listOfNotNull(
            if (a1 != null && b1 != null) mid(a1, b1).let { runWidth(mask, it.x, it.y) } else null,
            if (a2 != null && b2 != null) mid(a2, b2).let { runWidth(mask, it.x, it.y) } else null
        )
        return if (widths.isEmpty()) null else widths.average().roundToInt()
    }

    /** Lunghezza del tratto continuo di maschera sulla riga [y] che contiene [x] (o il più vicino entro il 5% della larghezza). */
    internal fun runWidth(mask: BooleanMask, x: Float, y: Float): Int? {
        val row = y.roundToInt()
        if (row !in 0 until mask.height) return null
        val runs = mutableListOf<IntRange>()
        var start = -1
        for (cx in 0 until mask.width) {
            if (mask[cx, row]) { if (start < 0) start = cx } else if (start >= 0) { runs += start until cx; start = -1 }
        }
        if (start >= 0) runs += start until mask.width
        val px = x.roundToInt()
        runs.firstOrNull { px in it }?.let { return it.last - it.first + 1 }
        val maxGap = (mask.width * SEARCH_FRACTION).roundToInt()
        return runs.map { r -> r to minOf(kotlin.math.abs(r.first - px), kotlin.math.abs(r.last - px)) }
            .filter { it.second <= maxGap }.minByOrNull { it.second }?.first?.let { it.last - it.first + 1 }
    }

    private fun mid(a: Point, b: Point) = Point((a.x + b.x) / 2, (a.y + b.y) / 2)
    private fun lerp(a: Point, b: Point, t: Double) = Point((a.x + (b.x - a.x) * t).toFloat(), (a.y + (b.y - a.y) * t).toFloat())
}
