package com.plateau.app.ui.importreview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.domain.service.ImportResult
import com.plateau.app.domain.service.ParsedSet
import com.plateau.app.domain.service.ParsedWorkout
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.EmptyState
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.GlowMood
import com.plateau.app.ui.components.MuscleChip
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.it
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.NumberMedium
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

@Composable
fun ImportReviewRoute(
    viewModel: ImportReviewViewModel,
    input: String,
    onCancel: () -> Unit,
    onImported: () -> Unit
) {
    LaunchedEffect(input) { viewModel.parseImportText(input) }
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(state.imported) {
        if (state.imported) onImported()
    }
    ImportReviewContent(
        state = state,
        onDismissUnmatched = viewModel::onDismissUnmatched,
        onConfirm = viewModel::onConfirmImport,
        onCancel = onCancel
    )
}

@Composable
fun ImportReviewScreen(
    viewModel: ImportReviewViewModel,
    result: ImportResult,
    onCancel: () -> Unit,
    onImported: () -> Unit
) {
    LaunchedEffect(result) { viewModel.setImportResult(result) }
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(state.imported) {
        if (state.imported) onImported()
    }
    ImportReviewContent(
        state = state,
        onDismissUnmatched = viewModel::onDismissUnmatched,
        onConfirm = viewModel::onConfirmImport,
        onCancel = onCancel
    )
}

@Composable
private fun ImportReviewContent(
    state: ImportReviewUiState,
    onDismissUnmatched: (Int) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    GlowBackdrop(mood = GlowMood.Day) {
        Column(Modifier.fillMaxSize().padding(top = top + Spacing.sm, bottom = bottom + Spacing.sm)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(PlateauIcons.Back, contentDescription = "Indietro", onClick = onCancel)
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        ScreenHeader(eyebrow = "Importa", title = "Rivedi la", accent = "scheda")
                        Text("Controlla esercizi e serie prima di salvarli.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                itemsIndexed(state.editedWorkouts) { _, workout ->
                    WorkoutReviewCard(workout, state.primaryMuscleNames[workout.exerciseName].orEmpty())
                }
                itemsIndexed(state.unmatched) { index, unmatched ->
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                Text("Non riconosciuto", style = MaterialTheme.typography.labelMedium, color = PlateauTheme.extras.accentText)
                                Text(unmatched.line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            }
                            CircleIconButton(PlateauIcons.Trash, contentDescription = "Rimuovi la riga", onClick = { onDismissUnmatched(index) })
                        }
                        if (unmatched.suggestions.isNotEmpty()) {
                            Text("Forse intendevi", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                unmatched.suggestions.take(3).forEach { MuscleChip(it) }
                            }
                        }
                    }
                }
                if (state.editedWorkouts.isEmpty() && state.unmatched.isEmpty()) {
                    item {
                        EmptyState(
                            title = "Niente da importare",
                            body = (state.importResult as? ImportResult.Failure)?.message ?: "Non ho trovato esercizi nel testo. Prova con un esercizio per riga.",
                            modifier = Modifier.padding(vertical = Spacing.lg),
                        )
                    }
                }
                state.error?.let { message ->
                    item { Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                }
            }
            PlateauButton(
                text = if (state.isImporting) "Importazione…" else "Importa ${state.editedWorkouts.size} esercizi",
                onClick = onConfirm,
                enabled = state.editedWorkouts.isNotEmpty() && !state.isImporting && !state.imported,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
            )
            TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = Size.minTouch)) {
                Text("Annulla", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun WorkoutReviewCard(workout: ParsedWorkout, primaryMuscle: String) {
    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(workout.exerciseName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text("${workout.sets.size} serie", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MuscleChip(primaryMuscle.ifBlank { "Importato" }, emphasized = primaryMuscle.isNotBlank())
        }
        workout.sets.forEachIndexed { i, set ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text("${i + 1}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(Size.check))
                Text("${set.weight.it()} kg", style = NumberMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Text("${set.reps} reps", style = NumberMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                val extra = listOfNotNull(set.rpe?.let { "RPE $it" }, if (set.isDropSet) "drop set" else null).joinToString(" · ")
                Text(extra, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private val PreviewState = ImportReviewUiState(
    importResult = ImportResult.Success(emptyList()),
    editedWorkouts = listOf(ParsedWorkout("Panca piana", listOf(ParsedSet(80.0, 10), ParsedSet(80.0, 10), ParsedSet(82.5, 8, rpe = 8)))),
    unmatched = listOf(ImportResult.UnmatchedLine("Esercizio sconosciuto 3x10 40kg", listOf("Panca piana"))),
    primaryMuscleNames = mapOf("Panca piana" to "Petto"),
)

@Preview(name = "Importa · scuro", widthDp = 380, heightDp = 820)
@Composable
private fun ImportReviewDarkPreview() = PlateauTheme(darkTheme = true) {
    ImportReviewContent(state = PreviewState, onDismissUnmatched = {}, onConfirm = {}, onCancel = {})
}

@Preview(name = "Importa · chiaro", widthDp = 380, heightDp = 820)
@Composable
private fun ImportReviewLightPreview() = PlateauTheme(darkTheme = false) {
    ImportReviewContent(state = PreviewState, onDismissUnmatched = {}, onConfirm = {}, onCancel = {})
}
