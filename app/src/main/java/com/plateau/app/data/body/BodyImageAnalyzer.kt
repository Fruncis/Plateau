package com.plateau.app.data.body

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.accurate.AccuratePoseDetectorOptions
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.google.mlkit.vision.segmentation.Segmentation
import com.plateau.app.domain.body.BodyAnalysis
import com.plateau.app.domain.body.BodyAnalysisResult
import com.plateau.app.domain.body.CaptureConditions
import com.plateau.app.domain.body.CapturePose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/** Analisi sul telefono: nessun dato lascia il dispositivo. */
@Singleton
class BodyImageAnalyzer @Inject constructor() {

    suspend fun analyze(
        bitmap: Bitmap,
        pose: CapturePose,
        capturedAtMillis: Long,
        reference: CaptureConditions?,
    ): BodyAnalysisResult? = withContext(Dispatchers.Default) {
        val scaled = scaleDown(bitmap)
        val poseDetector = PoseDetection.getClient(
            AccuratePoseDetectorOptions.Builder()
                .setDetectorMode(AccuratePoseDetectorOptions.SINGLE_IMAGE_MODE)
                .build()
        )
        val segmenter = Segmentation.getClient(
            SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                .enableRawSizeMask()
                .build()
        )
        try {
            val input = InputImage.fromBitmap(scaled, 0)
            val detected = poseDetector.process(input).await()
            val segmentation = segmenter.process(input).await()
            val landmarks = detected.toPoseLandmarks()
            val mask = maskFromBuffer(
                segmentation.buffer, segmentation.width, segmentation.height, scaled.width, scaled.height,
            )
            val luma = scaled.toLumaImage()
            val hour = Calendar.getInstance().apply { timeInMillis = capturedAtMillis }.get(Calendar.HOUR_OF_DAY)
            BodyAnalysis.analyze(pose, landmarks, mask, luma, hour, reference)
        } finally {
            poseDetector.close()
            segmenter.close()
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    private fun scaleDown(bitmap: Bitmap): Bitmap {
        val longSide = max(bitmap.width, bitmap.height)
        if (longSide <= MAX_SIDE) return bitmap
        val factor = MAX_SIDE.toFloat() / longSide
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * factor).roundToInt().coerceAtLeast(1),
            (bitmap.height * factor).roundToInt().coerceAtLeast(1),
            true,
        )
    }

    private companion object {
        const val MAX_SIDE = 1280
    }
}
