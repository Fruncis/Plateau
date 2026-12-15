package com.plateau.app.domain.body

/** Coordinate in pixel dell'immagine. */
data class Point(val x: Float, val y: Float)

enum class Landmark {
    NOSE, LEFT_SHOULDER, RIGHT_SHOULDER, LEFT_ELBOW, RIGHT_ELBOW, LEFT_WRIST, RIGHT_WRIST,
    LEFT_HIP, RIGHT_HIP, LEFT_KNEE, RIGHT_KNEE, LEFT_ANKLE, RIGHT_ANKLE, LEFT_HEEL, RIGHT_HEEL,
}

/** visibility: 0..1 per landmark (probabilità che sia nell'inquadratura e visibile). */
data class PoseLandmarks(val points: Map<Landmark, Point>, val visibility: Map<Landmark, Float>) {
    operator fun get(l: Landmark): Point? = points[l]
}

/** Maschera del corpo, riga per riga: values[y * width + x] in 0..1. Un pixel è corpo se value >= 0.5. */
class BodyMask(val width: Int, val height: Int, val values: FloatArray) {
    init {
        require(values.size == width * height) { "values.size ${values.size} != $width x $height" }
    }

    fun isBody(x: Int, y: Int): Boolean =
        x in 0 until width && y in 0 until height && values[y * width + x] >= 0.5f
}

/** Luminanza 0..1, riga per riga. */
class LumaImage(val width: Int, val height: Int, val luma: FloatArray) {
    init {
        require(luma.size == width * height) { "luma.size ${luma.size} != $width x $height" }
    }

    operator fun get(x: Int, y: Int): Float {
        if (x !in 0 until width || y !in 0 until height) {
            throw IndexOutOfBoundsException("($x, $y) fuori da $width x $height")
        }
        return luma[y * width + x]
    }
}

/** Rettangolo intero, estremi inclusi; va sempre limitato all'immagine con clampTo(width, height). */
data class PixelRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    fun clampTo(width: Int, height: Int): PixelRect =
        PixelRect(left.coerceAtLeast(0), top.coerceAtLeast(0), right.coerceAtMost(width - 1), bottom.coerceAtMost(height - 1))

    val isEmpty: Boolean get() = right < left || bottom < top
}
