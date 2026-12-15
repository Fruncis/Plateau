package com.plateau.app.data.body

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizer
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Palmo aperto verso la fotocamera, con il modello MediaPipe in assets. Si apre al primo uso, tutto sul telefono. */
class PalmDetector @Inject constructor(@ApplicationContext private val context: Context) {
    private var recognizer: GestureRecognizer? = null
    private var closed = false

    /** [score] del gesto migliore e il suo nome, per la build di prova. */
    data class Result(val open: Boolean, val score: Float, val gesture: String?)

    @Synchronized
    fun detect(bitmap: Bitmap): Result {
        // un fotogramma arrivato dopo close() non riapre il modello (resterebbe in memoria fino alla chiusura dell'app)
        if (closed) return Result(false, 0f, null)
        val r = recognizer ?: GestureRecognizer.createFromOptions(
            context,
            GestureRecognizer.GestureRecognizerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath(MODEL).build())
                .setRunningMode(RunningMode.IMAGE)
                .setNumHands(2)
                .build(),
        ).also { recognizer = it }
        val hands = r.recognize(BitmapImageBuilder(bitmap).build()).gestures().mapNotNull { it.firstOrNull() }
        val best = hands.maxByOrNull { it.score() }
        val open = hands.any { it.categoryName() == OPEN_PALM && it.score() >= MIN_SCORE }
        return Result(open, best?.score() ?: 0f, best?.categoryName())
    }

    fun isOpenPalm(bitmap: Bitmap): Boolean = detect(bitmap).open

    @Synchronized
    fun close() {
        closed = true
        recognizer?.close()
        recognizer = null
    }

    companion object {
        const val MODEL = "gesture_recognizer.task"
        const val OPEN_PALM = "Open_Palm"
        const val MIN_SCORE = 0.6f
    }
}
