package com.plateau.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as GeoSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Spacing
import com.plateau.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch

/**
 * Barra di progresso del brand: la traccia si riempie con la sfumatura Alba e in punta c'è il masso (l'orb),
 * che ROTOLA mentre avanza: ruota di quanto ha percorso, così il movimento si vede anche a velocità basse.
 * - Alla prima apparizione cresce da 0 al valore (Motion.Duration.extraLong, decelerate).
 * - A ogni aumento avanza con la stessa curva; a ogni calo torna indietro più in fretta.
 * - Quando arriva al 100% il masso fa un pop e manda un anello di luce: è arrivato sul plateau.
 */
@Composable
fun PlateauProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val target = progress.coerceIn(0f, 1f)
    val extras = PlateauTheme.extras
    val primary = MaterialTheme.colorScheme.primary
    val reduced = rememberReducedMotion()

    val p = remember { Animatable(0f) }
    val pop = remember { Animatable(0f) }  // 0..1, anello e rimbalzo all'arrivo
    var lastTarget by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(target) {
        val growing = target >= lastTarget
        lastTarget = target
        if (reduced) { p.snapTo(target); return@LaunchedEffect }
        launch {
            p.animateTo(
                target,
                if (growing) tween(Motion.Duration.extraLong, easing = Motion.Easing.decelerate)
                else tween(Motion.Duration.medium, easing = Motion.Easing.accelerate),
            )
            if (target >= 1f) { pop.snapTo(0f); pop.animateTo(1f, tween(Motion.Duration.extraLong, easing = Motion.Easing.decelerate)) }
        }
    }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(OrbSize + 8.dp)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(target, 0f..1f) },
    ) {
        Canvas(Modifier.matchParentSize()) {
            val orbR = OrbSize.toPx() / 2f
            val trackH = TrackHeight.toPx()
            val cy = size.height / 2f
            val left = orbR
            val right = size.width - orbR
            val tipX = left + (right - left) * p.value

            // traccia
            drawRoundRect(extras.glassChip, Offset(0f, cy - trackH / 2), GeoSize(size.width, trackH), CornerRadius(trackH / 2))
            // riempimento con la sfumatura del brand
            if (p.value > 0f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(extras.glow1, primary, extras.glow2), startX = 0f, endX = tipX + orbR),
                    topLeft = Offset(0f, cy - trackH / 2),
                    size = GeoSize(tipX, trackH),
                    cornerRadius = CornerRadius(trackH / 2),
                )
            }
            // anello di luce all'arrivo
            if (pop.value in 0.001f..0.999f) {
                drawCircle(
                    color = extras.glow2.copy(alpha = (1f - pop.value) * 0.6f),
                    radius = orbR * (1f + pop.value * 1.4f),
                    center = Offset(tipX, cy),
                    style = Stroke(width = 3.dp.toPx() * (1f - pop.value)),
                )
            }
            // masso: rimbalzo all'arrivo + rotazione pari alla distanza percorsa (angolo = arco / raggio)
            val bounce = 1f + 0.22f * kotlin.math.sin(Math.PI.toFloat() * pop.value) * (1f - pop.value)
            val r = orbR * bounce
            val angle = Math.toDegrees(((tipX - left) / orbR).toDouble()).toFloat()
            drawCircle(Color.Black.copy(alpha = 0.10f), r, Offset(tipX, cy + 2.dp.toPx())) // ombra di contatto
            drawCircle(
                brush = Brush.radialGradient(
                    0f to lerp(extras.glow1, Color.White, 0.95f), 0.25f to extras.glow1, 0.7f to primary, 1f to extras.glow2,
                    center = Offset(tipX - r * 0.3f, cy - r * 0.35f), radius = r * 1.5f,
                ),
                radius = r, center = Offset(tipX, cy),
            )
            // segno sulla superficie: è lui che mostra la rotazione
            rotate(angle, pivot = Offset(tipX, cy)) {
                drawCircle(Color.White.copy(alpha = 0.85f), r * 0.16f, Offset(tipX + r * 0.52f, cy))
                drawCircle(Color.White.copy(alpha = 0.35f), r * 0.10f, Offset(tipX - r * 0.5f, cy + r * 0.2f))
            }
        }
    }
}

private val OrbSize = 26.dp
private val TrackHeight = 12.dp

@Composable
private fun ProgressSample() = GlowBackdrop {
    var v by remember { mutableFloatStateOf(0.25f) }
    Column(Modifier.padding(Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        Text("Serie 3 di 12", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        PlateauProgressBar(v)
        PlateauButton("Completa serie", onClick = { v = if (v >= 1f) 0.25f else (v + 0.25f) }, modifier = Modifier.fillMaxWidth())
    }
}

@Preview(name = "Scuro", widthDp = 380, heightDp = 220) @Composable private fun ProgressDarkPreview() = PlateauTheme(darkTheme = true) { ProgressSample() }
@Preview(name = "Chiaro", widthDp = 380, heightDp = 220) @Composable private fun ProgressLightPreview() = PlateauTheme(darkTheme = false) { ProgressSample() }
