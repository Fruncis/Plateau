package com.plateau.app.ui.plans

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.entity.PlanDay
import com.plateau.app.data.local.entity.PlanExercise
import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.domain.model.PlanExerciseWithDetails
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.EmptyState
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.GlassTextField
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.GlowMood
import com.plateau.app.ui.components.MetricCard
import com.plateau.app.ui.components.OrbIcon
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.PlateauSecondaryButton
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.SearchPill
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.ValueStepper
import com.plateau.app.ui.components.it
import com.plateau.app.ui.components.muscleIcon
import com.plateau.app.ui.components.muscleName
import com.plateau.app.ui.components.orb
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import kotlinx.coroutines.delay

/** Azioni di modifica: ognuna si salva subito. */
data class PlanEditorActions(
    val rename: (String) -> Unit,
    val updateDay: (PlanDay) -> Unit,
    val deleteDay: (String) -> Unit,
    val addDay: (String) -> Unit,
    val update: (PlanExercise) -> Unit,
    val remove: (String) -> Unit,
    val addExercise: (dayId: String, exerciseId: String) -> Unit,
)

@Composable
fun PlanEditorScreen(viewModel: PlanEditorViewModel, onDone: () -> Unit) {
    val plan by viewModel.plan.collectAsState()
    val catalog by viewModel.catalog.collectAsState()
    PlanEditorContent(
        state = plan,
        catalog = catalog,
        onDone = onDone,
        actions = PlanEditorActions(
            viewModel::rename, viewModel::updateDay, viewModel::deleteDay, viewModel::addDay,
            viewModel::update, viewModel::remove, viewModel::addExercise,
        ),
    )
}

