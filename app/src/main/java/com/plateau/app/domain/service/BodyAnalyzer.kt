package com.plateau.app.domain.service

import android.graphics.Bitmap

enum class Landmark {
    LEFT_SHOULDER, RIGHT_SHOULDER, LEFT_ELBOW, RIGHT_ELBOW, LEFT_WRIST, RIGHT_WRIST,
    LEFT_HIP, RIGHT_HIP, LEFT_KNEE, RIGHT_KNEE, LEFT_ANKLE, RIGHT_ANKLE
}

/** Punto in pixel dell'immagine (tipo nostro: testabile in JVM, a differenza di android.graphics.PointF). */
data class Point(val x: Float, val y: Float)

/** Maschera binaria della persona, riga per riga ([data] ha width × height elementi). */
class BooleanMask(val width: Int, val height: Int, val data: BooleanArray) {
    init { require(data.size == width * height) { "Dimensioni della maschera non coerenti" } }
    operator fun get(x: Int, y: Int): Boolean = data[y * width + x]
}

sealed interface BodyAnalysis {
    data class Success(
        val landmarks: Map<Landmark, Point>,
        val mask: BooleanMask,
        val poseConfidence: Double,
        val bodyHeightFraction: Double
    ) : BodyAnalysis
    data object NoPerson : BodyAnalysis
    data object MultiplePeople : BodyAnalysis
    data object LowConfidence : BodyAnalysis
}

/** Analisi on-device del corpo (pose e segmentazione). Implementazione reale in data/ml, doppi nei test. */
interface BodyAnalyzer {
    suspend fun analyze(bitmap: Bitmap): BodyAnalysis
}

/** Conta le componenti connesse (4-vicini) della maschera, ignorando quelle sotto [minAreaFraction] dei pixel. */
object BlobCounter {
    fun countBlobs(mask: BooleanMask, minAreaFraction: Double = 0.05): Int {
        val w = mask.width
        val h = mask.height
        val seen = BooleanArray(w * h)
        val minArea = (w * h * minAreaFraction).toInt().coerceAtLeast(1)
        val stack = IntArray(w * h)
        var blobs = 0
        for (start in 0 until w * h) {
            if (!mask.data[start] || seen[start]) continue
            var top = 0
            stack[top++] = start
            seen[start] = true
            var area = 0
            while (top > 0) {
                val i = stack[--top]
                area++
                val x = i % w
                val y = i / w
                if (x > 0) push(i - 1, mask, seen, stack, top).let { if (it) top++ }
                if (x < w - 1) push(i + 1, mask, seen, stack, top).let { if (it) top++ }
                if (y > 0) push(i - w, mask, seen, stack, top).let { if (it) top++ }
                if (y < h - 1) push(i + w, mask, seen, stack, top).let { if (it) top++ }
            }
            if (area >= minArea) blobs++
        }
        return blobs
    }

    private fun push(i: Int, mask: BooleanMask, seen: BooleanArray, stack: IntArray, top: Int): Boolean {
        if (!mask.data[i] || seen[i]) return false
        seen[i] = true
        stack[top] = i
        return true
    }

    /** Frazione dell'altezza dell'immagine occupata dalla maschera (dalla prima all'ultima riga con pixel). */
    fun heightFraction(mask: BooleanMask): Double {
        var first = -1
        var last = -1
        for (y in 0 until mask.height) {
            var any = false
            for (x in 0 until mask.width) if (mask[x, y]) { any = true; break }
            if (any) { if (first < 0) first = y; last = y }
        }
        return if (first < 0) 0.0 else (last - first + 1).toDouble() / mask.height
    }
}
