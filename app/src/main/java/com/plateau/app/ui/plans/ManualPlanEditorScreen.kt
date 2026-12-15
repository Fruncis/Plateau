package com.plateau.app.ui.plans

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.domain.service.PlanDraftError
import com.plateau.app.domain.service.PlanDraftValidator
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.EmptyState
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.GlassTextField
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.GlowMood
import com.plateau.app.ui.components.LevelTiles
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.PlateauSecondaryButton
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

/** Esercizio aperto nel foglio di modifica. */
private data class Editing(val day: Int, val item: Int)

@Composable
fun ManualPlanEditorScreen(viewModel: PlanEditorViewModel, onDone: () -> Unit) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(state.savedPlanId) { if (state.savedPlanId != null) onDone() }
    var editing by rememberSaveable(stateSaver = androidx.compose.runtime.saveable.listSaver(
        save = { e -> if (e == null) emptyList() else listOf(e.day, e.item) },
        restore = { l -> if (l.size == 2) Editing(l[0], l[1]) else null },
    )) { mutableStateOf<Editing?>(null) }
    ManualPlanEditorContent(
        state = state,
        actions = EditorActions(
            onBack = onDone,
            onName = viewModel::onNameChange,
            onLevel = viewModel::onLevelChange,
            onAddDay = viewModel::addDay,
            onRemoveDay = viewModel::removeDay,
            onDayLabel = viewModel::onDayLabelChange,
            onDayWeekday = viewModel::onDayWeekdayChange,
            onOpenPicker = viewModel::openPicker,
            onEditItem = { d, i -> editing = Editing(d, i) },
            onSave = { viewModel.save(activate = true) },
        ),
    )
    editing?.let { e ->
        val day = state.days.getOrNull(e.day)
        val item = day?.items?.getOrNull(e.item)
        if (item == null) { editing = null; return@let }
        PrescriptionSheet(
            name = item.exerciseName,
            muscleId = item.primaryMuscleId,
            equipment = item.equipment,
            context = day.label,
            sets = item.sets, repsMin = item.repsMin, repsMax = item.repsMax, restSec = item.restSec,
            onChange = { s, min, max, rest -> viewModel.updateItem(e.day, e.item, s, min, max, rest) },
            onReplace = { editing = null; viewModel.openPickerToReplace(e.day, e.item) },
            onRemove = { editing = null; viewModel.removeItem(e.day, e.item) },
            onDismiss = { editing = null },
        )
    }
    if (state.pickerDayIndex != null) {
        CatalogPickerSheet(
            query = state.query, onQuery = viewModel::onQueryChange, results = state.results,
            onPick = viewModel::pickExercise, onDismiss = viewModel::closePicker,
            title = if (state.replaceItemIndex != null) "Sostituisci esercizio" else "Aggiungi esercizio",
        )
    }
}

internal data class EditorActions(
    val onBack: () -> Unit = {},
    val onName: (String) -> Unit = {},
    val onLevel: (Int) -> Unit = {},
    val onAddDay: () -> Unit = {},
    val onRemoveDay: (Int) -> Unit = {},
    val onDayLabel: (Int, String) -> Unit = { _, _ -> },
    val onDayWeekday: (Int, Int?) -> Unit = { _, _ -> },
    val onOpenPicker: (Int) -> Unit = {},
    val onEditItem: (Int, Int) -> Unit = { _, _ -> },
    val onSave: () -> Unit = {},
)

