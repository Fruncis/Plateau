package com.plateau.app.ui.plans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.data.local.entity.Plan
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Spacing

/** Bozza in attesa: per una rotazione mostra gli esercizi cambiati; "Attiva" o "Scarta". */
@Composable
fun DraftReviewCard(review: DraftReview, onActivate: () -> Unit, onDiscard: () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(review.plan.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            if (review.plan.origin == "rotated") {
                Text(
                    if (review.changes.isEmpty()) "Nessun esercizio sostituito" else "Esercizi nuovi per il prossimo ciclo:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                review.changes.forEach { (old, new) ->
                    Text("$old → $new", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            } else {
                Text("Bozza", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TextButton(onClick = onActivate) { Text("Attiva") }
                TextButton(onClick = onDiscard) { Text("Scarta") }
            }
        }
    }
}

private val PreviewReview = DraftReview(
    Plan("d", "Forza (rotazione)", 2, "BULK", 0, "draft", "rotated", "p", 0, 0),
    listOf("Press manubri panca piana" to "Push-up", "Curl manubri" to "Hammer curl")
)

@Preview(name = "Bozza scuro")
@Composable
private fun DraftDark() = PlateauTheme(darkTheme = true) { DraftReviewCard(PreviewReview, {}, {}) }

@Preview(name = "Bozza chiaro")
@Composable
private fun DraftLight() = PlateauTheme(darkTheme = false) { DraftReviewCard(PreviewReview, {}, {}) }
