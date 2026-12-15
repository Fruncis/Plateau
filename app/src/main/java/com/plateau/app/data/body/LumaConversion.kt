package com.plateau.app.data.body

import com.plateau.app.domain.body.LumaImage

/** Converte pixel ARGB (come da Bitmap.getPixels) in luminanza 0..1: (0.299R + 0.587G + 0.114B) / 255. */
fun argbToLuma(pixels: IntArray, width: Int, height: Int): LumaImage {
    require(pixels.size == width * height) { "pixels.size ${pixels.size} != $width x $height" }
    val out = FloatArray(pixels.size)
    for (i in pixels.indices) {
        val p = pixels[i]
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        out[i] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
    }
    return LumaImage(width, height, out)
}
