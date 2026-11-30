package com.plateau.app.ui.session

import androidx.activity.compose.BackHandler
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.domain.model.SetLogSummary
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.EmptyState
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.MuscleChip
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.PlateauProgressBar
import com.plateau.app.ui.components.PlateauSecondaryButton
import com.plateau.app.ui.components.RestTimerRing
import com.plateau.app.ui.components.PlateauConfirmDialog
import com.plateau.app.ui.components.RollingNumber
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.SetState
import com.plateau.app.ui.components.SkeletonList
import com.plateau.app.ui.components.ValueStepper
import com.plateau.app.ui.components.it
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.NumberDisplay
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Shake
import com.plateau.app.ui.theme.Spacing
import com.plateau.app.ui.theme.rememberBreath
import com.plateau.app.ui.theme.rememberShake
import com.plateau.app.ui.theme.shake
import kotlinx.coroutines.delay
import java.time.Instant
import com.plateau.app.ui.components.SetRow as SetRowView

@Composable
fun SessionScreen(viewModel: SessionViewModel, onExit: () -> Unit) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(state.isFinished) { if (state.isFinished) onExit() }
    // Schermo acceso durante la sessione
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    ActivityPermissionAsk()
    var confirmFinish by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    // Indietro (freccia o gesto): la seduta resta aperta in sottofondo
    val leave = { viewModel.onLeave(onExit) }
    BackHandler(onBack = leave)
    SessionContent(
        state = state,
        onBack = leave,
        onWeightChange = viewModel::onWeightChange,
        onRepsChange = viewModel::onRepsChange,
        onCompleteSet = viewModel::onCompleteSet,
        onSkipRest = viewModel::onSkipRest,
        onAddSet = viewModel::onAddSet,
        onNextExercise = viewModel::onNextExercise,
        // con serie ancora da fare, "Termina" chiede conferma
        onFinish = { val m = viewModel.missingSets(); if (m.first > 0) confirmFinish = m else viewModel.onFinish() },
    )
    confirmFinish?.let { (sets, exercises) ->
        PlateauConfirmDialog(
            text = "Ti mancano $sets serie su $exercises esercizi. Terminare l'allenamento?",
            confirm = "Continua",
            onConfirm = { confirmFinish = null },
            dismiss = "Termina",
            onDismiss = { confirmFinish = null; viewModel.onFinish() },
        )
    }
}

/**
 * "Attività fisica" (Android 14+): serve al servizio che tiene viva la seduta a schermo spento. Chiesta una volta;
 * se rifiutata la seduta continua con il ripiego (notifica e sveglia).
 */
@Composable
private fun ActivityPermissionAsk(vm: ActiveSessionViewModel = androidx.hilt.navigation.compose.hiltViewModel()) {
    if (Build.VERSION.SDK_INT < 34) return
    val asked by vm.activityAsked.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { vm.onActivityPermissionResult() }
    LaunchedEffect(asked) {
        if (asked != false) return@LaunchedEffect
        vm.markActivityAsked()
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACTIVITY_RECOGNITION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            launcher.launch(android.Manifest.permission.ACTIVITY_RECOGNITION)
        }
    }
}

