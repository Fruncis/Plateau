package com.plateau.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.plateau.app.ui.theme.PlateauTheme

/**
 * Campo di luce del brand: sfondo della schermata con tre aloni sfumati (glow1, glow2, glow3) dietro i contenuti.
 * Usa gradienti radiali già sfumati, non Modifier.blur: costa poco e funziona su tutte le versioni di Android.
 */
@Composable
fun GlowBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val extras = PlateauTheme.extras
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Canvas(Modifier.matchParentSize()) {
            fun glow(color: Color, cx: Float, cy: Float, r: Float) = drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = extras.glowAlpha), color.copy(alpha = 0f)),
                    center = Offset(size.width * cx, size.height * cy),
                    radius = size.width * r,
                ),
                radius = size.width * r,
                center = Offset(size.width * cx, size.height * cy),
            )
            glow(extras.glow1, 0.05f, 0.18f, 0.75f)
            glow(extras.glow2, 0.95f, 0.30f, 0.70f)
            glow(extras.glow3, 0.50f, 0.55f, 0.60f)
        }
        content()
    }
}
