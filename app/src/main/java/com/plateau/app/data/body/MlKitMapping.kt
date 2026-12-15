package com.plateau.app.data.body

import android.graphics.Bitmap
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseLandmark
import com.plateau.app.domain.body.Landmark
import com.plateau.app.domain.body.LumaImage
import com.plateau.app.domain.body.Point
import com.plateau.app.domain.body.PoseLandmarks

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