@Composable
private fun PlanEditorContent(state: Loadable<PlanDetail?>, catalog: List<Exercise>, onDone: () -> Unit, actions: PlanEditorActions) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val plan = (state as? Loadable.Ready)?.value
    var pickerForDay by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf<String?>(null) }

    GlowBackdrop(mood = GlowMood.Day) {
        Column(Modifier.fillMaxSize().padding(top = top + Spacing.sm, bottom = bottom + Spacing.lg)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg)) {
                CircleIconButton(PlateauIcons.Back, contentDescription = "Indietro", onClick = onDone)
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                if (plan == null) {
                    if (state is Loadable.Ready) item { EmptyState("Scheda non trovata", "Potrebbe essere stata eliminata.") }
                } else {
                    item { ScreenHeader(eyebrow = "Modifica scheda", title = plan.plan.name) }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            SectionLabel("Nome")
                            DebouncedField(plan.plan.id, plan.plan.name, "Nome della scheda", actions.rename)
                        }
                    }
                    items(plan.days, key = { it.day.id }) { day ->
                        DayEditor(
                            day = day,
                            actions = actions,
                            onAddExercise = { pickerForDay = day.day.id },
                            onDelete = { confirmDelete = day.day.id },
                        )
                    }
                    item {
                        PlateauSecondaryButton(
                            "Aggiungi giorno",
                            icon = PlateauIcons.Plus,
                            onClick = { actions.addDay("Giorno ${plan.days.size + 1}") },
                        )
                    }
                }
            }
            PlateauButton("Fatto", onClick = onDone, modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg))
        }
    }

    pickerForDay?.let { dayId ->
        ExercisePickerSheet(catalog, onDismiss = { pickerForDay = null }, onPick = { actions.addExercise(dayId, it); pickerForDay = null })
    }
    confirmDelete?.let { dayId ->
        val label = plan?.days?.firstOrNull { it.day.id == dayId }?.day?.label ?: "questo giorno"
        FilterSheet(title = "Rimuovere $label?", onDismiss = { confirmDelete = null }) {
            Text("Spariscono anche gli esercizi del giorno. Non si può annullare.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PlateauButton("Rimuovi $label", icon = PlateauIcons.Trash, onClick = { actions.deleteDay(dayId); confirmDelete = null }, modifier = Modifier.fillMaxWidth())
            PlateauSecondaryButton("Annulla", onClick = { confirmDelete = null }, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

/** Campo di testo che salva 400 ms dopo l'ultima modifica. */
@Composable
private fun DebouncedField(key: String, initial: String, placeholder: String, onSave: (String) -> Unit) {
    var text by rememberSaveable(key) { mutableStateOf(initial) }
    LaunchedEffect(text) {
        if (text == initial) return@LaunchedEffect
        delay(400)
        onSave(text)
    }
    GlassTextField(value = text, onValueChange = { text = it }, placeholder = placeholder)
}

@Composable
private fun DayEditor(day: PlanDayWithExercises, actions: PlanEditorActions, onAddExercise: () -> Unit, onDelete: () -> Unit) {
    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Box(Modifier.weight(1f)) {
                DebouncedField(day.day.id, day.day.label, "Nome del giorno") { actions.updateDay(day.day.copy(label = it.trim().ifBlank { day.day.label })) }
            }
            CircleIconButton(PlateauIcons.Trash, contentDescription = "Rimuovi ${day.day.label}", onClick = onDelete)
        }
        WeekdayPicker(selected = day.day.weekday, onSelect = { actions.updateDay(day.day.copy(weekday = it)) })
        day.exercises.forEachIndexed { i, pe ->
            if (i > 0) HorizontalDivider(thickness = Size.hairline, color = PlateauTheme.extras.glassChip)
            ExerciseEditor(pe, actions)
        }
        PlateauSecondaryButton("Aggiungi esercizio", icon = PlateauIcons.Plus, onClick = onAddExercise)
    }
}

/** Sette giorni L…D: tocca per assegnare il giorno, tocca di nuovo per toglierlo. */
@Composable
fun WeekdayPicker(selected: Int?, onSelect: (Int?) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        WeekdayShort.forEachIndexed { i, short ->
            val iso = i + 1
            val on = selected == iso
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = Size.minTouch)
                    .clickable(role = Role.RadioButton) { onSelect(if (on) null else iso) }
                    .semantics { this.selected = on; contentDescription = WeekdayNames[i] },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(Size.weekRing)
                        .clip(CircleShape)
                        .then(if (on) Modifier.orb() else Modifier.background(PlateauTheme.extras.glassChip)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(short, style = MaterialTheme.typography.titleSmall, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ExerciseEditor(pe: PlanExerciseWithDetails, actions: PlanEditorActions) {
    val p = pe.planExercise
    val (icon, tone) = muscleIcon(pe.exercise.primaryMuscleId)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            OrbIcon(icon, tone = tone, size = Size.orbSmall)
            Column(Modifier.weight(1f)) {
                Text(pe.exercise.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(muscleName(pe.exercise.primaryMuscleId), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            CircleIconButton(PlateauIcons.Trash, contentDescription = "Rimuovi ${pe.exercise.name}", onClick = { actions.remove(p.id) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ValueStepper(
                p.sets.toDouble(), "${p.sets}", "serie",
                onMinus = { if (p.sets > 1) actions.update(p.copy(sets = p.sets - 1)) },
                onPlus = { actions.update(p.copy(sets = p.sets + 1)) },
                minusLabel = "Una serie in meno", plusLabel = "Una serie in più", modifier = Modifier.weight(1f),
                canMinus = p.sets > 1,
            )
            ValueStepper(
                p.repsMin.toDouble(), if (p.repsMin == p.repsMax) "${p.repsMin}" else "${p.repsMin}–${p.repsMax}", "reps",
                onMinus = { if (p.repsMin > 1) actions.update(p.copy(repsMin = p.repsMin - 1, repsMax = p.repsMax - 1)) },
                onPlus = { actions.update(p.copy(repsMin = p.repsMin + 1, repsMax = p.repsMax + 1)) },
                minusLabel = "Meno ripetizioni", plusLabel = "Più ripetizioni", modifier = Modifier.weight(1f),
                canMinus = p.repsMin > 1,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            val kg = p.targetWeight ?: 0.0
            ValueStepper(
                kg, if (p.targetWeight == null) "—" else kg.it(), "kg",
                onMinus = { actions.update(p.copy(targetWeight = (kg - 2.5).takeIf { it > 0.0 })) },
                onPlus = { actions.update(p.copy(targetWeight = kg + 2.5)) },
                minusLabel = "Togli 2,5 kg", plusLabel = "Aggiungi 2,5 kg", modifier = Modifier.weight(1f),
                canMinus = p.targetWeight != null,
            )
            ValueStepper(
                p.restSec.toDouble(), "${p.restSec}", "s",
                onMinus = { if (p.restSec > 15) actions.update(p.copy(restSec = p.restSec - 15)) },
                onPlus = { actions.update(p.copy(restSec = p.restSec + 15)) },
                minusLabel = "Recupero più breve", plusLabel = "Recupero più lungo", modifier = Modifier.weight(1f),
                canMinus = p.restSec > 15,
            )
        }
    }
}

/** Cerca nel catalogo e aggiungi un esercizio al giorno. */
@Composable
fun ExercisePickerSheet(catalog: List<Exercise>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    FilterSheet(title = "Aggiungi esercizio", onDismiss = onDismiss) {
        SearchPill(value = query, onValueChange = { query = it }, placeholder = "Cerca nel catalogo")
        val results = catalog.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }.take(30)
        if (results.isEmpty()) {
            Text("Nessun esercizio trovato.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            results.forEach { ex ->
                val (icon, tone) = muscleIcon(ex.primaryMuscleId)
                MetricCard(
                    icon = icon, tone = tone, value = ex.name, valueStyle = MaterialTheme.typography.titleMedium,
                    caption = muscleName(ex.primaryMuscleId), onClick = { onPick(ex.id) },
                    trailing = { com.plateau.app.ui.components.Chevron() },
                )
            }
        }
    }
}

@Preview(name = "Modifica scheda · chiaro", widthDp = 380, heightDp = 1200)
@Composable
private fun PlanEditorPreview() = PlateauTheme(darkTheme = false) {
    PlanEditorContent(Loadable.Ready(previewPlan()), emptyList(), {}, PlanEditorActions({}, {}, {}, {}, {}, {}, { _, _ -> }))
}

@Preview(name = "Modifica scheda · scuro", widthDp = 380, heightDp = 1200)
@Composable
private fun PlanEditorDarkPreview() = PlateauTheme(darkTheme = true) {
    PlanEditorContent(Loadable.Ready(previewPlan()), emptyList(), {}, PlanEditorActions({}, {}, {}, {}, {}, {}, { _, _ -> }))
}
