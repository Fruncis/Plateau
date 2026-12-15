package com.plateau.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.domain.service.RestTimer
import com.plateau.app.ui.theme.NumberSmall
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import kotlinx.coroutines.delay
import java.time.Instant

/** Spazio in più in fondo alle schermate con la tab bar quando la barra "Allenamento in corso" è visibile. */
val LocalWorkoutBarInset = androidx.compose.runtime.compositionLocalOf { 0.dp }

/** Spazio da lasciare in fondo alle schede: tab bar, barra dell'allenamento e tasti di sistema (alti con i 3 tasti). */
@Composable
fun tabBarInset(): androidx.compose.ui.unit.Dp = Size.tabBarHeight + LocalWorkoutBarInset.current +
    androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/**
 * Barra "Allenamento in corso" sopra la tab bar: orb del muscolo, giorno ed esercizio, a destra il recupero che
 * scende (o "In corso"). Tocco → torna alla Sessione.
 */
@Composable
fun ActiveWorkoutBar(
    dayLabel: String,
    exercise: Int,
    total: Int,
    exerciseName: String,
    muscleId: String,
    restEndsAt: Instant?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var remaining by remember(restEndsAt) { mutableIntStateOf(restEndsAt?.let { RestTimer.remainingSeconds(Instant.now(), it) } ?: 0) }
    LaunchedEffect(restEndsAt) {
        val end = restEndsAt ?: return@LaunchedEffect
        while (true) {
            remaining = RestTimer.remainingSeconds(Instant.now(), end)
            if (remaining == 0) break
            delay(1000)
        }
    }
    val (icon, tone) = muscleIcon(muscleId)
    GlassCard(
        modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
        onClick = onClick,
        onClickLabel = "Torna all'allenamento",
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            OrbIcon(icon, tone = tone, size = Size.orbSmall)
            Column(Modifier.weight(1f)) {
                Text("$dayLabel · $exercise di $total", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                Text(exerciseName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (remaining > 0) {
                    Text("%d:%02d".format(remaining / 60, remaining % 60), style = NumberSmall, color = MaterialTheme.colorScheme.primary)
                    Text("recupero", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("In corso", style = NumberSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

/** Dialogo a una scelta piena ([confirm], la più sicura) e una in rosso ([dismiss]), uno sotto l'altro. */
@Composable
fun PlateauConfirmDialog(text: String, confirm: String, onConfirm: () -> Unit, dismiss: String, onDismiss: () -> Unit, onDismissRequest: () -> Unit = onConfirm) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.extraLarge,
        text = { Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface) },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                PlateauButton(confirm, onClick = onConfirm, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = onDismiss) { Text(dismiss, color = MaterialTheme.colorScheme.error) }
            }
        },
    )
}

@Composable
private fun BarSamples() = Box(Modifier.background(MaterialTheme.colorScheme.background).padding(vertical = Spacing.lg)) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        ActiveWorkoutBar("Full body A", 2, 5, "Press manubri panca piana", "chest", Instant.now().plusSeconds(72), {})
        ActiveWorkoutBar("Full body A", 2, 5, "Press manubri panca piana", "chest", null, {})
    }
}

@Preview(name = "Barra allenamento · chiaro", widthDp = 380)
@Composable
private fun ActiveWorkoutBarLight() = PlateauTheme(darkTheme = false) { BarSamples() }

@Preview(name = "Barra allenamento · scuro", widthDp = 380)
@Composable
private fun ActiveWorkoutBarDark() = PlateauTheme(darkTheme = true) { BarSamples() }
