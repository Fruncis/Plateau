package com.plateau.app.domain.body

import com.plateau.app.domain.body.BodyConstants as C
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Misure in pixel dalla maschera, guidate dai landmark. */
object BodyMeasurer {

    /** Riferimenti verticali del torso e righe di misura. */
    internal class Frame(
        val yShoulder: Double, val yHip: Double, val t: Double, val centerX: Int,
        val shoulderRow: Int, val chestRow: Int, val waistRow: Int, val hipRow: Int, val top: Int, val bottom: Int,
    )

    private class Side(val shoulder: Landmark, val elbow: Landmark, val hip: Landmark, val knee: Landmark, val ankle: Landmark)

    // Ordine fisso: sinistra, poi destra (lati della persona)
    private val sides = listOf(
        Side(Landmark.LEFT_SHOULDER, Landmark.LEFT_ELBOW, Landmark.LEFT_HIP, Landmark.LEFT_KNEE, Landmark.LEFT_ANKLE),
        Side(Landmark.RIGHT_SHOULDER, Landmark.RIGHT_ELBOW, Landmark.RIGHT_HIP, Landmark.RIGHT_KNEE, Landmark.RIGHT_ANKLE),
    )

    fun measure(pose: PoseLandmarks, mask: BodyMask): Measurements? {
        val f = frame(pose, mask) ?: return null
        fun torso(row: Int) = MaskGeometry.widthAt(mask, row, f.centerX).toDouble()
        val shoulder = torso(f.shoulderRow)
        val hip = torso(f.hipRow)
        return Measurements(
            bodyHeightPx = (f.bottom - f.top + 1).toDouble(),
            shoulderWidthPx = shoulder,
            chestWidthPx = torso(f.chestRow),
            waistWidthPx = torso(f.waistRow),
            hipWidthPx = hip,
            armWidthsPx = limbWidths(mask, armPoints(pose), f.centerX, C.ARM_MAX_OF_SHOULDER * shoulder),
            thighWidthsPx = limbWidths(mask, thighPoints(pose, f), f.centerX, C.THIGH_MAX_OF_HIP * hip),
            calfWidthsPx = limbWidths(mask, calfPoints(pose), f.centerX, null),
        )
    }

    /** Gradi dalla verticale: braccio sx, braccio dx, coscia sx, coscia dx; poi inclinazione spalle dall'orizzontale. */
    fun poseAngles(pose: PoseLandmarks): List<Double> {
        fun fromVertical(a: Landmark, b: Landmark): Double {
            val p = pose[a] ?: return 0.0
            val q = pose[b] ?: return 0.0
            return Math.toDegrees(atan2((q.x - p.x).toDouble(), (q.y - p.y).toDouble()))
        }
        val tilt = run {
            val l = pose[Landmark.LEFT_SHOULDER]
            val r = pose[Landmark.RIGHT_SHOULDER]
            if (l == null || r == null) 0.0 else {
                // inclinazione della retta, in -90..90 qualunque sia il verso
                var d = Math.toDegrees(atan2((r.y - l.y).toDouble(), (r.x - l.x).toDouble()))
                if (d > 90) d -= 180 else if (d < -90) d += 180
                d + 0.0 // evita -0.0
            }
        }
        return listOf(
            fromVertical(Landmark.LEFT_SHOULDER, Landmark.LEFT_ELBOW),
            fromVertical(Landmark.RIGHT_SHOULDER, Landmark.RIGHT_ELBOW),
            fromVertical(Landmark.LEFT_HIP, Landmark.LEFT_KNEE),
            fromVertical(Landmark.RIGHT_HIP, Landmark.RIGHT_KNEE),
            tilt,
        )
    }

