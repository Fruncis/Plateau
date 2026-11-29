package com.plateau.app.ui.progress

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.remember
import com.plateau.app.ui.components.RollingNumber
import com.plateau.app.ui.components.TrendChart
import com.plateau.app.ui.components.muscleIcon
import com.plateau.app.ui.theme.NumberMedium
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.GlowMood
import com.plateau.app.ui.components.MetricCard
import com.plateau.app.ui.components.MuscleChip
import com.plateau.app.ui.components.OrbIcon
import com.plateau.app.ui.components.OrbTone
import com.plateau.app.ui.components.PlateauSecondaryButton
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.Sparkline
import com.plateau.app.ui.components.StatPill
import com.plateau.app.ui.components.VolumeBars
import com.plateau.app.ui.components.it
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.NumberDisplay
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

data class ExerciseProgressUi(
    val name: String,
    val muscle: String,
    val e1rm: Double,
    val delta30: Double,
    val trend: List<Float>,
    val weeklyVolume: Double,
    val vsAverage: Int,
    val dailyVolume: List<Float>, // 0..1, lunedì → domenica
)
data class RecordUi(val exercise: String, val muscleId: String, val set: String, val whenText: String, val isNew: Boolean)

// TODO: sostituire con lo stato del ProgressViewModel
private val SampleExercises = listOf(
    ExerciseProgressUi("Panca piana", "Petto", 127.0, 5.0, listOf(118f, 119f, 121f, 122f, 124f, 125f, 127f), 8400.0, 8, listOf(0.55f, 0.8f, 0.35f, 0.9f, 0.62f, 0f, 0f)),
    ExerciseProgressUi("Squat", "Gambe", 168.0, 7.5, listOf(156f, 158f, 159f, 161f, 164f, 166f, 168f), 11200.0, 4, listOf(0f, 0.7f, 0f, 0.5f, 0f, 0.9f, 0f)),
    ExerciseProgressUi("Stacco", "Dorso", 187.0, 2.5, listOf(182f, 183f, 183f, 184f, 185f, 186f, 187f), 9600.0, -3, listOf(0.6f, 0f, 0f, 0.8f, 0f, 0f, 0.4f)),
)
private val SampleRecords = listOf(
    RecordUi("Military press", "shoulders", "60 kg × 8", "5 giorni fa", true),
    RecordUi("Panca piana", "chest", "100 kg × 8", "3 giorni fa", true),
    RecordUi("Squat", "quads", "140 kg × 6", "1 settimana fa", false),
)

@Composable
fun ProgressScreen(viewModel: ProgressViewModel) {
    ProgressContent(SampleExercises, SampleRecords)
}

