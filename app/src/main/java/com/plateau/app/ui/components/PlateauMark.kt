package com.plateau.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.plateau.app.ui.theme.PlateauTheme

/**
 * Logo di Plateau, variante "Masso in quota": l'altopiano arrotondato con il masso (un'orb sfumata) appoggiato in cima.
 * Disegnato su una griglia 120x120. Leggibile da 16 dp in su.
 */
@Composable
fun PlateauMark(
    modifier: Modifier = Modifier.size(48.dp),
    plateauColor: Color = MaterialTheme.colorScheme.onBackground,
    orbColors: List<Color> = listOf(
        Color.White,
        PlateauTheme.extras.glow1,
        MaterialTheme.colorScheme.primary,
        PlateauTheme.extras.glow2,
    ),
) {
    val shadow = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    Canvas(modifier.semantics { contentDescription = "Plateau" }) {
        val s = size.minDimension / 120f
        // ombra di contatto sotto il masso
        drawOval(shadow, topLeft = Offset(55f * s, 57.4f * s), size = androidx.compose.ui.geometry.Size(26f * s, 5.2f * s))
        // altopiano: trapezio con angoli arrotondati dal tratto
        val plateau = Path().apply {
            moveTo(16f * s, 100f * s); lineTo(42f * s, 64f * s); lineTo(82f * s, 64f * s); lineTo(106f * s, 100f * s); close()
        }
        drawPath(plateau, plateauColor, style = Fill)
        drawPath(plateau, plateauColor, style = Stroke(10f * s, join = StrokeJoin.Round))
        // masso: orb con luce in alto a sinistra
        val center = Offset(68f * s, 42f * s)
        drawCircle(
            brush = Brush.radialGradient(
                0f to orbColors[0], 0.22f to orbColors[1], 0.68f to orbColors[2], 1f to orbColors[3],
                center = Offset(62f * s, 36.5f * s),
                radius = 27f * s,
            ),
            radius = 18f * s,
            center = center,
        )
    }
}
