package com.plateau.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

/**
 * Passi di un processo. Gli step già raggiunti si toccano per tornarci; lo step corrente è evidenziato;
 * uno step con un errore ha il segno "!" (non solo il colore).
 */
@Composable
fun StepIndicator(
    labels: List<String>,
    current: Int,
    reachable: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    errorSteps: Set<Int> = emptySet()
) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEachIndexed { i, label ->
            val isCurrent = i == current
            val done = i < current && i !in errorSteps
            val enabled = i <= reachable && !isCurrent
            val state = when {
                i in errorSteps -> "da correggere"
                isCurrent -> "in corso"
                done -> "completato"
                else -> "da fare"
            }
            Surface(
                onClick = { onSelect(i) },
                enabled = enabled,
                shape = MaterialTheme.shapes.small,
                color = if (isCurrent) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.background,
                border = if (isCurrent) BorderStroke(Size.chartLine, MaterialTheme.colorScheme.primary)
                else BorderStroke(Size.chartGrid, MaterialTheme.colorScheme.outline),
                modifier = Modifier.semantics { contentDescription = "Passo ${i + 1}, $label, $state" }
            ) {
                Row(Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(Spacing.lg), contentAlignment = Alignment.Center) {
                        when {
                            i in errorSteps -> Icon(Icons.Filled.PriorityHigh, null, tint = MaterialTheme.colorScheme.error)
                            done -> Icon(Icons.Filled.Check, null, tint = PlateauTheme.extras.progressText)
                            else -> Text("${i + 1}", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (i <= reachable) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** Errore che si risolve in un altro step: messaggio e tasto che porta lì. */
@Composable
fun StepErrorCard(message: String, actionLabel: String, modifier: Modifier = Modifier, onAction: () -> Unit) {
    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium,
        border = BorderStroke(Size.chartGrid, MaterialTheme.colorScheme.error)) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Icon(Icons.Filled.PriorityHigh, contentDescription = "Errore", tint = MaterialTheme.colorScheme.error)
                Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Preview(name = "Step scuro")
@Composable
private fun StepsDark() = PlateauTheme(darkTheme = true) {
    StepIndicator(listOf("Giorni", "Minuti", "Gruppi", "Anteprima"), current = 3, reachable = 3, onSelect = {}, errorSteps = setOf(2))
}

@Preview(name = "Step chiaro")
@Composable
private fun StepsLight() = PlateauTheme(darkTheme = false) {
    Column { StepIndicator(listOf("Giorni", "Minuti", "Gruppi"), current = 1, reachable = 1, onSelect = {}); StepErrorCard("Manca qualcosa", "Vai allo step") {} }
}
