package com.plateau.app.ui.progress

import androidx.compose.runtime.mutableIntStateOf
import com.plateau.app.domain.service.vsAverage
import com.plateau.app.ui.components.LocalWorkoutBarInset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.domain.model.DoubleProgressionSuggestion
import com.plateau.app.domain.model.E1RMDataPoint
import com.plateau.app.domain.model.E1RMTrend
import com.plateau.app.domain.model.PR
import com.plateau.app.domain.model.VolumeMetrics
import com.plateau.app.domain.model.WeeklyVolumePoint
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.EmptyState
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.GoalToggle
import com.plateau.app.domain.model.GoalType
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.GlowMood
import com.plateau.app.ui.components.MetricCard
import com.plateau.app.ui.components.MiniBar
import com.plateau.app.ui.components.MuscleChip
import com.plateau.app.ui.components.OrbIcon
import com.plateau.app.ui.components.OrbTone
import com.plateau.app.ui.components.RollingNumber
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.StatPill
import com.plateau.app.ui.components.TrendChart
import com.plateau.app.ui.components.VolumeBars
import com.plateau.app.ui.components.it
import com.plateau.app.ui.components.muscleIcon
import com.plateau.app.ui.components.muscleName
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.NumberDisplay
import com.plateau.app.ui.theme.NumberMedium
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val DAY_MS = 24L * 60 * 60 * 1000

@Composable
fun ProgressScreen(viewModel: ProgressViewModel, goal: GoalType? = null, onGoal: (GoalType) -> Unit = {}) {
    val state by viewModel.uiState.collectAsState()
    ProgressContent(state, onExerciseSelected = viewModel::onExerciseSelected, goal = goal, onGoal = onGoal)
}

@Composable
internal fun ProgressContent(
    state: ProgressUiState,
    onExerciseSelected: (String) -> Unit,
    now: Long = System.currentTimeMillis(),
    goal: GoalType? = null,
    onGoal: (GoalType) -> Unit = {},
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val selected = state.exercises.firstOrNull { it.id == state.selectedExerciseId }
    val muscleOf = state.exercises.associate { it.id to it.primaryMuscleId }

    GlowBackdrop(mood = GlowMood.Evening) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.lg, top = top + Spacing.sm, bottom = Size.tabBarHeight + LocalWorkoutBarInset.current + Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item {
                ScreenHeader(title = "Il tuo altopiano") {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        if (state.exercises.size > 1) CircleIconButton(PlateauIcons.Filter, contentDescription = "Scegli esercizio", onClick = { showPicker = true })
                    }
                }
            }
            // Obiettivo (volume o definizione): cambia i consigli di kcal e la lettura del report foto
            if (goal != null) item { GoalToggle(goal, onGoal) }
            if (selected == null) {
                item { EmptyState("Ancora niente da misurare", "Registra le prime serie in una sessione: qui vedrai e1RM, volume e record.", Modifier.padding(vertical = Spacing.lg)) }
            } else {
                item { TrendCard(selected.name, state.e1rmTrend) }
                item { VolumeCard(state.volumeMetrics) }
            }
            item { CompletionCard(state, selected?.name, selected?.let { state.muscleCompletionMap[it.primaryMuscleId] }) }
            val prs = state.prs.orEmpty()
            if (prs.isNotEmpty()) {
                item { SectionLabel("Record recenti", Modifier.padding(top = Spacing.xs)) }
                item {
                    GlassCard(contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.xs), verticalArrangement = Arrangement.Top) {
                        prs.forEachIndexed { i, pr ->
                            if (i > 0) HorizontalDivider(thickness = Size.hairline, color = PlateauTheme.extras.glassChip)
                            RecordRow(pr, muscleOf[pr.exerciseId], now)
                        }
                    }
                }
            }
            if (state.hasActivePlan) item { DoubleProgressionCard(state.doubleProgression) }
        }
    }
    if (showPicker) {
        FilterSheet(title = "Esercizio", onDismiss = { showPicker = false }) {
            state.exercises.forEach { e ->
                val active = e.id == state.selectedExerciseId
                val (icon, tone) = muscleIcon(e.primaryMuscleId)
                MetricCard(
                    icon = icon,
                    tone = if (active) OrbTone.Ember else tone,
                    value = e.name,
                    valueStyle = MaterialTheme.typography.titleMedium,
                    caption = muscleName(e.primaryMuscleId),
                    onClick = { onExerciseSelected(e.id); showPicker = false },
                    trailing = if (active) { { MuscleChip("Attivo", emphasized = true) } } else null,
                )
            }
        }
    }
}

