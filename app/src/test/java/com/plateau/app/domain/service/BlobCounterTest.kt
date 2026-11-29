package com.plateau.app.domain.service

import org.junit.Assert.assertEquals
import org.junit.Test

/** Maschere sintetiche: '#' = persona. */
fun maskOf(vararg rows: String): BooleanMask {
    val w = rows.first().length
    return BooleanMask(w, rows.size, BooleanArray(w * rows.size) { rows[it / w][it % w] == '#' })
}

fun rectMask(w: Int, h: Int, vararg rects: IntArray): BooleanMask {
    val data = BooleanArray(w * h)
    rects.forEach { (x0, y0, x1, y1) -> for (y in y0 until y1) for (x in x0 until x1) data[y * w + x] = true }
    return BooleanMask(w, h, data)
}

class BlobCounterTest {
    @Test fun countBlobs_emptyMask_isZero() = assertEquals(0, BlobCounter.countBlobs(rectMask(20, 20)))

    @Test fun countBlobs_oneRectangle_isOne() = assertEquals(1, BlobCounter.countBlobs(rectMask(20, 20, intArrayOf(5, 2, 12, 18))))

    @Test fun countBlobs_twoSeparatedRectangles_isTwo() =
        assertEquals(2, BlobCounter.countBlobs(rectMask(40, 20, intArrayOf(2, 2, 12, 18), intArrayOf(25, 2, 35, 18))))

    @Test fun countBlobs_ignoresSpecksBelowMinArea() =
        assertEquals(1, BlobCounter.countBlobs(rectMask(40, 20, intArrayOf(2, 2, 12, 18), intArrayOf(30, 5, 32, 7))))

    @Test fun diagonalPixels_areNotConnected() = assertEquals(2, BlobCounter.countBlobs(maskOf("#.", ".#"), minAreaFraction = 0.0))

    @Test fun heightFraction_ofRectangle() = assertEquals(0.8, BlobCounter.heightFraction(rectMask(10, 10, intArrayOf(2, 1, 8, 9))), 1e-9)
}
