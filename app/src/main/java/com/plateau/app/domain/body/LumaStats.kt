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
     * Varianza del laplaciano a 4 vicini: misura la trama. Con [cell] > 1 si calcola sulla media di blocchi
     * [cell]x[cell] (dentro il rettangolo): così conta la trama a quella scala e non il rumore dei singoli pixel.
     * Con [mask] un blocco vale se almeno 3/4 dei pixel sono corpo, e conta solo con centro e 4 vicini validi,
     * così il bordo corpo/sfondo non pesa.
     */
    fun laplacianVariance(img: LumaImage, rect: PixelRect, mask: BodyMask? = null, cell: Int = 1): Float {
        val r = rect.clampTo(img.width, img.height)
        if (r.isEmpty || cell < 1) return 0f
        val gw = (r.right - r.left + 1) / cell
        val gh = (r.bottom - r.top + 1) / cell
        if (gw < 3 || gh < 3) return 0f
        val grid = FloatArray(gw * gh)
        val valid = BooleanArray(gw * gh)
        for (gy in 0 until gh) for (gx in 0 until gw) {
            var sum = 0.0
            var body = 0
            for (y in r.top + gy * cell until r.top + (gy + 1) * cell) for (x in r.left + gx * cell until r.left + (gx + 1) * cell) {
                if (mask != null && !mask.isBody(x, y)) continue
                sum += img[x, y]
                body++
            }
            valid[gy * gw + gx] = body * 4 >= cell * cell * 3
            if (body > 0) grid[gy * gw + gx] = (sum / body).toFloat()
        }
        var sum = 0.0
        var sumSq = 0.0
        var n = 0
        for (gy in 1 until gh - 1) for (gx in 1 until gw - 1) {
            val i = gy * gw + gx
            if (!valid[i] || !valid[i - 1] || !valid[i + 1] || !valid[i - gw] || !valid[i + gw]) continue
            val l = grid[i - 1] + grid[i + 1] + grid[i - gw] + grid[i + gw] - 4 * grid[i]
            sum += l
            sumSq += l.toDouble() * l
            n++
        }
        if (n < 2) return 0f
        val mean = sum / n
        return max(0.0, sumSq / n - mean * mean).toFloat()
    }

    private fun isInterior3x3(mask: BodyMask, x: Int, y: Int): Boolean {
        for (dy in -1..1) for (dx in -1..1) if (!mask.isBody(x + dx, y + dy)) return false
        return true
    }

}
