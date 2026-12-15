package com.plateau.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.rememberReducedMotion
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

// Percorso del centro del masso sulla griglia 120x120 del logo: dal pendio, oltre lo spigolo, fino al posto in cima
private val RollPath = listOf(Offset(12f, 78f), Offset(30f, 50f), Offset(68f, 42f))
private const val OrbRadius = 18f

private fun pointAt(t: Float): Offset {
    val a = RollPath[0]; val b = RollPath[1]; val c = RollPath[2]
    val l1 = hypot(b.x - a.x, b.y - a.y); val l2 = hypot(c.x - b.x, c.y - b.y)
    val d = t * (l1 + l2)
    return if (d <= l1) a + (b - a) * (d / l1) else b + (c - b) * ((d - l1) / l2)
}

/**
 * Splash: il masso rotola su per il pendio e si posa sull'altopiano (500 ms, decelerate), poi lo splash dissolve sulla
 * Home (250 ms). Il masso ruota esattamente di quanto ha percorso: un segno chiaro sulla superficie lo rende visibile.
 * Con movimento ridotto il logo appare già fermo in cima e lo splash sparisce subito.
 */
@Composable
fun SplashOverlay(onFinished: () -> Unit) {
    val reduced = rememberReducedMotion()
    val roll = remember { Animatable(if (reduced) 1f else 0f) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        if (!reduced) {
            roll.animateTo(1f, tween(Motion.Duration.extraLong, easing = Motion.Easing.decelerate))
            fade.animateTo(0f, Motion.exit(Motion.Duration.medium))
        }
        onFinished()
    }
    val bg = MaterialTheme.colorScheme.background
    val plateauColor = MaterialTheme.colorScheme.onBackground
    val orbColors = listOf(Color.White, PlateauTheme.extras.glow1, MaterialTheme.colorScheme.primary, PlateauTheme.extras.glow2)
    val shadow = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.background(bg).semantics { contentDescription = "Plateau" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(Size.emptyArt)) {
            val s = size.minDimension / 120f
            val t = roll.value
            val plateau = Path().apply {
                moveTo(16f * s, 100f * s); lineTo(42f * s, 64f * s); lineTo(82f * s, 64f * s); lineTo(106f * s, 100f * s); close()
            }
            drawPath(plateau, plateauColor, style = Fill)
            drawPath(plateau, plateauColor, style = Stroke(10f * s, join = StrokeJoin.Round))
            // l'ombra di contatto compare solo quando il masso è sopra l'altopiano
            if (t > 0.8f) drawOval(
                shadow.copy(alpha = shadow.alpha * ((t - 0.8f) / 0.2f)),
                topLeft = Offset(55f * s, 57.4f * s), size = androidx.compose.ui.geometry.Size(26f * s, 5.2f * s),
            )
            val c = pointAt(t) * s
            drawCircle(
                brush = Brush.radialGradient(
                    0f to orbColors[0], 0.22f to orbColors[1], 0.68f to orbColors[2], 1f to orbColors[3],
                    center = c + Offset(-6f * s, -5.5f * s),
                    radius = 27f * s,
                ),
                radius = OrbRadius * s,
                center = c,
            )
            // segno della rotazione: angolo = strada percorsa / raggio
            val travelled = t * (hypot(18f, 28f) + hypot(38f, 8f))
            val angle = travelled / OrbRadius
            val mark = c + Offset(cos(angle), sin(angle)) * (OrbRadius * 0.55f * s)
            if (t < 1f) drawCircle(Color.White.copy(alpha = 0.7f * (1f - t)), radius = 2.5f * s, center = mark)
        }
    }
}

@Preview(name = "Splash · scuro", widthDp = 380, heightDp = 820)
@Composable
private fun SplashDarkPreview() = PlateauTheme(darkTheme = true) { SplashOverlay {} }

@Preview(name = "Splash · chiaro", widthDp = 380, heightDp = 820)
@Composable
private fun SplashLightPreview() = PlateauTheme(darkTheme = false) { SplashOverlay {} }
