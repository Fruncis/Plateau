package com.plateau.app.ui.session

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.MuscleChip
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.PlateauProgressBar
import com.plateau.app.ui.components.RestTimerRing
import com.plateau.app.ui.components.RollingNumber
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.SetRow
import com.plateau.app.ui.components.SetState
import com.plateau.app.ui.components.ValueStepper
import com.plateau.app.ui.components.it
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.NumberDisplay
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import com.plateau.app.ui.theme.rememberBreath

/** Esercizio della sessione come lo mostra la UI. */
data class SessionExercise(
    val name: String,
    val muscles: List<String>, // il primo è il primario
    val lastTime: String,
    val sets: List<Pair<Double, Int>>, // kg, reps
    val restSec: Int,
    val bestE1rm: Double, // miglior e1RM registrato finora (TODO: dai SetLog); superarlo è un nuovo record
)

// TODO: sostituire con lo stato del SessionViewModel (scheda del giorno + SetLog)
private val SampleSession = listOf(
    SessionExercise("Panca piana", listOf("Petto", "Tricipiti", "Spalle"), "80 kg × 10, 9, 8", listOf(80.0 to 10, 80.0 to 9, 82.5 to 8, 82.5 to 8), 120, 106.0),
    SessionExercise("Military press", listOf("Spalle", "Tricipiti"), "50 kg × 9, 8, 8", listOf(50.0 to 9, 50.0 to 8, 50.0 to 8, 50.0 to 8), 90, 65.0),
    SessionExercise("Croci ai cavi", listOf("Petto"), "15 kg × 15, 14, 12", listOf(15.0 to 15, 15.0 to 14, 15.0 to 12, 15.0 to 12), 60, 22.5),
)

@Composable
fun SessionScreen(viewModel: SessionViewModel, onBack: () -> Unit) {
    SessionContent(exercises = SampleSession, onBack = onBack)
}

