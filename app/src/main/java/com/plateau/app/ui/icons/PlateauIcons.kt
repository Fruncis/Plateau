package com.plateau.app.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Icone al tratto di Plateau: griglia 24, tratto 2, estremità e giunzioni tonde (come la brand identity).
 * Si colorano con il `tint` di Icon. Non mescolarle con le icone Material piene.
 */
object PlateauIcons {
    val Home by lazy { line("Home", "M4 11l8-6 8 6v8a1 1 0 0 1-1 1h-4v-5h-6v5H5a1 1 0 0 1-1-1z") }
    val Lift by lazy { line("Lift", "M6 7v10M18 7v10M3 10v4M21 10v4M6 12h12") }
    val Plan by lazy { line("Plan", "M6 3h9l3 3v15H6zM9 10h6M9 14h6M9 18h3") }
    val Search by lazy { line("Search", circle(11f, 11f, 6f) + "M20 20l-4-4") }
    val Trend by lazy { line("Trend", "M3 17l6-6 4 4 8-8M15 7h6v6") }
    val Camera by lazy { line("Camera", "M4 8h3l2-3h6l2 3h3v11H4z" + circle(12f, 13f, 3.5f)) }
    val Plus by lazy { line("Plus", "M12 5v14M5 12h14") }
    val Minus by lazy { line("Minus", "M5 12h14") }
    val Back by lazy { line("Back", "M15 6l-6 6 6 6") }
    val Chevron by lazy { line("Chevron", "M9 6l6 6-6 6") }
    val More by lazy { line("More", circle(5f, 12f, 1f) + circle(12f, 12f, 1f) + circle(19f, 12f, 1f)) }
    val Filter by lazy { line("Filter", "M4 6h16M7 12h10M10 18h4") }
    val Timer by lazy { line("Timer", circle(12f, 13f, 7f) + "M12 10v3l2 2M10 3h4") }
    val Flame by lazy { line("Flame", "M12 3c1 4 6 6 6 11a6 6 0 0 1-12 0c0-3 2-5 3-7 0 2 1 3 2 3 0-3 1-5 1-7z") }
    val Bolt by lazy { line("Bolt", "M13 2L4 14h7l-1 8 10-13h-7z") }
    val Check by lazy { line("Check", "M5 12l5 5 9-10") }
    val Trash by lazy { line("Trash", "M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3") }
    val Info by lazy { line("Info", circle(12f, 12f, 9f) + "M12 11v5M12 8h.01") }
    val Bulb by lazy { line("Bulb", "M9 18h6M10 21h4M12 3a6 6 0 0 0-3.5 10.9c.6.4 1 1.1 1 1.8V16h5v-.3c0-.7.4-1.4 1-1.8A6 6 0 0 0 12 3z") }
    val Scale by lazy { line("Scale", "M8 4h8a4 4 0 0 1 4 4v8a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4V8a4 4 0 0 1 4-4zM9 9.5a4 4 0 0 1 6 0L12 12") }
    val Moon by lazy { line("Moon", "M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z") }
    val User by lazy { line("User", circle(12f, 8f, 4f) + "M4 20c1.5-4 4.5-6 8-6s6.5 2 8 6") }
    val CameraSwitch by lazy { line("CameraSwitch", "M4 12a8 8 0 0 1 14-5.3M20 12a8 8 0 0 1-14 5.3M18 3v4h-4M6 21v-4h4") }
    val Close by lazy { line("Close", "M6 6l12 12M18 6L6 18") }
    val Exclaim by lazy { line("Exclaim", "M12 6v8M12 18h.01") }

    // Controlli dello scatto (id di CaptureQuality.checks)
    val Framing by lazy { line("Framing", "M4 8V4h4M16 4h4v4M20 16v4h-4M8 20H4v-4" + circle(12f, 9f, 2f) + "M9 17v-1a3 3 0 0 1 6 0v1") }
    val Distance by lazy { line("Distance", "M3 12h18M7 8l-4 4 4 4M17 8l4 4-4 4") }
    val Sun by lazy { line("Sun", circle(12f, 12f, 4f) + "M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4") }
    val Exposure by lazy { line("Exposure", "M6 3h12a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3zM3 21L21 3M6 8h4M8 6v4M14 16h4") }
    val Shadow by lazy { line("Shadow", circle(12f, 12f, 8f) + "M12 4v16M12 8l4-3M12 12l7-4M12 16l7-2") }
    val Clock by lazy { line("Clock", circle(12f, 12f, 9f) + "M12 7v5l3 2") }
    val Gallery by lazy { line("Gallery", "M4 5h16v14H4z" + circle(9f, 10f, 1.5f) + "M4 17l5-5 4 4 3-3 4 4") }
    val Hand by lazy { line("Hand", "M8 13V5a1.5 1.5 0 0 1 3 0v6M11 11V4a1.5 1.5 0 0 1 3 0v7M14 11V5a1.5 1.5 0 0 1 3 0v7M17 12V8a1.5 1.5 0 0 1 3 0v6a7 7 0 0 1-7 7h-1a7 7 0 0 1-5.6-2.8L4 15a1.5 1.5 0 0 1 2.4-1.8L8 15") }
    val Swap by lazy { line("Swap", "M5 8h13l-3-3M19 16H6l3 3") }

    // Muscoli: sagome semplici da mettere dentro l'OrbIcon
    val Chest by lazy { line("Chest", "M3 7.5C5 5 9 5 12 7c3-2 7-2 9 .5v4.5c-1 3-4 4.5-7 3.5-1-.3-1.6-1-2-1.8-.4.8-1 1.5-2 1.8-3 1-6-.5-7-3.5zM12 7v7") }
    val Arm by lazy { line("Arm", "M5 19c0-5 2-8 5-9l1-4 3 1-1 4c3 0 6 2 6 6v2z") }
    val Shoulder by lazy { line("Shoulder", "M4 15a8 8 0 0 1 16 0M8 15v5M16 15v5M9 9.5a4 4 0 0 1 6 0") }
    val Calf by lazy { line("Calf", "M10 3c-1 4-1 7 0 10l-1 7h7l-1-3c1-4 1-9-1-14") }
    val Leg by lazy { line("Leg", "M9 3v8l-2 9h4l2-7 1 7h4l-2-9V3") }
    val BackMuscle by lazy { line("BackMuscle", "M12 3v18M6 6c2 1 4 1 6 0 2 1 4 1 6 0l-1 8c-1 3-3 5-5 6-2-1-4-3-5-6z") }
    val Core by lazy { line("Core", "M8 4h8v16H8zM8 9h8M8 14h8M12 4v16") }

    /** Sagoma del corpo per le cornici delle foto guidate (60 × 90). */
    val BodyOutline by lazy {
        line(
            "BodyOutline",
            circle(30f, 12f, 8f) + "M14 30c4-6 28-6 32 0l4 22M14 30l-4 22M20 28l2 30-3 28M40 28l-2 30 3 28M22 58h16",
            viewportWidth = 60f, viewportHeight = 90f, stroke = 1.6f,
        )
    }

    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

    private fun line(
        name: String,
        pathData: String,
        viewportWidth: Float = 24f,
        viewportHeight: Float = 24f,
        stroke: Float = 2f,
    ): ImageVector = ImageVector.Builder(
        name = "Plateau.$name",
        defaultWidth = 24.dp,
        defaultHeight = (24f * viewportHeight / viewportWidth).dp,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
    ).addPath(
        pathData = addPathNodes(pathData),
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = stroke,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
}
