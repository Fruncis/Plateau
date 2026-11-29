package com.plateau.app.domain.body

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MaskGeometryTest {

    /** Costruisce una maschera da righe di testo: '#' = corpo, '.' = sfondo. */
    private fun mask(vararg rows: String): BodyMask {
        val w = rows.first().length
        val v = FloatArray(w * rows.size)
        rows.forEachIndexed { y, r -> r.forEachIndexed { x, c -> v[y * w + x] = if (c == '#') 1f else 0f } }
        return BodyMask(w, rows.size, v)
    }

    private val rect = mask(
        "..........",
        "..#####...",
        "..#####...",
        "..#####...",
        "..........",
    )

    @Test fun widthAtDentroIlRettangolo() = assertEquals(5, MaskGeometry.widthAt(rect, 2, 4))

    @Test fun runAtFuoriDalCorpoENull() {
        assertNull(MaskGeometry.runAt(rect, 0, 4))
        assertNull(MaskGeometry.runAt(rect, 99, 4))
        assertEquals(0, MaskGeometry.widthAt(rect, 0, 4))
    }

    @Test fun runAtRestituisceGliEstremi() = assertEquals(2..6, MaskGeometry.runAt(rect, 2, 4))

    @Test fun halfWidthsSimmetriche() = assertEquals(2 to 2, MaskGeometry.halfWidths(rect, 2, 4))

    @Test fun halfWidthsFuoriDalCorpo() = assertEquals(0 to 0, MaskGeometry.halfWidths(rect, 0, 4))

    @Test fun bodyTopEBottom() {
        assertEquals(1, MaskGeometry.bodyTop(rect))
        assertEquals(3, MaskGeometry.bodyBottom(rect))
    }

    @Test fun mascheraVuota() {
        val empty = BodyMask(4, 3, FloatArray(12))
        assertNull(MaskGeometry.bodyTop(empty))
        assertNull(MaskGeometry.bodyBottom(empty))
    }

    @Test fun dueSegmentiNellaStessaRiga() {
        val m = mask("##..###.")
        assertEquals(0..1, MaskGeometry.runAt(m, 0, 1))
        assertEquals(4..6, MaskGeometry.runAt(m, 0, 5))
    }

    @Test fun minEMaxWidthSuRigheDiverse() {
        val m = mask(
            "..#..",
            ".###.",
            "#####",
            ".....",
        )
        assertEquals(1, MaskGeometry.minWidth(m, 0, 3, 2))
        assertEquals(5, MaskGeometry.maxWidth(m, 0, 3, 2))
        assertEquals(3, MaskGeometry.minWidth(m, 1, 99, 2))
        assertEquals(0, MaskGeometry.minWidth(m, 3, 3, 2))
        assertEquals(0, MaskGeometry.maxWidth(m, 3, 3, 2))
    }

    @Test fun isBodyFuoriDaiBordiEFalse() {
        assertFalse(rect.isBody(-1, 0))
        assertFalse(rect.isBody(0, 5))
        assertTrue(rect.isBody(3, 2))
    }

    @Test(expected = IllegalArgumentException::class)
    fun dimensioniSbagliate() {
        BodyMask(3, 3, FloatArray(8))
    }
}