@Composable
private fun SessionContent(exercises: List<SessionExercise>, onBack: () -> Unit, initialDone: Int = 2) {
    val view = LocalView.current
    val total = exercises.sumOf { it.sets.size }
    var done by rememberSaveable { mutableIntStateOf(initialDone) }
    var weightDelta by rememberSaveable { mutableDoubleStateOf(0.0) }
    var repsDelta by rememberSaveable { mutableIntStateOf(0) }
    var remaining by rememberSaveable { mutableIntStateOf(0) }
    var restTotal by rememberSaveable { mutableIntStateOf(0) }
    var timerRun by rememberSaveable { mutableIntStateOf(0) }
    // Miglior e1RM per esercizio in questa sessione, e l'ultimo record fatto (per la riga nella card del recupero)
    var bests by rememberSaveable { mutableStateOf(exercises.associate { it.name to it.bestE1rm }) }
    var lastRecord by rememberSaveable { mutableStateOf<String?>(null) }
    val breath = rememberBreath()
    val scope = rememberCoroutineScope()

    // Esercizio corrente e indice della serie al suo interno
    val (exIndex, setIndex) = run {
        var left = done.coerceAtMost(total - 1)
        var i = 0
        while (i < exercises.lastIndex && left >= exercises[i].sets.size) { left -= exercises[i].sets.size; i++ }
        i to left
    }
    val finished = done >= total
    val exercise = exercises[exIndex]
    val planned = exercise.sets[setIndex.coerceAtMost(exercise.sets.lastIndex)]
    val currentWeight = (planned.first + weightDelta).coerceAtLeast(0.0)
    val currentReps = (planned.second + repsDelta).coerceAtLeast(1)

    // Timer di recupero: parte dopo ogni serie, a zero vibra
    LaunchedEffect(timerRun) {
        if (timerRun == 0) return@LaunchedEffect
        while (remaining > 0) { delay(1000); remaining-- }
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    GlowBackdrop(breath = breath.current) {
        Column(Modifier.fillMaxSize().padding(top = top + Spacing.sm, bottom = bottom + Spacing.lg)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                CircleIconButton(PlateauIcons.Back, contentDescription = "Indietro", onClick = onBack)
                SectionLabel("Esercizio ${exIndex + 1} di ${exercises.size}")
                CircleIconButton(PlateauIcons.More, contentDescription = "Altre azioni", onClick = { /* TODO: salta, sostituisci, note */ })
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item {
                    AnimatedContent(exercise.name, transitionSpec = { fadeIn(Motion.enter()) togetherWith fadeOut(Motion.exit()) }, label = "exercise") { name ->
                        Text(name, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        exercise.muscles.forEachIndexed { i, m -> MuscleChip(m, emphasized = i == 0) }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Serie $done di $total della sessione", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${done * 100 / total}%", style = MaterialTheme.typography.labelMedium, color = PlateauTheme.extras.accentText)
                        }
                        PlateauProgressBar(progress = done / total.toFloat())
                    }
                }
                item {
                    Text(
                        buildAnnotatedString {
                            append("Ultima volta: ")
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface)) { append(exercise.lastTime) }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val firstOfExercise = exercises.take(exIndex).sumOf { it.sets.size }
                item(key = "sets-${exercise.name}") {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs + Spacing.xxs)) {
                        exercise.sets.forEachIndexed { i, (kg, reps) ->
                            val globalIndex = firstOfExercise + i
                            val state = when {
                                globalIndex < done -> SetState.Done
                                globalIndex == done && !finished -> SetState.Current
                                else -> SetState.Upcoming
                            }
                            if (state == SetState.Current) SetRow(i + 1, currentWeight, currentReps, state)
                            else SetRow(i + 1, kg, reps, state)
                        }
                    }
                }
                if (!finished) item {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        ValueStepper(
                            value = currentWeight, text = currentWeight.it(), unit = "kg",
                            onMinus = { weightDelta -= 2.5 }, onPlus = { weightDelta += 2.5 },
                            minusLabel = "Togli 2,5 kg", plusLabel = "Aggiungi 2,5 kg",
                            canMinus = currentWeight >= 2.5,
                            modifier = Modifier.weight(1f),
                        )
                        ValueStepper(
                            value = currentReps.toDouble(), text = "$currentReps", unit = "reps",
                            onMinus = { if (currentReps > 1) repsDelta-- }, onPlus = { repsDelta++ },
                            minusLabel = "Una ripetizione in meno", plusLabel = "Una ripetizione in più",
                            canMinus = currentReps > 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                item {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                            RestTimerRing(remainingSec = remaining, totalSec = restTotal)
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                                RollingNumber(
                                    value = -remaining.toDouble(),
                                    text = if (restTotal == 0) "Pronto" else "%d:%02d".format(remaining / 60, remaining % 60),
                                    style = NumberDisplay,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                val e1rm = currentWeight * (1 + currentReps / 30.0) // formula di Epley
                                if (lastRecord != null) Text(lastRecord!!, style = MaterialTheme.typography.labelMedium, color = PlateauTheme.extras.progressText)
                                Text(
                                    buildAnnotatedString {
                                        append(if (restTotal > 0 && remaining == 0) "Recupero finito · e1RM stimato " else "Recupero · e1RM stimato ")
                                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface)) { append("${Math.round(e1rm)} kg") }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            PlateauButton(
                text = if (finished) "Allenamento completato" else "Completa serie ${setIndex + 1}",
                onClick = {
                    if (!finished) {
                        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
                        // Nuovo record: gli aloni fanno un solo respiro e il telefono vibra a lungo. Niente coriandoli.
                        val setE1rm = currentWeight * (1 + currentReps / 30.0) // formula di Epley
                        val best = bests[exercise.name] ?: 0.0
                        if (setE1rm > best) {
                            bests = bests + (exercise.name to setE1rm)
                            lastRecord = "Nuovo record: ${exercise.name} ${Math.round(setE1rm)} kg e1RM"
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            scope.launch { breath.breathe() }
                        }
                        done++
                        weightDelta = 0.0; repsDelta = 0
                        restTotal = exercise.restSec; remaining = exercise.restSec; timerRun++
                    }
                },
                enabled = !finished,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
            )
        }
    }
}

@Preview(name = "Sessione · scuro", widthDp = 380, heightDp = 820)
@Composable
private fun SessionDarkPreview() = PlateauTheme(darkTheme = true) { SessionContent(SampleSession, onBack = {}) }

@Preview(name = "Sessione · chiaro", widthDp = 380, heightDp = 820)
@Composable
private fun SessionLightPreview() = PlateauTheme(darkTheme = false) { SessionContent(SampleSession, onBack = {}) }
