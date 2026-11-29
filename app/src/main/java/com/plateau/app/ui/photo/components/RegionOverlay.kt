package com.plateau.app.ui.photo.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.plateau.app.domain.model.RegionMetric
import com.plateau.app.domain.service.Box as RegionBox
import com.plateau.app.domain.service.Region
import com.plateau.app.ui.photo.ReportFormat
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Spacing
import java.io.File

/** Simbolo e testo della regione: ▲ crescita significativa, ▼ calo, ≈ dentro il margine (mai solo colore). */
internal fun regionLabel(key: String, metric: RegionMetric): String {
    val name = Region.entries.firstOrNull { it.name == key }?.label ?: key
    val symbol = when {
        !metric.significant -> "≈"
        metric.changePercent > 0 -> "▲"
        else -> "▼"
    }
    return "$symbol $name ${ReportFormat.change(metric.changePercent, (metric.rangeHigh - metric.changePercent))}"
}

/** Foto con un riquadro per regione ([boxes] in frazioni 0..1; chiavi = Region.name). */
@Composable
fun RegionOverlay(imagePath: String, regions: Map<String, RegionMetric>, boxes: Map<String, RegionBox>) {
    val positive = PlateauTheme.extras.progress
    val negative = MaterialTheme.colorScheme.primary
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    fun colorOf(m: RegionMetric): Color = when {
        !m.significant -> neutral
        m.changePercent > 0 -> positive
        else -> negative
    }
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(3f / 4f)) {
        AsyncImage(model = File(imagePath), contentDescription = "Foto analizzata", contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            regions.forEach { (key, metric) ->
                val b = boxes[key] ?: return@forEach
                val topLeft = Offset(b.left * size.width, b.top * size.height)
                val boxSize = Size((b.right - b.left) * size.width, (b.bottom - b.top) * size.height)
                drawRect(colorOf(metric).copy(alpha = 0.25f), topLeft, boxSize)
                drawRect(colorOf(metric), topLeft, boxSize, style = Stroke(width = 2.dp.toPx()))
            }
        }
        regions.forEach { (key, metric) ->
            val b = boxes[key] ?: return@forEach
            val label = regionLabel(key, metric)
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .offset(x = maxWidth * b.left, y = maxHeight * b.top)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), MaterialTheme.shapes.extraSmall)
                    .padding(horizontal = Spacing.xs)
                    .semantics { contentDescription = label }
            )
        }
    }
}
