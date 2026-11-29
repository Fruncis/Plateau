package com.plateau.app.ui.plans

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.GlassTextField
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.GlowMood
import com.plateau.app.ui.components.MuscleChip
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.SegmentedPill
import com.plateau.app.ui.components.ValueStepper
import com.plateau.app.ui.components.glass
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

@Composable
fun NewPlanScreen(viewModel: NewPlanViewModel, onBack: () -> Unit, onCreated: (String) -> Unit, onImport: (String) -> Unit) {
    NewPlanContent(
        onBack = onBack,
        onCreate = { name, goal, days, activate -> viewModel.create(name, goal, days, activate, onCreated) },
        onImport = onImport,
    )
}

/** Giorno della scheda in costruzione. */
private data class DraftDay(val label: String, val weekday: Int?)

private fun draftDays(template: PlanTemplate, count: Int): List<DraftDay> {
    val weekdays = defaultWeekdays(count)
    return List(count) { i -> DraftDay(template.dayLabels[i], weekdays.getOrNull(i)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewPlanContent(
    onBack: () -> Unit,
    onCreate: (name: String, goal: String, days: List<Pair<String, Int?>>, activate: Boolean) -> Unit,
    onImport: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var goal by rememberSaveable { mutableIntStateOf(0) }
    var template by rememberSaveable { mutableStateOf(PlanTemplate.PushPullLegs) }
    var count by rememberSaveable { mutableIntStateOf(PlanTemplate.PushPullLegs.defaultDays) }
    var activate by rememberSaveable { mutableStateOf(true) }
    var showImport by rememberSaveable { mutableStateOf(false) }
    val days = remember { mutableStateListOf<DraftDay>().apply { addAll(draftDays(PlanTemplate.PushPullLegs, PlanTemplate.PushPullLegs.defaultDays)) } }
    fun rebuild() { days.clear(); days.addAll(draftDays(template, count)) }

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    GlowBackdrop(mood = GlowMood.Day) {
        Column(Modifier.fillMaxSize().padding(top = top + Spacing.sm, bottom = bottom + Spacing.lg)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg)) {
                CircleIconButton(PlateauIcons.Back, contentDescription = "Indietro", onClick = onBack)
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item { ScreenHeader(eyebrow = "Nuova scheda", title = "Costruisci la tua", accent = "scheda") }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        SectionLabel("Nome")
                        GlassTextField(name, { name = it }, placeholder = template.label)
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        SectionLabel("Obiettivo")
                        SegmentedPill(Goals.map { it.second }, goal, onSelect = { goal = it })
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        SectionLabel("Struttura")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            PlanTemplate.entries.forEach { t ->
                                MuscleChip(t.label, emphasized = t == template, onClick = { template = t; count = t.defaultDays; rebuild() })
                            }
                        }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        SectionLabel("Allenamenti a settimana")
                        ValueStepper(
                            count.toDouble(), "$count", if (count == 1) "giorno" else "giorni",
                            onMinus = { if (count > 1) { count--; rebuild() } },
                            onPlus = { if (count < 7) { count++; rebuild() } },
                            minusLabel = "Un giorno in meno", plusLabel = "Un giorno in più",
                            canMinus = count > 1, canPlus = count < 7,
                        )
                    }
                }
                item { SectionLabel("Giorni", Modifier.padding(top = Spacing.xs)) }
                items(days.size) { i ->
                    val d = days[i]
                    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        GlassTextField(d.label, { days[i] = d.copy(label = it) }, placeholder = "Giorno ${i + 1}")
                        WeekdayPicker(selected = d.weekday, onSelect = { days[i] = d.copy(weekday = it) })
                    }
                }
                item {
                    GlassCard(onClick = { activate = !activate }, onClickLabel = "Rendi attiva") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                                Text("Rendila la scheda attiva", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text("La scheda attiva di adesso andrà in archivio.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = activate,
                                onCheckedChange = { activate = it },
                                colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary, checkedThumbColor = MaterialTheme.colorScheme.onPrimary),
                            )
                        }
                    }
                }
                item {
                    TextButton(onClick = { showImport = true }, modifier = Modifier.heightIn(min = Size.minTouch)) {
                        Text("Hai già allenamenti in un'altra app? Importa lo storico", style = MaterialTheme.typography.titleSmall, color = PlateauTheme.extras.accentText)
                    }
                }
            }
            PlateauButton(
                "Crea scheda",
                onClick = {
                    val planName = name.ifBlank { template.label }
                    onCreate(planName, Goals[goal].first, days.map { it.label.ifBlank { "Giorno" } to it.weekday }, activate)
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
            )
        }
    }
    if (showImport) ImportSheet(onDismiss = { showImport = false }, onImport = { showImport = false; onImport(it) })
}

/** Importa lo storico: incolla il testo (Strong, note, messaggio del coach) e passa alla revisione. */
@Composable
private fun ImportSheet(onDismiss: () -> Unit, onImport: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    FilterSheet(title = "Importa lo storico", onDismiss = onDismiss) {
        Text("Un esercizio per riga, per esempio \"Panca piana 4x8 80kg\". Le serie finiscono nei tuoi progressi.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth().heightIn(min = Size.photoFrame).glass(MaterialTheme.shapes.small).padding(Spacing.md),
        )
        PlateauButton("Rivedi importazione", onClick = { onImport(text) }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth())
    }
}

@Preview(name = "Nuova scheda · chiaro", widthDp = 380, heightDp = 1400)
@Composable
private fun NewPlanPreview() = PlateauTheme(darkTheme = false) { NewPlanContent({}, { _, _, _, _ -> }, {}) }

@Preview(name = "Nuova scheda · scuro", widthDp = 380, heightDp = 1400)
@Composable
private fun NewPlanDarkPreview() = PlateauTheme(darkTheme = true) { NewPlanContent({}, { _, _, _, _ -> }, {}) }
