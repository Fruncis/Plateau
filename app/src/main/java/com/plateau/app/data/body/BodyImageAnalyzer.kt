package com.plateau.app.data.body

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.plateau.app.domain.body.BodyAnalysis
import com.plateau.app.domain.body.BodyAnalysisResult
import com.plateau.app.domain.body.BodyMask
import com.plateau.app.domain.body.CaptureConditions
import com.plateau.app.domain.body.CapturePose
import com.plateau.app.domain.body.Landmark
import com.plateau.app.domain.body.Point
import com.plateau.app.domain.body.PoseLandmarks
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Analisi sul telefono: nessun dato lascia il dispositivo. Landmark e sagoma vengono dal modello di posa di MediaPipe
 * per il corpo intero: quello per i selfie, pensato per una persona vicina, a 2-3 m dava contorni troppo instabili.
 */
@Singleton
class BodyImageAnalyzer @Inject constructor(@ApplicationContext private val context: Context) {

    suspend fun analyze(
        bitmap: Bitmap,
        pose: CapturePose,
        capturedAtMillis: Long,
        reference: CaptureConditions?,
    ): BodyAnalysisResult? = withContext(Dispatchers.Default) {
        val scaled = prepare(bitmap)
        val landmarker = PoseLandmarker.createFromOptions(
            context,
            PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath(MODEL).build())
                .setRunningMode(RunningMode.IMAGE)
                .setNumPoses(1)
                .setOutputSegmentationMasks(true)
                .build(),
        )
        try {
            val result = landmarker.detect(BitmapImageBuilder(scaled).build())
            val points = result.landmarks().firstOrNull() ?: return@withContext null
            val mask = result.segmentationMasks().orElse(null)?.firstOrNull() ?: return@withContext null
            val hour = Calendar.getInstance().apply { timeInMillis = capturedAtMillis }.get(Calendar.HOUR_OF_DAY)
            BodyAnalysis.analyze(
                pose, points.toPoseLandmarks(scaled.width, scaled.height), mask.toBodyMask(), scaled.toLumaImage(), hour, reference,
            )
        } finally {
            landmarker.close()
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    /** Lato lungo entro MAX_SIDE, ARGB_8888 e larghezza multipla di 4: MediaPipe vuole righe senza padding per la maschera. */
    private fun prepare(bitmap: Bitmap): Bitmap {
        val factor = (MAX_SIDE.toFloat() / max(bitmap.width, bitmap.height)).coerceAtMost(1f)
        val w = ((bitmap.width * factor).roundToInt() / 4 * 4).coerceAtLeast(4)
        val h = (bitmap.height * factor).roundToInt().coerceAtLeast(1)
        if (w == bitmap.width && h == bitmap.height && bitmap.config == Bitmap.Config.ARGB_8888) return bitmap
        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        if (scaled.config == Bitmap.Config.ARGB_8888) return scaled
        return scaled.copy(Bitmap.Config.ARGB_8888, false).also { if (scaled !== bitmap) scaled.recycle() }
    }

    private companion object {
        const val MAX_SIDE = 1280
        const val MODEL = "pose_landmarker_full.task"
    }
}

/** Indici dei 33 punti di MediaPipe Pose. */
private val mediaPipeIndex: Map<Landmark, Int> = mapOf(
    Landmark.NOSE to 0, Landmark.LEFT_SHOULDER to 11, Landmark.RIGHT_SHOULDER to 12, Landmark.LEFT_ELBOW to 13,
    Landmark.RIGHT_ELBOW to 14, Landmark.LEFT_WRIST to 15, Landmark.RIGHT_WRIST to 16, Landmark.LEFT_HIP to 23,
    Landmark.RIGHT_HIP to 24, Landmark.LEFT_KNEE to 25, Landmark.RIGHT_KNEE to 26, Landmark.LEFT_ANKLE to 27,
    Landmark.RIGHT_ANKLE to 28, Landmark.LEFT_HEEL to 29, Landmark.RIGHT_HEEL to 30,
)

/** Landmark normalizzati 0..1 → pixel; visibility (0..1) dice anche se il punto è nascosto dietro il corpo. */
internal fun List<NormalizedLandmark>.toPoseLandmarks(width: Int, height: Int): PoseLandmarks = PoseLandmarks(
    mediaPipeIndex.mapValues { (_, i) -> Point(this[i].x() * width, this[i].y() * height) },
    mediaPipeIndex.mapValues { (_, i) -> this[i].visibility().orElse(0f) },
)

/** Maschera float32 della dimensione dell'immagine, riga per riga. */
internal fun MPImage.toBodyMask(): BodyMask {
    val floats = ByteBufferExtractor.extract(this).order(ByteOrder.nativeOrder()).asFloatBuffer()
    return BodyMask(width, height, FloatArray(width * height).also { floats.get(it) })
}
