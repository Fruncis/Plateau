package com.plateau.app.ui.photo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.plateau.app.domain.model.WeakArea
import com.plateau.app.domain.service.ComparisonResult
import com.plateau.app.domain.service.UnavailableReason
import com.plateau.app.domain.service.WeakAreaDetector
import com.plateau.app.ui.photo.components.KcalCard
import com.plateau.app.ui.photo.components.RegionOverlay
import com.plateau.app.ui.photo.components.regionLabel
import com.plateau.app.ui.theme.Spacing

/** Report di una foto: overlay per regione con margine, confidenza, zone carenti e obiettivo kcal. */
@Composable
fun ReportContent(report: PhotoReportUiState.Report, onEnterWeight: () -> Unit, onOpenDiscover: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        when (val c = report.comparison) {
            is ComparisonResult.Unavailable -> Info(
                when (c.reason) {
                    UnavailableReason.NO_PREVIOUS -> "Prima foto di questa posa: è il tuo riferimento. Il confronto arriva con la prossima."
                    UnavailableReason.DIFFERENT_POSE -> "Posa diversa dalla precedente: nessun confronto."
                    UnavailableReason.LOW_QUALITY -> "Foto salvata senza confronto: luce o inquadratura non abbastanza simili alla precedente."
                }
            )
            is ComparisonResult.Available -> {
                val comparison = c.comparison
                if (comparison.regionMetrics.isEmpty()) {
                    Info("Per la posa ${report.pose.label.lowercase()} il confronto è a vista con la sagoma: le misure arrivano solo dalla posa frontale.")
                } else {
                    report.imagePath?.let { RegionOverlay(it, comparison.regionMetrics, report.boxes) }
                    val level = when {
                        comparison.confidence >= 0.85 -> "alta"
                        comparison.confidence >= 0.7 -> "media"
                        else -> "bassa"
                    }
                    Text("Confidenza $level (${Math.round(comparison.confidence * 100)}%)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    comparison.regionMetrics.forEach { (key, m) ->
                        Text(regionLabel(key, m), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Text("Stime da foto, non misure: il margine indica l'incertezza.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (report.weakAreas.isNotEmpty()) {
            Text("Zone da curare", style = MaterialTheme.typography.titleLarge)
            report.weakAreas.forEach { WeakAreaRow(it, onOpenDiscover) }
        }
        KcalCard(report.kcal, onEnterWeight)
    }
}

@Composable
private fun WeakAreaRow(area: WeakArea, onOpenDiscover: (String) -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            val name = com.plateau.app.domain.service.Region.entries.firstOrNull { it.name == area.regionName }?.label ?: area.regionName
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(area.suggestion, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            WeakAreaDetector.muscleOf(area)?.let { muscle ->
                TextButton(onClick = { onOpenDiscover(muscle) }) { Text("Vedi esercizi in Scopri") }
            }
        }
    }
}

@Composable
private fun Info(text: String) = Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(Spacing.lg))
}