@Composable
internal fun ManualPlanEditorContent(state: PlanEditorUiState, actions: EditorActions) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val list = rememberLazyListState()
    // Dopo "Salva scheda" con errori: la lista va al primo da correggere (il nome, o il primo giorno)
    LaunchedEffect(state.draftErrors) {
        val target = when {
            PlanDraftError.BlankName in state.draftErrors -> 1
            state.firstErrorDay != null -> DAYS_FIRST_ITEM + state.firstErrorDay
            else -> null
        }
        if (target != null) list.animateScrollToItem(target)
    }
    GlowBackdrop(mood = GlowMood.Day) {
        Column(Modifier.fillMaxSize().padding(top = top + Spacing.sm, bottom = bottom + Spacing.lg)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(PlateauIcons.Back, contentDescription = "Indietro", onClick = actions.onBack)
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                state = list,
                contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item { ScreenHeader(title = "Componi la", accent = "scheda") }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        GlassTextField(state.name, actions.onName, placeholder = "Nome della scheda")
                        if (PlanDraftError.BlankName in state.draftErrors) {
                            Text(state.errorText(PlanDraftError.BlankName), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                item { LevelTiles(state.level, actions.onLevel) }
                if (state.days.isEmpty()) {
                    item { EmptyState("Nessun giorno ancora", "Aggiungi il primo giorno, poi scegli gli esercizi dal catalogo.", Modifier.padding(vertical = Spacing.md)) }
                }
                itemsIndexed(state.days) { d, day ->
                    val errors = PlanDraftValidator.dayErrors(state.draftErrors, d)
                    DayCard(d, day, errors.map(state::errorText), errors.mapNotNull { PlanDraftValidator.itemOf(it)?.second }.toSet(), actions)
                }
                item {
                    PlateauSecondaryButton(
                        if (state.days.isEmpty()) "Aggiungi il primo giorno" else "Aggiungi giorno",
                        icon = PlateauIcons.Plus,
                        onClick = actions.onAddDay,
                    )
                }
                // Solo gli errori senza un giorno preciso restano qui in fondo
                state.draftErrors.filter { it is PlanDraftError.NoDays }.forEach { e ->
                    item { Text(state.errorText(e), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
                }
            }
            PlateauButton(
                if (state.isSaving) "Salvataggio…" else "Salva scheda",
                onClick = actions.onSave,
                enabled = !state.isSaving,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
            )
        }
    }
}

@Composable
private fun DayCard(d: Int, day: EditorDay, errors: List<String>, errorItems: Set<Int>, actions: EditorActions) {
    val sets = day.items.sumOf { it.sets }
    val minutes = day.items.sumOf { estimatedMinutes(it.sets, it.restSec) }
    // un giorno da correggere ha il bordo rosso
    val border = if (errors.isNotEmpty()) Modifier.border(Size.hairline, MaterialTheme.colorScheme.error, MaterialTheme.shapes.medium) else Modifier
    GlassCard(border, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            GlassTextField(day.label, { actions.onDayLabel(d, it) }, placeholder = "Nome del giorno", modifier = Modifier.weight(1f))
            CircleIconButton(PlateauIcons.Trash, contentDescription = "Togli ${day.label}", onClick = { actions.onRemoveDay(d) })
        }
        WeekdayPicker(day.weekday, { actions.onDayWeekday(d, it) })
        errors.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        Column {
            day.items.forEachIndexed { i, item ->
                if (i > 0) HorizontalDivider(thickness = Size.hairline, color = PlateauTheme.extras.glassChip)
                ExerciseSummaryRow(
                    name = item.exerciseName, muscleId = item.primaryMuscleId, equipment = item.equipment,
                    sets = item.sets, repsMin = item.repsMin, repsMax = item.repsMax, restSec = item.restSec,
                    isError = i in errorItems,
                    onClick = { actions.onEditItem(d, i) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { actions.onOpenPicker(d) }, modifier = Modifier.heightIn(min = Size.minTouch)) {
                Text("+ Aggiungi esercizio", style = MaterialTheme.typography.labelLarge, color = PlateauTheme.extras.accentText)
            }
            if (day.items.isNotEmpty()) {
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                SectionLabel("$sets serie · ≈ $minutes min")
            }
        }
    }
}

/** Nella LazyColumn i giorni vengono dopo titolo, nome e livello. */
private const val DAYS_FIRST_ITEM = 3

private val PreviewEditor = PlanEditorUiState(
    name = "Upper / Lower",
    days = listOf(
        EditorDay(1, "Upper A", listOf(
            EditorItem("ex1", "Panca piana", true, 4, 6, 10, 120, "chest", "barbell"),
            EditorItem("ex2", "Trazioni alla sbarra", true, 3, 8, 12, 90, "back", "bodyweight"),
            EditorItem("ex3", "Alzate laterali con manubri", false, 3, 15, 12, 60, "shoulders", "dumbbell"),
        )),
        EditorDay(3, "Lower A"),
    ),
    draftErrors = listOf(PlanDraftError.DayWithoutExercises(1), PlanDraftError.RepsMinGreaterThanMax(0, 2)),
)

@Preview(name = "Editor · chiaro", widthDp = 380, heightDp = 900)
@Composable
private fun EditorLight() = PlateauTheme(darkTheme = false) { ManualPlanEditorContent(PreviewEditor, EditorActions()) }

@Preview(name = "Editor · scuro", widthDp = 380, heightDp = 900)
@Composable
private fun EditorDark() = PlateauTheme(darkTheme = true) { ManualPlanEditorContent(PreviewEditor, EditorActions()) }

@Preview(name = "Editor vuoto · chiaro", widthDp = 380, heightDp = 820)
@Composable
private fun EditorEmptyLight() = PlateauTheme(darkTheme = false) { ManualPlanEditorContent(PlanEditorUiState(), EditorActions()) }
