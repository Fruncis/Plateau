package com.plateau.app.ui.session

import com.plateau.app.ui.components.PlateauProgressBar
import com.plateau.app.ui.components.GlowBackdrop
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plateau.app.domain.model.SetLogSummary
import com.plateau.app.domain.service.RestTimer
import com.plateau.app.ui.components.MuscleChip
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.theme.NumberLarge
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import kotlinx.coroutines.delay
import java.time.Instant

@Composable
fun SessionScreen(viewModel: SessionViewModel, onExit: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.isFinished) { if (state.isFinished) onExit() }
    // Schermo acceso durante la sessione.
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    SessionContent(
        state = state,
        onBack = onExit,
        onWeightChange = viewModel::onWeightChange,
        onRepsChange = viewModel::onRepsChange,
        onCompleteSet = viewModel::onCompleteSet,
        onSkipRest = viewModel::onSkipRest,
        onAddSet = viewModel::onAddSet,
        onNextExercise = viewModel::onNextExercise,
        onFinish = viewModel::onFinish
    )
}

@Composable
internal fun SessionContent(
    state: SessionUiState,
    onBack: () -> Unit,
    onWeightChange: (String) -> Unit,
    onRepsChange: (String) -> Unit,
    onCompleteSet: () -> Unit,
    onSkipRest: () -> Unit,
    onAddSet: () -> Unit,
    onNextExercise: () -> Unit,
    onFinish: () -> Unit
) {
    GlowBackdrop {
        Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Esci dalla sessione")
                }
                Text(
                    state.planDayLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (state.exerciseCount > 0) {
                    Text(
                        "${state.exerciseIndex + 1} di ${state.exerciseCount}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onFinish) { Text("Termina") }
            }
            when {
                state.isLoading -> Box(Modifier.weight(1f))
                state.notFound -> Box(Modifier.weight(1f).fillMaxWidth().padding(Spacing.xl)) {
                    Text(
                        "Questo allenamento non è più nella scheda attiva.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                else -> SessionBody(state, onWeightChange, onRepsChange, onSkipRest, onAddSet, onNextExercise, Modifier.weight(1f))
            }
            if (!state.isLoading && !state.notFound) {
                val allDone = state.activeSetIndex >= state.sets.size
                PlateauButton(
                    text = if (allDone) "Serie completate" else "Completa serie ${state.activeSetIndex + 1}",
                    onClick = onCompleteSet,
                    enabled = !allDone,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.lg)
                )
            }
        }
    }
}

@Composable
private fun SessionBody(
    state: SessionUiState,
    onWeightChange: (String) -> Unit,
    onRepsChange: (String) -> Unit,
    onSkipRest: () -> Unit,
    onAddSet: () -> Unit,
    onNextExercise: () -> Unit,
    modifier: Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            // Avanzamento della seduta: esercizi conclusi più le serie fatte di quello in corso.
            val done = state.sets.count { it.completed }
            val total = state.sets.size.coerceAtLeast(1)
            PlateauProgressBar(
                progress = if (state.exerciseCount == 0) 0f else (state.exerciseIndex + done.toFloat() / total) / state.exerciseCount,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Serie $done di ${state.sets.size} · esercizio ${state.exerciseIndex + 1} di ${state.exerciseCount}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(state.exerciseName, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                state.muscleChips.forEachIndexed { i, chip -> MuscleChip(chip, emphasized = i == 0) }
            }
        }
        LastTime(state.lastTime)
        state.restEndsAt?.let { RestCountdown(it, onSkipRest) }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            state.sets.forEach { row ->
                val active = row.index == state.sets.getOrNull(state.activeSetIndex)?.index
                SetRowItem(row, active, state.weightInput, state.repsInput, onWeightChange, onRepsChange)
            }
            state.inputError?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TextButton(onClick = onAddSet) { Text("Aggiungi serie") }
                if (state.exerciseIndex < state.exerciseCount - 1) {
                    TextButton(onClick = onNextExercise) { Text("Esercizio successivo") }
                }
            }
        }
        E1rmCard(state.e1rm, state.e1rmDelta)
    }
}

