package com.plateau.app.data.ml

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.plateau.app.domain.service.BlobCounter
import com.plateau.app.domain.service.BodyAnalysis
import com.plateau.app.domain.service.BodyAnalyzer
import com.plateau.app.domain.service.BooleanMask
import com.plateau.app.domain.service.Landmark
import com.plateau.app.domain.service.Point
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton

/** Pose detection e selfie segmentation di ML Kit (modelli inclusi nell'app: tutto on-device, offline). */
@Singleton
class MlKitBodyAnalyzer @Inject constructor() : BodyAnalyzer {
    private val poseDetector by lazy {
        PoseDetection.getClient(PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.SINGLE_IMAGE_MODE).build())
    }
    private val segmenter by lazy {
        Segmentation.getClient(SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build())
    }

    override suspend fun analyze(bitmap: Bitmap): BodyAnalysis = withContext(Dispatchers.Default) {
        val image = InputImage.fromBitmap(bitmap, 0)
        val pose = poseDetector.process(image).await()
        if (pose.allPoseLandmarks.isEmpty()) return@withContext BodyAnalysis.NoPerson
        val seg = segmenter.process(image).await()
        val w = seg.width
        val h = seg.height
        val buffer = seg.buffer.order(ByteOrder.nativeOrder())
        buffer.rewind()
        val data = BooleanArray(w * h) { buffer.float > MASK_THRESHOLD }
        val mask = BooleanMask(w, h, data)
        if (BlobCounter.countBlobs(mask) > 1) return@withContext BodyAnalysis.MultiplePeople

        // La maschera può avere dimensioni diverse dall'immagine: i landmark vengono riportati nella sua scala.
        val sx = w.toFloat() / bitmap.width
        val sy = h.toFloat() / bitmap.height
        val landmarks = MAPPING.mapNotNull { (ours, mlkit) ->
            pose.getPoseLandmark(mlkit)?.let { ours to it }
        }.toMap()
        val main = landmarks.filterKeys { it in MAIN }
        if (main.size < MAIN.size) return@withContext BodyAnalysis.LowConfidence
        val confidence = main.values.map { it.inFrameLikelihood.toDouble() }.average()
        if (confidence < MIN_CONFIDENCE) return@withContext BodyAnalysis.LowConfidence
        BodyAnalysis.Success(
            landmarks = landmarks.mapValues { (_, lm) -> Point(lm.position.x * sx, lm.position.y * sy) },
            mask = mask,
            poseConfidence = confidence,
            bodyHeightFraction = BlobCounter.heightFraction(mask)
        )
    }

    private companion object {
        const val MASK_THRESHOLD = 0.5f
        const val MIN_CONFIDENCE = 0.5
        val MAPPING = listOf(
            Landmark.LEFT_SHOULDER to PoseLandmark.LEFT_SHOULDER, Landmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_SHOULDER,
            Landmark.LEFT_ELBOW to PoseLandmark.LEFT_ELBOW, Landmark.RIGHT_ELBOW to PoseLandmark.RIGHT_ELBOW,
            Landmark.LEFT_WRIST to PoseLandmark.LEFT_WRIST, Landmark.RIGHT_WRIST to PoseLandmark.RIGHT_WRIST,
            Landmark.LEFT_HIP to PoseLandmark.LEFT_HIP, Landmark.RIGHT_HIP to PoseLandmark.RIGHT_HIP,
            Landmark.LEFT_KNEE to PoseLandmark.LEFT_KNEE, Landmark.RIGHT_KNEE to PoseLandmark.RIGHT_KNEE,
            Landmark.LEFT_ANKLE to PoseLandmark.LEFT_ANKLE, Landmark.RIGHT_ANKLE to PoseLandmark.RIGHT_ANKLE
        )
        val MAIN = setOf(Landmark.LEFT_SHOULDER, Landmark.RIGHT_SHOULDER, Landmark.LEFT_HIP, Landmark.RIGHT_HIP)
    }
}
