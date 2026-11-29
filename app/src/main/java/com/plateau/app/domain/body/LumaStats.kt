package com.plateau.app.domain.body

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Statistiche di luminanza usate per valutare la qualità della foto. */
object LumaStats {
    fun mean(img: LumaImage, rect: PixelRect, mask: BodyMask? = null): Float {
        val r = rect.clampTo(img.width, img.height)
        if (r.isEmpty) return 0f
        var sum = 0.0
        var n = 0
        for (y in r.top..r.bottom) for (x in r.left..r.right) {
            if (mask != null && !mask.isBody(x, y)) continue
            sum += img[x, y]
            n++
        }
        return if (n == 0) 0f else (sum / n).toFloat()
    }

    /** min/max tra la luminanza media dei pixel corpo a sinistra e a destra di [midX]. */
    fun leftRightBalance(img: LumaImage, mask: BodyMask, midX: Int): Float {
        var sumL = 0.0; var nL = 0
        var sumR = 0.0; var nR = 0
        for (y in 0 until img.height) for (x in 0 until img.width) {
            if (!mask.isBody(x, y)) continue
            if (x < midX) { sumL += img[x, y]; nL++ } else { sumR += img[x, y]; nR++ }
        }
        if (nL == 0 || nR == 0) return 0f
        val l = (sumL / nL).toFloat()
        val r = (sumR / nR).toFloat()
        val hi = max(l, r)
        return if (hi == 0f) 1f else min(l, r) / hi
    }

    /**
     * Frazione dei pixel corpo con gradiente di Sobel sopra soglia. Conta solo i pixel con tutto
     * l'intorno 3x3 nel corpo, così il contorno corpo/sfondo non passa per ombra dura.
     */
    fun shadowHardness(img: LumaImage, mask: BodyMask): Float {
        var body = 0
        var hard = 0
        for (y in 1 until img.height - 1) for (x in 1 until img.width - 1) {
            if (!isInterior3x3(mask, x, y)) continue
            body++
            val gx = ((img[x + 1, y - 1] + 2 * img[x + 1, y] + img[x + 1, y + 1]) -
                (img[x - 1, y - 1] + 2 * img[x - 1, y] + img[x - 1, y + 1])) / 4f
            val gy = ((img[x - 1, y + 1] + 2 * img[x, y + 1] + img[x + 1, y + 1]) -
                (img[x - 1, y - 1] + 2 * img[x, y - 1] + img[x + 1, y - 1])) / 4f
            if (sqrt(gx * gx + gy * gy) > BodyConstants.SHADOW_EDGE_THRESHOLD) hard++
        }
        return if (body == 0) 0f else hard.toFloat() / body
    }

    /**
     * Varianza del laplaciano a 4 vicini sui pixel interni del rettangolo: misura la nitidezza.
     * Con [mask] conta solo i pixel con centro e 4 vicini nel corpo, così il bordo corpo/sfondo non pesa.
     */
    fun laplacianVariance(img: LumaImage, rect: PixelRect, mask: BodyMask? = null): Float {
        val r = rect.clampTo(img.width, img.height)
        var sum = 0.0
        var sumSq = 0.0
        var n = 0
        for (y in max(r.top, 1)..min(r.bottom, img.height - 2)) {
            for (x in max(r.left, 1)..min(r.right, img.width - 2)) {
                if (mask != null && !isInterior(mask, x, y)) continue
                val l = img[x - 1, y] + img[x + 1, y] + img[x, y - 1] + img[x, y + 1] - 4 * img[x, y]
                sum += l
                sumSq += l.toDouble() * l
                n++
            }
        }
        if (n < 2) return 0f
        val mean = sum / n
        return max(0.0, sumSq / n - mean * mean).toFloat()
    }

    private fun isInterior3x3(mask: BodyMask, x: Int, y: Int): Boolean {
        for (dy in -1..1) for (dx in -1..1) if (!mask.isBody(x + dx, y + dy)) return false
        return true
    }

    private fun isInterior(mask: BodyMask, x: Int, y: Int): Boolean =
        mask.isBody(x, y) && mask.isBody(x - 1, y) && mask.isBody(x + 1, y) && mask.isBody(x, y - 1) && mask.isBody(x, y + 1)
}