    internal fun frame(pose: PoseLandmarks, mask: BodyMask): Frame? {
        val ls = pose[Landmark.LEFT_SHOULDER] ?: return null
        val rs = pose[Landmark.RIGHT_SHOULDER] ?: return null
        val lh = pose[Landmark.LEFT_HIP] ?: return null
        val rh = pose[Landmark.RIGHT_HIP] ?: return null
        val top = MaskGeometry.bodyTop(mask) ?: return null
        val bottom = MaskGeometry.bodyBottom(mask) ?: return null
        val yS = (ls.y + rs.y) / 2.0
        val yH = (lh.y + rh.y) / 2.0
        val t = yH - yS
        if (t <= 0) return null
        val cx = (((ls.x + rs.x) / 2.0 + (lh.x + rh.x) / 2.0) / 2.0).roundToInt()
        fun row(y: Double) = y.roundToInt()
        fun width(y: Int) = MaskGeometry.widthAt(mask, y, cx)
        val waistRows = row(yS + C.WAIST_ROW_FROM * t)..row(yS + C.WAIST_ROW_TO * t)
        val hipRows = row(yH - C.HIP_ROW_ABOVE * t)..row(yH + C.HIP_ROW_BELOW * t)
        return Frame(
            yShoulder = yS, yHip = yH, t = t, centerX = cx,
            shoulderRow = row(yS + C.SHOULDER_ROW * t),
            chestRow = row(yS + C.CHEST_ROW * t),
            waistRow = waistRows.filter { width(it) > 0 }.minByOrNull { width(it) } ?: waistRows.first,
            hipRow = hipRows.maxByOrNull { width(it) } ?: hipRows.first,
            top = top, bottom = bottom,
        )
    }

    /** Punto medio spalla–gomito per lato (sx, dx), se i landmark esistono. */
    internal fun armPoints(pose: PoseLandmarks): List<Point> = sides.mapNotNull { s ->
        val a = pose[s.shoulder] ?: return@mapNotNull null
        val b = pose[s.elbow] ?: return@mapNotNull null
        Point((a.x + b.x) / 2, (a.y + b.y) / 2)
    }

    /** Punto di misura della coscia: x del ginocchio, riga tra anche e ginocchio. */
    internal fun thighPoints(pose: PoseLandmarks, f: Frame): List<Point> = sides.mapNotNull { s ->
        val k = pose[s.knee] ?: return@mapNotNull null
        Point(k.x, (f.yHip + C.THIGH_ROW * (k.y - f.yHip)).toFloat())
    }

    internal fun calfPoints(pose: PoseLandmarks): List<Point> = sides.mapNotNull { s ->
        val k = pose[s.knee] ?: return@mapNotNull null
        val a = pose[s.ankle] ?: return@mapNotNull null
        Point(a.x, k.y + C.CALF_ROW.toFloat() * (a.y - k.y))
    }

    /** Simmetria 0..100 per voce; le voci per lato compaiono solo se misurate su entrambi i lati. */
    internal fun symmetryItems(pose: PoseLandmarks, mask: BodyMask, m: Measurements, f: Frame): Map<String, Double> {
        val items = linkedMapOf<String, Double>()
        fun halves(row: Int) = MaskGeometry.halfWidths(mask, row, f.centerX).let { ratio(it.first.toDouble(), it.second.toDouble()) }
        halves(f.shoulderRow)?.let { items["Spalle"] = it }
        halves(f.waistRow)?.let { items["Vita"] = it }
        pair(m.armWidthsPx)?.let { items["Braccia"] = it }
        pair(m.thighWidthsPx)?.let { items["Cosce"] = it }
        pair(m.calfWidthsPx)?.let { items["Polpacci"] = it }
        val ls = pose[Landmark.LEFT_SHOULDER]!!
        val rs = pose[Landmark.RIGHT_SHOULDER]!!
        val level = 1 - abs(ls.y - rs.y) / (C.SHOULDER_LEVEL_ZERO * f.t)
        items["Altezza spalle"] = level.coerceIn(0.0, 1.0) * 100
        return items
    }

    private fun pair(w: List<Double>): Double? = if (w.size == 2) ratio(w[0], w[1]) else null

    private fun ratio(a: Double, b: Double): Double? = if (max(a, b) <= 0) null else min(a, b) / max(a, b) * 100

    /**
     * Larghezze dell'arto per lato (i punti fuori dalla maschera si saltano). Lista vuota = non misurato:
     * se un run contiene il centro del corpo, se i due lati cadono nello stesso run (arti che si toccano)
     * o se un run supera [maxWidth] (arto attaccato al busto).
     */
    internal fun limbWidths(mask: BodyMask, points: List<Point>, centerX: Int, maxWidth: Double?): List<Double> {
        val runs = points.mapNotNull { p ->
            val y = p.y.roundToInt()
            MaskGeometry.runAt(mask, y, p.x.roundToInt())?.let { y to it }
        }
        val shared = runs.size == 2 && runs[0] == runs[1]
        val touching = shared || runs.any { (_, r) ->
            centerX in r || (maxWidth != null && maxWidth > 0 && r.last - r.first + 1 > maxWidth)
        }
        return if (touching) emptyList() else runs.map { (_, r) -> (r.last - r.first + 1).toDouble() }
    }
}
