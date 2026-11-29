package com.plateau.app.domain.body

/** Misure geometriche sulla maschera del corpo. */
object MaskGeometry {

    /** Sequenza contigua di pixel corpo nella riga [y] che contiene la colonna [x]. */
    fun runAt(mask: BodyMask, y: Int, x: Int): IntRange? {
        if (!mask.isBody(x, y)) return null
        var first = x
        while (mask.isBody(first - 1, y)) first--
        var last = x
        while (mask.isBody(last + 1, y)) last++
        return first..last
    }

    fun widthAt(mask: BodyMask, y: Int, x: Int): Int =
        runAt(mask, y, x)?.let { it.last - it.first + 1 } ?: 0

    /** (distanza dal bordo sinistro, distanza dal bordo destro) rispetto a [midX]. */
    fun halfWidths(mask: BodyMask, y: Int, midX: Int): Pair<Int, Int> {
        val run = runAt(mask, y, midX) ?: return 0 to 0
        return (midX - run.first) to (run.last - midX)
    }

    fun minWidth(mask: BodyMask, yFrom: Int, yTo: Int, x: Int): Int = widths(mask, yFrom, yTo, x).minOrNull() ?: 0

    fun maxWidth(mask: BodyMask, yFrom: Int, yTo: Int, x: Int): Int = widths(mask, yFrom, yTo, x).maxOrNull() ?: 0

    fun bodyTop(mask: BodyMask): Int? = (0 until mask.height).firstOrNull { rowHasBody(mask, it) }

    fun bodyBottom(mask: BodyMask): Int? = (mask.height - 1 downTo 0).firstOrNull { rowHasBody(mask, it) }

    private fun widths(mask: BodyMask, yFrom: Int, yTo: Int, x: Int): List<Int> =
        (yFrom.coerceAtLeast(0)..yTo.coerceAtMost(mask.height - 1))
            .map { widthAt(mask, it, x) }
            .filter { it > 0 }

    private fun rowHasBody(mask: BodyMask, y: Int): Boolean = (0 until mask.width).any { mask.isBody(it, y) }
}