@Composable
private fun ProgressContent(exercises: List<ExerciseProgressUi>, records: List<RecordUi>) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var applied by rememberSaveable { mutableStateOf(false) }
    var scrub by remember { mutableStateOf<Int?>(null) }
    val ex = exercises[selected]
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val todayIndex = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK).let { (it + 5) % 7 }
    val best = ex.dailyVolume.withIndex().maxByOrNull { it.value }?.index ?: todayIndex

    GlowBackdrop(mood = GlowMood.Evening) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.lg, top = top + Spacing.sm, bottom = Size.tabBarHeight + Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item {
                ScreenHeader(title = "Il tuo altopiano") {
                    CircleIconButton(PlateauIcons.Filter, contentDescription = "Scegli esercizio", onClick = { showPicker = true })
                }
            }
            item {
                // Protagonista di Progressi: la curva dell'e1RM, grande, da esplorare col dito
                val shown = scrub?.let { ex.trend[it].toDouble() } ?: ex.e1rm
                GlassCard(contentPadding = PaddingValues(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text("e1RM · ${ex.name}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    RollingNumber(
                        value = shown,
                        text = "${shown.it()} kg",
                        style = NumberDisplay,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        scrub?.let { trendPointLabel(it, ex.trend.size) } ?: "+${ex.delta30.it()} kg in 30 giorni",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (scrub == null) PlateauTheme.extras.progressText else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TrendChart(
                        values = ex.trend,
                        selected = scrub,
                        onSelect = { scrub = it },
                        modifier = Modifier.padding(top = Spacing.sm),
                        contentDescription = "e1RM di ${ex.name} negli ultimi 30 giorni, da ${ex.trend.first().it()} a ${ex.trend.last().it()} kg",
                    )
                }
            }
            item {
                GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                            Text("Volume settimanale · ${ex.name}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                buildAnnotatedString {
                                    append(ex.weeklyVolume.it())
                                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = MaterialTheme.typography.bodyMedium.fontSize)) { append(" kg") }
                                },
                                style = NumberDisplay, color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        StatPill("${if (ex.vsAverage >= 0) "+" else ""}${ex.vsAverage}% vs media", positive = ex.vsAverage > 0)
                    }
                    VolumeBars(values = ex.dailyVolume, highlight = best)
                }
            }
            item { SectionLabel("Record recenti", Modifier.padding(top = Spacing.xs)) }
            item {
                GlassCard(contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.xs), verticalArrangement = Arrangement.Top) {
                    records.forEachIndexed { i, r ->
                        if (i > 0) HorizontalDivider(thickness = Size.hairline, color = PlateauTheme.extras.glassChip)
                        RecordRow(r)
                    }
                }
            }
            item {
                GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        OrbIcon(PlateauIcons.Bulb, tone = OrbTone.Dusk, size = Size.orbSmall)
                        Text("Doppia progressione", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Text(
                        if (applied) "Fatto: la prossima Panca piana parte da 82,5 kg."
                        else "Hai chiuso 4 × 10 su Panca piana per 2 settimane. Alza il carico di 2,5 kg.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!applied) PlateauSecondaryButton("Applica +2,5 kg", onClick = { applied = true }) // TODO: aggiornare targetWeight
                }
            }
        }
    }
    if (showPicker) {
        FilterSheet(title = "Esercizio", onDismiss = { showPicker = false }) {
            exercises.forEachIndexed { i, e ->
                MetricCard(
                    icon = null,
                    orbLabel = e.name.take(1),
                    tone = if (i == selected) OrbTone.Ember else OrbTone.Dusk,
                    value = e.name,
                    valueStyle = MaterialTheme.typography.titleMedium,
                    caption = "${e.muscle} · e1RM ${e.e1rm.it()} kg",
                    onClick = { selected = i; showPicker = false },
                    trailing = if (i == selected) { { MuscleChip("Attivo", emphasized = true) } } else null,
                )
            }
        }
    }
}

/** Punto i di n distribuiti sugli ultimi 30 giorni: "oggi", "15 giorni fa". */
private fun trendPointLabel(i: Int, n: Int): String {
    val daysAgo = if (n < 2) 0 else ((n - 1 - i) * 30f / (n - 1)).roundToInt()
    return if (daysAgo == 0) "oggi" else "$daysAgo giorni fa"
}

/** Riga di un record: orb del muscolo, esercizio e quando; a destra la serie in Space Grotesk, "Nuovo" se è recente. */
@Composable
private fun RecordRow(r: RecordUi) {
    val (icon, tone) = muscleIcon(r.muscleId)
    Row(
        Modifier.fillMaxWidth().heightIn(min = Size.setRowMin).padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        OrbIcon(icon, tone = tone, size = Size.orbSmall)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(r.exercise, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                if (r.isNew) "Nuovo record, ${r.whenText}" else r.whenText,
                style = MaterialTheme.typography.bodySmall,
                color = if (r.isNew) PlateauTheme.extras.progressText else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(r.set, style = NumberMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Preview(name = "Progressi · scuro", widthDp = 380, heightDp = 900)
@Composable
private fun ProgressDarkPreview() = PlateauTheme(darkTheme = true) { ProgressContent(SampleExercises, SampleRecords) }

@Preview(name = "Progressi · chiaro", widthDp = 380, heightDp = 900)
@Composable
private fun ProgressLightPreview() = PlateauTheme(darkTheme = false) { ProgressContent(SampleExercises, SampleRecords) }