/** Protagonista di Progressi: la curva dell'e1RM, grande, da esplorare col dito. */
@Composable
private fun TrendCard(exerciseName: String, trend: E1RMTrend?) {
    var scrub by remember(trend) { mutableStateOf<Int?>(null) }
    val points = trend?.dataPoints.orEmpty()
    GlassCard(contentPadding = PaddingValues(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text("e1RM · $exerciseName", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (trend == null || points.isEmpty()) {
            Text("Nessuna serie registrata negli ultimi 30 giorni.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@GlassCard
        }
        val shown = scrub?.let { points[it].e1rm } ?: trend.currentE1RM
        RollingNumber(value = shown, text = "${shown.roundToInt()} kg", style = NumberDisplay, color = MaterialTheme.colorScheme.onSurface)
        val delta = trend.change30Days
        Text(
            scrub?.let { i -> points[i].let { "${it.weight.it()} kg × ${it.reps} · ${shortDate(it.date)}" } }
                ?: "${if (delta >= 0) "+" else ""}${delta.it()} kg in 30 giorni · migliore ${trend.bestE1RM.roundToInt()} kg",
            style = MaterialTheme.typography.bodySmall,
            color = if (scrub == null && delta > 0) PlateauTheme.extras.progressText else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (points.size >= 2) TrendChart(
            values = points.map { it.e1rm.toFloat() },
            selected = scrub,
            onSelect = { scrub = it },
            modifier = Modifier.padding(top = Spacing.sm),
            contentDescription = "e1RM di $exerciseName negli ultimi 30 giorni, da ${points.first().e1rm.roundToInt()} a ${points.last().e1rm.roundToInt()} kg",
        )
    }
}

@Composable
private fun VolumeCard(volume: VolumeMetrics?) {
    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        if (volume == null) {
            Text("Volume settimanale", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Ancora nessun dato per questo muscolo.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@GlassCard
        }
        val weeks = volume.weeklyData.takeLast(7)
        // nessuna serie nelle settimane mostrate: una frase al posto di "0 kg" e delle barre vuote
        if (weeks.none { it.volume > 0 }) {
            Text("Volume settimanale · ${volume.muscleGroupName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Ancora nessun allenamento per ${volume.muscleGroupName}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text("Completa una seduta e qui vedrai il volume di ogni settimana", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@GlassCard
        }
        var selected by rememberSaveable(volume.muscleGroupId, weeks.size) { mutableIntStateOf(weeks.lastIndex) }
        val week = weeks[selected.coerceIn(0, weeks.lastIndex)]
        val isCurrent = selected == weeks.lastIndex
        val vsAverage = vsAverage(weeks, selected)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text("Volume settimanale · ${volume.muscleGroupName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    buildAnnotatedString {
                        append((if (isCurrent) volume.weeklyVolume else week.volume).roundToInt().it())
                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = MaterialTheme.typography.bodyMedium.fontSize)) { append(" kg") }
                    },
                    style = NumberDisplay, color = MaterialTheme.colorScheme.onSurface,
                )
                val sets = if (isCurrent) volume.weeklySets else week.sets
                Text(
                    if (isCurrent && volume.targetSets > 0) "${volume.weeklySets} di ${volume.targetSets} serie"
                    else "settimana del ${shortDate(week.weekStart)} · $sets serie",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (vsAverage != null) StatPill("${if (vsAverage >= 0) "+" else ""}$vsAverage% vs media", positive = vsAverage > 0)
        }
        // Le ultime settimane: si tocca (o si scorre) una barra per vederne il volume
        val max = weeks.maxOfOrNull { it.volume }?.takeIf { it > 0 } ?: 1.0
        VolumeBars(
            values = weeks.map { (it.volume / max).toFloat() },
            highlight = weeks.lastIndex,
            labels = weeks.map { shortDate(it.weekStart) },
            selected = selected,
            onSelect = { selected = it },
            descriptions = weeks.map { "settimana del ${longDate(it.weekStart)}, ${it.volume.roundToInt().it()} kg" },
        )
        Text("Tocca una settimana per vederne il volume", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Completamento della settimana sulla scheda attiva: settimana, esercizio scelto e il suo muscolo. */
@Composable
private fun CompletionCard(state: ProgressUiState, exerciseName: String?, musclePercent: Int?) {
    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text("Completamento della settimana", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        // senza scheda attiva o senza serie: una frase invece di tre barre a 0%
        if (!state.hasActivePlan || (state.weekCompletionPercent ?: 0) == 0) {
            Text("Inizia una seduta per vedere quanto ti manca questa settimana", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@GlassCard
        }
        CompletionLine("Settimana", state.weekCompletionPercent)
        if (exerciseName != null) CompletionLine(exerciseName, state.exerciseCompletionPercent)
        state.volumeMetrics?.let { CompletionLine(it.muscleGroupName, musclePercent) }
    }
}

@Composable
private fun CompletionLine(label: String, percent: Int?) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(percent?.let { "$it%" } ?: "N/D", style = MaterialTheme.typography.labelMedium, color = if (percent == 100) PlateauTheme.extras.progressText else MaterialTheme.colorScheme.onSurface)
        }
        MiniBar(fraction = (percent ?: 0) / 100f, reached = percent == 100)
    }
}

/** Riga di un record: orb del muscolo, esercizio e quando; a destra la serie in Space Grotesk. */
@Composable
private fun RecordRow(pr: PR, muscleId: String?, now: Long) {
    val (icon, tone) = muscleIcon(muscleId ?: "")
    Row(
        Modifier.fillMaxWidth().heightIn(min = Size.setRowMin).padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        OrbIcon(icon, tone = tone, size = Size.orbSmall)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(pr.exerciseName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "${if (pr.isNew) "Nuovo record, " else ""}${relativeDay(pr.date, now)} · e1RM ${pr.e1rm.roundToInt()} kg",
                style = MaterialTheme.typography.bodySmall,
                color = if (pr.isNew) PlateauTheme.extras.progressText else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text("${pr.weight.it()} kg × ${pr.reps}", style = NumberMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun DoubleProgressionCard(suggestions: List<DoubleProgressionSuggestion>?) {
    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            OrbIcon(PlateauIcons.Bulb, tone = OrbTone.Dusk, size = Size.orbSmall)
            Text("Doppia progressione", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        }
        if (suggestions.isNullOrEmpty()) {
            Text("Nessun suggerimento per ora: registra le serie di un esercizio della scheda attiva.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@GlassCard
        }
        suggestions.forEach { s ->
            val atTop = s.suggestedWeight > s.currentWeight
            Text(
                if (atTop) {
                    val weeks = if (s.weeksAtTop == 1) "1 settimana" else "${s.weeksAtTop} settimane"
                    "${s.exerciseName}: hai chiuso ${s.currentWeight.it()} kg × ${s.currentReps} da $weeks. Alza a ${s.suggestedWeight.it()} kg (+${(s.suggestedWeight - s.currentWeight).it()})."
                } else "${s.exerciseName}: prossima seduta ${s.suggestedWeight.it()} kg × ${s.targetReps}.",
                style = MaterialTheme.typography.bodyMedium,
                color = if (atTop) PlateauTheme.extras.progressText else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun shortDate(millis: Long): String = SimpleDateFormat("d MMM", Locale.ITALIAN).format(Date(millis))

private fun longDate(millis: Long): String = SimpleDateFormat("d MMMM", Locale.ITALIAN).format(Date(millis))

/** "oggi", "ieri", "N giorni fa", "N settimane fa". */
internal fun relativeDay(date: Long, now: Long): String {
    val days = ((now - date) / DAY_MS).coerceAtLeast(0)
    return when {
        days == 0L -> "oggi"
        days == 1L -> "ieri"
        days < 7 -> "$days giorni fa"
        days < 14 -> "1 settimana fa"
        else -> "${days / 7} settimane fa"
    }
}

private const val PreviewNow = 1_774_000_000_000L
private val PreviewPoints = listOf(118.0, 119.0, 121.0, 122.0, 124.0, 125.0, 127.0).mapIndexed { i, e -> E1RMDataPoint(PreviewNow - (6 - i) * 4 * DAY_MS, e, 80.0 + i, 10) }
private val PreviewWeeks = listOf(7200.0, 7600.0, 7900.0, 8400.0).mapIndexed { i, v -> WeeklyVolumePoint(PreviewNow - (3 - i) * 7 * DAY_MS, v, 12) }
private val PreviewState = ProgressUiState(
    exercises = listOf(ProgressExerciseOption("ex_panca_piana", "Panca piana", "chest"), ProgressExerciseOption("ex_squat", "Squat", "quads")),
    selectedExerciseId = "ex_panca_piana",
    selectedExerciseName = "Panca piana",
    e1rmTrend = E1RMTrend("ex_panca_piana", "Panca piana", 127.0, 127.0, 9.0, PreviewPoints),
    volumeMetrics = VolumeMetrics("chest", "Petto", 8400.0, 7700.0, PreviewWeeks, weeklySets = 12, targetSets = 16),
    prs = listOf(
        PR("ex_panca_piana", "Panca piana", 100.0, 8, 126.7, PreviewNow - 3 * DAY_MS, isNew = true),
        PR("ex_squat", "Squat", 140.0, 6, 168.0, PreviewNow - 9 * DAY_MS, isNew = false),
    ),
    doubleProgression = listOf(DoubleProgressionSuggestion("ex_panca_piana", "Panca piana", 80.0, 10, 8, 82.5, 2)),
    weekCompletionPercent = 60,
    exerciseCompletionPercent = 75,
    muscleCompletionMap = mapOf("chest" to 67),
    hasActivePlan = true,
)

@Preview(name = "Progressi · scuro", widthDp = 380, heightDp = 1100)
@Composable
private fun ProgressDarkPreview() = PlateauTheme(darkTheme = true) { ProgressContent(PreviewState, {}, now = PreviewNow) }

@Preview(name = "Progressi · chiaro", widthDp = 380, heightDp = 1100)
@Composable
private fun ProgressLightPreview() = PlateauTheme(darkTheme = false) { ProgressContent(PreviewState, {}, now = PreviewNow) }

@Preview(name = "Progressi · vuoto", widthDp = 380, heightDp = 820)
@Composable
private fun ProgressEmptyPreview() = PlateauTheme(darkTheme = false) { ProgressContent(ProgressUiState(), {}) }
