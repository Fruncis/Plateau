package com.plateau.app.domain.body

/**
 * Sagoma sintetica 200x400 vista di fronte, simmetrica rispetto a x = 100.
 * Larghezze attese: spalle e petto 81, vita 51, anche 61, braccia 15, cosce e polpacci 25, altezza 321.
 */
object TestSilhouette {
    const val W = 200
    const val H = 400

    class Scene(val pose: PoseLandmarks, val mask: BodyMask, val luma: LumaImage)

    /**
     * [leftArmExtra]: pixel in più a destra del braccio sinistro (lato destro dell'immagine).
     * [leftShoulderDy]: abbassa il landmark della spalla sinistra. [dy]: sposta tutto in verticale.
     * [darkLeftHalf]: luma 0.1 per x < 100. [background]: luma dello sfondo (default uguale al corpo, 0.5).
     * [joinLegs]: riempie lo spazio tra le gambe (cosce e polpacci che si toccano).
     * [armsTouchChest]: riempie lo spazio tra braccia e petto (braccia attaccate al busto all'altezza del petto).
     */
    fun build(
        leftArmExtra: Int = 0, leftShoulderDy: Int = 0, dy: Int = 0, darkLeftHalf: Boolean = false, background: Float = 0.5f,
        joinLegs: Boolean = false, armsTouchChest: Boolean = false,
    ): Scene {
        val v = FloatArray(W * H)
        fun fill(x0: Int, x1: Int, y0: Int, y1: Int) {
            for (y in (y0 + dy).coerceAtLeast(0)..(y1 + dy).coerceAtMost(H - 1)) for (x in x0..x1) v[y * W + x] = 1f
        }
        fill(90, 110, 40, 69)     // testa
        fill(60, 140, 70, 129)    // spalle e petto
        fill(75, 125, 130, 169)   // vita
        fill(70, 130, 170, 209)   // anche
        fill(40, 54, 72, 200)     // braccio destro (sinistra immagine)
        fill(146, 160 + leftArmExtra, 72, 200) // braccio sinistro
        fill(72, 96, 210, 360)    // gamba destra
        fill(104, 128, 210, 360)  // gamba sinistra
        if (joinLegs) fill(97, 103, 210, 360)
        if (armsTouchChest) { fill(55, 59, 72, 129); fill(141, 145, 72, 129) }

        fun p(x: Int, y: Int) = Point(x.toFloat(), (y + dy).toFloat())
        val points = mapOf(
            Landmark.NOSE to p(100, 55),
            Landmark.RIGHT_SHOULDER to p(60, 75), Landmark.LEFT_SHOULDER to p(140, 75 + leftShoulderDy),
            Landmark.RIGHT_ELBOW to p(44, 140), Landmark.LEFT_ELBOW to p(156, 140),
            Landmark.RIGHT_WRIST to p(47, 195), Landmark.LEFT_WRIST to p(153, 195),
            Landmark.RIGHT_HIP to p(78, 190), Landmark.LEFT_HIP to p(122, 190),
            Landmark.RIGHT_KNEE to p(84, 280), Landmark.LEFT_KNEE to p(116, 280),
            Landmark.RIGHT_ANKLE to p(84, 350), Landmark.LEFT_ANKLE to p(116, 350),
            Landmark.RIGHT_HEEL to p(84, 358), Landmark.LEFT_HEEL to p(116, 358),
        )
        val luma = FloatArray(W * H) { i ->
            when {
                v[i] < 0.5f -> background
                darkLeftHalf && i % W < 100 -> 0.1f
                else -> 0.5f
            }
        }
        return Scene(
            PoseLandmarks(points, Landmark.entries.associateWith { 1f }),
            BodyMask(W, H, v),
            LumaImage(W, H, luma),
        )
    }

    fun result(pose: CapturePose = CapturePose.FRONT, hourOfDay: Int = 9): BodyAnalysisResult {
        val s = build()
        return BodyAnalysis.analyze(pose, s.pose, s.mask, s.luma, hourOfDay, null)!!
    }
}
