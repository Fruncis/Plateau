package com.plateau.app.domain.body

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LumaStatsTest {

    private fun img(w: Int, h: Int, f: (Int, Int) -> Float) =
        LumaImage(w, h, FloatArray(w * h) { f(it % w, it / w) })

    private fun fullMask(w: Int, h: Int) = BodyMask(w, h, FloatArray(w * h) { 1f })
    private fun full(w: Int, h: Int) = PixelRect(0, 0, w - 1, h - 1)

    @Test fun immagineUniforme() {
        val i = img(8, 8) { _, _ -> 0.5f }
        val m = fullMask(8, 8)
        assertEquals(0.5f, LumaStats.mean(i, full(8, 8)), 1e-6f)
        assertEquals(0.5f, LumaStats.mean(i, full(8, 8), m), 1e-6f)
        assertEquals(0f, LumaStats.shadowHardness(i, m), 0f)
        assertEquals(0f, LumaStats.laplacianVariance(i, full(8, 8)), 1e-9f)
        assertEquals(1f, LumaStats.leftRightBalance(i, m, 4), 1e-6f)
    }

    @Test fun bilanciamentoSinistraDestra() {
        val i = img(8, 4) { x, _ -> if (x < 4) 0.4f else 0.8f }
        assertEquals(0.5f, LumaStats.leftRightBalance(i, fullMask(8, 4), 4), 1e-6f)
    }

    @Test fun bilanciamentoLatoSenzaPixel() {
        val i = img(8, 4) { _, _ -> 0.5f }
        assertEquals(0f, LumaStats.leftRightBalance(i, fullMask(8, 4), 0), 0f)
    }

    @Test fun gradinoNettoHaOmbraDura() {
        val i = img(10, 10) { x, _ -> if (x < 5) 0f else 1f }
        assertTrue(LumaStats.shadowHardness(i, fullMask(10, 10)) > 0f)
    }

    @Test fun ombreDureIgnoranoIlBordoDelCorpo() {
        // corpo 0.5 su sfondo 0.1: il contorno corpo/sfondo non è un'ombra dura
        val body = { x: Int, y: Int -> x in 3..8 && y in 3..8 }
        val i = img(12, 12) { x, y -> if (body(x, y)) 0.5f else 0.1f }
        val m = BodyMask(12, 12, FloatArray(144) { if (body(it % 12, it / 12)) 1f else 0f })
        assertEquals(0f, LumaStats.shadowHardness(i, m), 0f)
    }

    @Test fun ombraDuraDentroIlCorpoContaAncoraConMaschera() {
        val body = { x: Int, y: Int -> x in 1..10 && y in 1..10 }
        val i = img(12, 12) { x, y -> if (!body(x, y)) 0.1f else if (x < 6) 0f else 1f }
        val m = BodyMask(12, 12, FloatArray(144) { if (body(it % 12, it / 12)) 1f else 0f })
        assertTrue(LumaStats.shadowHardness(i, m) > 0f)
    }

    @Test fun scacchieraHaLaplacianoPositivo() {
        val i = img(8, 8) { x, y -> if ((x + y) % 2 == 0) 0f else 1f }
        assertTrue(LumaStats.laplacianVariance(i, full(8, 8)) > 0f)
    }

    @Test fun laplacianoConMascheraIgnoraIlBordoDelCorpo() {
        // corpo 0.5 su sfondo 0.1: il gradino al bordo non deve contare
        val body = { x: Int, y: Int -> x in 3..8 && y in 3..8 }
        val i = img(12, 12) { x, y -> if (body(x, y)) 0.5f else 0.1f }
        val m = BodyMask(12, 12, FloatArray(144) { if (body(it % 12, it / 12)) 1f else 0f })
        assertEquals(0f, LumaStats.laplacianVariance(i, full(12, 12), m), 0f)
    }

    @Test fun rettangoloFuoriImmagineELimitato() {
        val i = img(4, 4) { _, _ -> 0.25f }
        assertEquals(0.25f, LumaStats.mean(i, PixelRect(-5, -5, 50, 50)), 1e-6f)
        assertEquals(0f, LumaStats.mean(i, PixelRect(10, 10, 20, 20)), 0f)
    }

    @Test fun meanConMaschiaUsaSoloIlCorpo() {
        val i = img(4, 1) { x, _ -> if (x < 2) 1f else 0f }
        val m = BodyMask(4, 1, floatArrayOf(1f, 1f, 0f, 0f))
        assertEquals(1f, LumaStats.mean(i, full(4, 1), m), 1e-6f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun lumaDimensioniSbagliate() {
        LumaImage(2, 2, FloatArray(3))
    }

    @Test(expected = IndexOutOfBoundsException::class)
    fun lumaFuoriDaiBordi() {
        LumaImage(2, 2, FloatArray(4))[2, 0]
    }
}