@Composable
private fun LastTime(sets: List<SetLogSummary>) {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
        Column(Modifier.padding(Spacing.lg)) {
            Text("Ultima volta", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                if (sets.isEmpty()) "Prima volta: scegli un carico comodo"
                else sets.joinToString(", ") { "${formatWeight(it.weight)} kg × ${it.reps}" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun RestCountdown(endsAt: Instant, onSkip: () -> Unit) {
    var remaining by remember(endsAt) { mutableIntStateOf(RestTimer.remainingSeconds(Instant.now(), endsAt)) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(endsAt) {
        while (true) {
            remaining = RestTimer.remainingSeconds(Instant.now(), endsAt)
            if (remaining == 0) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                break
            }
            delay(1_000)
        }
    }
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
        Row(
            modifier = Modifier.padding(Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text("Recupero", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    if (remaining > 0) "%d:%02d".format(remaining / 60, remaining % 60) else "Pronto",
                    style = NumberLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (remaining > 0) TextButton(onClick = onSkip) { Text("Salta") }
        }
    }
}

@Composable
private fun SetRowItem(
    row: SetRow,
    active: Boolean,
    weightInput: String,
    repsInput: String,
    onWeightChange: (String) -> Unit,
    onRepsChange: (String) -> Unit
) {
    val border = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Surface(
        modifier = Modifier.fillMaxWidth().heightIn(min = Size.minTouch),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(if (active) Size.chartLine else Size.chartGrid, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text("#${row.index + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (active) {
                OutlinedTextField(
                    value = weightInput,
                    onValueChange = onWeightChange,
                    label = { Text("kg") },
                    singleLine = true,
                    textStyle = NumberLarge,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = repsInput,
                    onValueChange = onRepsChange,
                    label = { Text("reps") },
                    singleLine = true,
                    textStyle = NumberLarge,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Text(
                    row.weight?.let { "${formatWeight(it)} kg" } ?: "–",
                    style = NumberLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(row.reps?.let { "× $it" } ?: "", style = NumberLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            }
            if (row.completed) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = "Serie completata",
                    modifier = Modifier.size(Spacing.xxl),
                    tint = PlateauTheme.extras.chartProgress
                )
            } else {
                Box(Modifier.width(Spacing.xxl).semantics { contentDescription = "Da fare" })
            }
        }
    }
}

@Composable
private fun E1rmCard(e1rm: Double?, delta: Double?) {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
        Row(
            modifier = Modifier.padding(Spacing.lg),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("e1RM stimato", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(e1rm?.let { "${formatWeight(it)} kg" } ?: "–", style = NumberLarge, color = MaterialTheme.colorScheme.onSurface)
                delta?.let {
                    val sign = if (it >= 0) "+" else "−"
                    Text(
                        "$sign${formatWeight(kotlin.math.abs(it))} kg rispetto all'ultima volta",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (it >= 0) PlateauTheme.extras.progressText else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private val PreviewState = SessionUiState(
    planDayLabel = "Push",
    exerciseName = "Panca piana",
    muscleChips = listOf("Petto", "Tricipiti"),
    lastTime = listOf(SetLogSummary(80.0, 10, 0), SetLogSummary(80.0, 9, 0)),
    sets = listOf(SetRow(0, 80.0, 10, true), SetRow(1, null, null, false), SetRow(2, null, null, false)),
    activeSetIndex = 1,
    weightInput = "80",
    repsInput = "9",
    e1rm = 106.7,
    e1rmDelta = 1.2,
    exerciseCount = 4,
    isLoading = false
)

@Preview(name = "Sessione scuro", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SessionDarkPreview() = PlateauTheme(darkTheme = true) { SessionContent(PreviewState, {}, {}, {}, {}, {}, {}, {}, {}) }

@Preview(name = "Sessione chiaro")
@Composable
private fun SessionLightPreview() = PlateauTheme(darkTheme = false) { SessionContent(PreviewState, {}, {}, {}, {}, {}, {}, {}, {}) }