/** "80 kg × 10, 9, 8" dall'ultima sessione; carichi diversi separati da un punto. */
internal fun formatLastTime(sets: List<SetLogSummary>): String =
    sets.groupBy { it.weight }.entries.joinToString(" · ") { (kg, list) -> "${formatWeight(kg)} kg × ${list.joinToString(", ") { it.reps.toString() }}" }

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
    onFinish: () -> Unit,
) {
    val view = LocalView.current
    val breath = rememberBreath()
    val shake = rememberShake()
    var menuOpen by remember { mutableStateOf(false) }

    // Recupero: secondi che mancano a restEndsAt; la durata totale si fissa quando parte
    var remaining by remember { mutableIntStateOf(0) }
    var restTotal by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(state.restEndsAt) {
        val end = state.restEndsAt
        if (end == null) { remaining = 0; return@LaunchedEffect }
        fun left() = ((end.toEpochMilli() - Instant.now().toEpochMilli() + 999) / 1000).toInt().coerceAtLeast(0)
        if (remaining == 0) restTotal = left()
        remaining = left()
        while (remaining > 0) { delay(1000); remaining = left() }
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    // Nuovo record rispetto all'ultima sessione: gli aloni fanno un solo respiro e il telefono vibra a lungo
    LaunchedEffect(state.e1rm) {
        if ((state.e1rmDelta ?: 0.0) > 0.0) {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            breath.breathe()
        }
    }
    // Serie non valida: i valori oscillano e il telefono vibra
    LaunchedEffect(state.inputError) { if (state.inputError != null) shake.shake() }

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    GlowBackdrop(breath = breath.current) {
        Column(Modifier.fillMaxSize().padding(top = top + Spacing.sm, bottom = bottom + Spacing.lg)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                CircleIconButton(PlateauIcons.Back, contentDescription = "Esci dalla sessione", onClick = onBack)
                SectionLabel(if (state.exerciseCount > 0) "Esercizio ${state.exerciseIndex + 1} di ${state.exerciseCount}" else state.planDayLabel)
                Box {
                    CircleIconButton(PlateauIcons.More, contentDescription = "Altre azioni", onClick = { menuOpen = true })
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Aggiungi una serie") }, onClick = { menuOpen = false; onAddSet() })
                        if (state.exerciseIndex < state.exerciseCount - 1) {
                            DropdownMenuItem(text = { Text("Passa al prossimo esercizio") }, onClick = { menuOpen = false; onNextExercise() })
                        }
                        DropdownMenuItem(text = { Text("Termina allenamento") }, onClick = { menuOpen = false; onFinish() })
                    }
                }
            }
            when {
                state.isLoading -> SkeletonList(rows = 5, modifier = Modifier.weight(1f).padding(Spacing.lg))
                state.notFound -> Column(Modifier.weight(1f).fillMaxWidth().padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    EmptyState("Nessun esercizio per oggi", "Questo giorno della scheda non ha esercizi. Aggiungili da Modifica scheda.", Modifier.padding(vertical = Spacing.lg))
                    PlateauSecondaryButton("Torna indietro", onClick = onBack, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
                else -> SessionBody(state, remaining, restTotal, shake, onWeightChange, onRepsChange, onSkipRest, Modifier.weight(1f))
            }
            if (!state.isLoading && !state.notFound) {
                val hasOpenSet = state.activeSetIndex < state.sets.size
                val lastExercise = state.exerciseIndex >= state.exerciseCount - 1
                PlateauButton(
                    text = when {
                        hasOpenSet -> "Completa serie ${state.activeSetIndex + 1}"
                        !lastExercise -> "Prossimo esercizio"
                        else -> "Termina allenamento"
                    },
                    onClick = {
                        when {
                            hasOpenSet -> {
                                view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
                                onCompleteSet()
                            }
                            !lastExercise -> onNextExercise()
                            else -> onFinish()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
                )
            }
        }
    }
}

@Composable
private fun SessionBody(
    state: SessionUiState,
    remaining: Int,
    restTotal: Int,
    shake: Shake,
    onWeightChange: (String) -> Unit,
    onRepsChange: (String) -> Unit,
    onSkipRest: () -> Unit,
    modifier: Modifier,
) {
    val weight = parseDecimal(state.weightInput) ?: 0.0
    val reps = parseReps(state.repsInput) ?: 0
    val done = state.sets.count { it.completed }
    val total = state.sets.size.coerceAtLeast(1)
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item {
            AnimatedContent(state.exerciseName, transitionSpec = { fadeIn(Motion.enter()) togetherWith fadeOut(Motion.exit()) }, label = "exercise") { name ->
                Text(name, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            }
        }
        if (state.muscleChips.isNotEmpty()) item {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                state.muscleChips.forEachIndexed { i, m -> MuscleChip(m, emphasized = i == 0) }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Serie $done di ${state.sets.size} · ${state.planDayLabel}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${done * 100 / total}%", style = MaterialTheme.typography.labelMedium, color = PlateauTheme.extras.accentText)
                }
                PlateauProgressBar(progress = done / total.toFloat())
            }
        }
        item {
            Text(
                buildAnnotatedString {
                    append("Ultima volta: ")
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface)) {
                        append(if (state.lastTime.isEmpty()) "prima volta" else formatLastTime(state.lastTime))
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item(key = "sets-${state.exerciseIndex}") {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs + Spacing.xxs)) {
                state.sets.forEachIndexed { i, row ->
                    when {
                        row.completed -> SetRowView(i + 1, row.weight ?: 0.0, row.reps ?: 0, SetState.Done)
                        i == state.activeSetIndex -> SetRowView(i + 1, weight, reps, SetState.Current)
                        else -> SetRowView(i + 1, weight, reps, SetState.Upcoming)
                    }
                }
            }
        }
        if (state.activeSetIndex < state.sets.size) item {
            Column(Modifier.shake(shake), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    ValueStepper(
                        value = weight, text = weight.it(), unit = "kg",
                        onMinus = { onWeightChange(formatWeight((weight - 2.5).coerceAtLeast(0.0))) },
                        onPlus = { onWeightChange(formatWeight(weight + 2.5)) },
                        minusLabel = "Togli 2,5 kg", plusLabel = "Aggiungi 2,5 kg",
                        canMinus = weight >= 2.5,
                        modifier = Modifier.weight(1f),
                    )
                    ValueStepper(
                        value = reps.toDouble(), text = "$reps", unit = "reps",
                        onMinus = { if (reps > 1) onRepsChange("${reps - 1}") },
                        onPlus = { onRepsChange("${reps + 1}") },
                        minusLabel = "Una ripetizione in meno", plusLabel = "Una ripetizione in più",
                        canMinus = reps > 1,
                        modifier = Modifier.weight(1f),
                    )
                }
                state.inputError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        }
        item {
            val resting = remaining > 0
            GlassCard(onClick = if (resting) onSkipRest else null, onClickLabel = "Salta il recupero") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    RestTimerRing(remainingSec = remaining, totalSec = restTotal)
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                        RollingNumber(
                            value = -remaining.toDouble(),
                            text = if (!resting) "Pronto" else "%d:%02d".format(remaining / 60, remaining % 60),
                            style = NumberDisplay,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val delta = state.e1rmDelta
                        if (delta != null && delta > 0) Text("Nuovo record: +${delta.it()} kg e1RM", style = MaterialTheme.typography.labelMedium, color = PlateauTheme.extras.progressText)
                        Text(
                            buildAnnotatedString {
                                append(if (resting) "Recupero · tocca per saltare · e1RM " else "e1RM stimato ")
                                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface)) {
                                    append("${Math.round(state.e1rm ?: (weight * (1 + reps / 30.0)))} kg")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private val SampleState = SessionUiState(
    planDayLabel = "Push A",
    exerciseName = "Panca piana",
    muscleChips = listOf("Petto", "Tricipiti", "Spalle"),
    lastTime = listOf(SetLogSummary(80.0, 10, 0), SetLogSummary(80.0, 9, 0), SetLogSummary(80.0, 8, 0)),
    sets = listOf(SetRow(0, 80.0, 10, true), SetRow(1, 80.0, 9, true), SetRow(2, null, null, false), SetRow(3, null, null, false)),
    activeSetIndex = 2,
    weightInput = "82,5",
    repsInput = "8",
    e1rm = 106.0,
    e1rmDelta = 1.5,
    exerciseIndex = 0,
    exerciseCount = 5,
    isLoading = false,
)

@Preview(name = "Sessione · scuro", widthDp = 380, heightDp = 820)
@Composable
private fun SessionDarkPreview() = PlateauTheme(darkTheme = true) { SessionContent(SampleState, {}, {}, {}, {}, {}, {}, {}, {}) }

@Preview(name = "Sessione · chiaro", widthDp = 380, heightDp = 820)
@Composable
private fun SessionLightPreview() = PlateauTheme(darkTheme = false) { SessionContent(SampleState, {}, {}, {}, {}, {}, {}, {}, {}) }
