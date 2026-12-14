package com.plateau.app.ui.photo.gallery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

/** Foto scelta dalla galleria: ImageDecoder applica l'orientamento EXIF; il lato lungo resta entro 2560 px. */
class GalleryImageDecoder @Inject constructor(@ApplicationContext private val context: Context) {

    /** null se il file non si apre (formato, permesso, memoria). Da chiamare fuori dal thread principale. */
    fun decode(uri: Uri): Bitmap? = try {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // Bitmap software: l'analisi legge i pixel con getPixels.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val longSide = max(w, h)
            if (longSide > MAX_SIDE) {
                val f = MAX_SIDE.toFloat() / longSide
                decoder.setTargetSize((w * f).roundToInt().coerceAtLeast(1), (h * f).roundToInt().coerceAtLeast(1))
            }
        }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    companion object {
        const val MAX_SIDE = 2560
        const val IMPORT_FAILED = "Non riesco ad aprire questa foto: scegline un'altra."
    }
}
