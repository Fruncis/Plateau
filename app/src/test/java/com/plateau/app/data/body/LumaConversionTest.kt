package com.plateau.app.data.body

import org.junit.Assert.assertEquals
import org.junit.Test

class LumaConversionTest {
    @Test
    fun biancoDiventaUno() {
        val luma = argbToLuma(intArrayOf(0xFFFFFFFF.toInt()), 1, 1)
        assertEquals(1f, luma.luma[0], 1e-4f)
    }

    @Test
    fun neroDiventaZero() {
        val luma = argbToLuma(intArrayOf(0xFF000000.toInt()), 1, 1)
        assertEquals(0f, luma.luma[0], 1e-4f)
    }

    @Test
    fun rossoPuroDiventaPesoDelRosso() {
        val luma = argbToLuma(intArrayOf(0xFFFF0000.toInt()), 1, 1)
        assertEquals(0.299f, luma.luma[0], 1e-4f)
    }

    @Test
    fun mantieneDimensioniEOrdineDelleRighe() {
        val luma = argbToLuma(intArrayOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt()), 2, 1)
        assertEquals(2, luma.width)
        assertEquals(1, luma.height)
        assertEquals(1f, luma[0, 0], 1e-4f)
        assertEquals(0f, luma[1, 0], 1e-4f)
    }
}
