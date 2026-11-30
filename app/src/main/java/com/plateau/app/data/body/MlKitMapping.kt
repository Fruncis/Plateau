package com.plateau.app.data.body

import android.graphics.Bitmap
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseLandmark
import com.plateau.app.domain.body.BodyMask
import com.plateau.app.domain.body.Landmark
import com.plateau.app.domain.body.LumaImage
import com.plateau.app.domain.body.Point
import com.plateau.app.domain.body.PoseLandmarks
import java.nio.ByteBuffer

internal val landmarkMap: Map<Landmark, Int> = mapOf(
    Landmark.NOSE to PoseLandmark.NOSE,
    Landmark.LEFT_SHOULDER to PoseLandmark.LEFT_SHOULDER,
    Landmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_SHOULDER,
    Landmark.LEFT_ELBOW to PoseLandmark.LEFT_ELBOW,
    Landmark.RIGHT_ELBOW to PoseLandmark.RIGHT_ELBOW,
    Landmark.LEFT_WRIST to PoseLandmark.LEFT_WRIST,
    Landmark.RIGHT_WRIST to PoseLandmark.RIGHT_WRIST,
    Landmark.LEFT_HIP to PoseLandmark.LEFT_HIP,
    Landmark.RIGHT_HIP to PoseLandmark.RIGHT_HIP,
    Landmark.LEFT_KNEE to PoseLandmark.LEFT_KNEE,
    Landmark.RIGHT_KNEE to PoseLandmark.RIGHT_KNEE,
    Landmark.LEFT_ANKLE to PoseLandmark.LEFT_ANKLE,
    Landmark.RIGHT_ANKLE to PoseLandmark.RIGHT_ANKLE,
    Landmark.LEFT_HEEL to PoseLandmark.LEFT_HEEL,
    Landmark.RIGHT_HEEL to PoseLandmark.RIGHT_HEEL,
)

/** Landmark ML Kit -> dominio; inFrameLikelihood diventa visibility. */
internal fun Pose.toPoseLandmarks(): PoseLandmarks {
    val points = HashMap<Landmark, Point>()
    val visibility = HashMap<Landmark, Float>()
    for ((landmark, type) in landmarkMap) {
        val l = getPoseLandmark(type) ?: continue
        points[landmark] = Point(l.position.x, l.position.y)
        visibility[landmark] = l.inFrameLikelihood
    }
    return PoseLandmarks(points, visibility)
}

internal fun Bitmap.toLumaImage(): LumaImage {
    val pixels = IntArray(width * height)
    getPixels(pixels, 0, width, 0, 0, width, height)
    return argbToLuma(pixels, width, height)
}

/** Buffer di confidenze float (riga per riga) di maskWidth x maskHeight, riportato a width x height per nearest neighbour. */
internal fun maskFromBuffer(buffer: ByteBuffer, maskWidth: Int, maskHeight: Int, width: Int, height: Int): BodyMask {
    val floats = buffer.duplicate().order(buffer.order()).rewind().let { (it as ByteBuffer).asFloatBuffer() }
    val values = FloatArray(width * height)
    for (y in 0 until height) {
        val sy = (y * maskHeight / height).coerceIn(0, maskHeight - 1)
        for (x in 0 until width) {
            val sx = (x * maskWidth / width).coerceIn(0, maskWidth - 1)
            values[y * width + x] = floats.get(sy * maskWidth + sx)
        }
    }
    return BodyMask(width, height, values)
}
