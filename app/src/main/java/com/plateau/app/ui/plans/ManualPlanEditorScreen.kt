package com.plateau.app.ui.plans

import com.plateau.app.ui.components.GlowBackdrop
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.domain.service.PlanDraftError
import com.plateau.app.domain.service.PlanDraftValidator
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

@Composable
fun ManualPlanEditorScreen(viewModel: PlanEditorViewModel, onDone: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.savedPlanId) { if (state.savedPlanId != null) onDone() }
    ManualPlanEditorContent(
        state = state,
        onBack = onDone,
        onName = viewModel::onNameChange,
        onLevel = viewModel::onLevelChange,
        onAddDay = viewModel::addDay,
        onRemoveDay = viewModel::removeDay,
        onDayLabel = viewModel::onDayLabelChange,
        onDayWeekday = viewModel::onDayWeekdayChange,
        onOpenPicker = viewModel::openPicker,
        onRemoveItem = viewModel::removeItem,
        onUpdateItem = viewModel::updateItem,
        onSave = { viewModel.save(activate = true) }
    )
    if (state.pickerDayIndex != null) {
        ExercisePickerDialog(state.query, state.results, viewModel::onQueryChange, viewModel::pickExercise, viewModel::closePicker)
    }
}

@Composable
internal fun ManualPlanEditorContent(
    state: PlanEditorUiState,
    onBack: () -> Unit,
    onName: (String) -> Unit,
    onLevel: (Int) -> Unit,
    onAddDay: () -> Unit,
    onRemoveDay: (Int) -> Unit,
    onDayLabel: (Int, String) -> Unit,
    onDayWeekday: (Int, Int?) -> Unit,
    onOpenPicker: (Int) -> Unit,
    onRemoveItem: (Int, Int) -> Unit,
    onUpdateItem: (Int, Int, Int, Int, Int, Int) -> Unit,
    onSave: () -> Unit
) {
    GlowBackdrop {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(horizontal = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro") }
                Text("Nuova scheda", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg)
            ) {
                val nameError = PlanDraftError.BlankName in state.draftErrors
                OutlinedTextField(
                    state.name, onName, label = { Text("Nome della scheda") }, singleLine = true, isError = nameError,
                    supportingText = if (nameError) { { Text(PlanDraftValidator.message(PlanDraftError.BlankName)) } } else null,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    listOf(1 to "Beginner", 2 to "Intermedio", 3 to "Esperto").forEach { (lvl, label) ->
                        FilterChip(selected = state.level == lvl, onClick = { onLevel(lvl) }, label = { Text(label) })
                    }
                }
                state.days.forEachIndexed { d, day ->
                    DayEditor(d, day, onRemoveDay, onDayLabel, onDayWeekday, onOpenPicker, onRemoveItem, onUpdateItem, dayErrors(state, d, day))
                }
                OutlinedButton(onClick = onAddDay) { Text("Aggiungi giorno") }
                // Solo gli errori senza un posto preciso restano qui in fondo.
                state.draftErrors.filter { it is PlanDraftError.NoDays }.forEach {
                    Text(PlanDraftValidator.message(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
            }
            PlateauButton(
                "Salva",
                onClick = onSave,
                enabled = !state.isSaving,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.lg)
            )
        }
    }
}

@Composable
private fun DayEditor(
    d: Int,
    day: EditorDay,
    onRemoveDay: (Int) -> Unit,
    onDayLabel: (Int, String) -> Unit,
    onDayWeekday: (Int, Int?) -> Unit,
    onOpenPicker: (Int) -> Unit,
    onRemoveItem: (Int, Int) -> Unit,
    onUpdateItem: (Int, Int, Int, Int, Int, Int) -> Unit,
    errors: List<String> = emptyList()
) {
    Surface(
        modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large,
        border = if (errors.isNotEmpty()) androidx.compose.foundation.BorderStroke(Size.chartGrid, MaterialTheme.colorScheme.error) else null
    ) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            errors.forEach { Text("! $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(day.label, { onDayLabel(d, it) }, label = { Text("Etichetta") }, singleLine = true, modifier = Modifier.weight(1f))
                TextButton(onClick = { onRemoveDay(d) }) { Text("Rimuovi") }
            }
            ManualWeekdayPicker(day.weekday) { onDayWeekday(d, it) }
            day.items.forEachIndexed { i, item ->
                ItemEditor(item, onRemove = { onRemoveItem(d, i) }) { sets, min, max, rest -> onUpdateItem(d, i, sets, min, max, rest) }
            }
            OutlinedButton(onClick = { onOpenPicker(d) }) { Text("Aggiungi esercizio") }
        }
    }
}

/** Errori che riguardano il giorno [d]: senza esercizi, prescrizioni non valide, giorno della settimana doppio. */
private fun dayErrors(state: PlanEditorUiState, d: Int, day: EditorDay): List<String> = state.draftErrors.mapNotNull { e ->
    when (e) {
        is PlanDraftError.DayWithoutExercises -> if (e.dayIndex == d) "Aggiungi almeno un esercizio" else null
        is PlanDraftError.RepsMinGreaterThanMax -> if (e.dayIndex == d) "${day.items.getOrNull(e.itemIndex)?.exerciseName}: ripetizioni minime oltre le massime" else null
        is PlanDraftError.SetsLessThanOne -> if (e.dayIndex == d) "${day.items.getOrNull(e.itemIndex)?.exerciseName}: serve almeno una serie" else null
        is PlanDraftError.InvalidReps -> if (e.dayIndex == d) "${day.items.getOrNull(e.itemIndex)?.exerciseName}: ripetizioni non valide" else null
        is PlanDraftError.DuplicateWeekday -> if (day.weekday == e.weekday) "Un altro giorno usa lo stesso giorno della settimana" else null
        is PlanDraftError.InvalidWeekday -> if (e.dayIndex == d) PlanDraftValidator.message(e) else null
        else -> null
    }
}

@Composable
internal fun ManualWeekdayPicker(selected: Int?, onSelect: (Int?) -> Unit) {
    val labels = listOf("Lun", "Mar", "Mer", "Gio", "Ven", "Sab", "Dom")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text("Nessuno") })
        labels.forEachIndexed { i, label ->
            FilterChip(selected = selected == i + 1, onClick = { onSelect(i + 1) }, label = { Text(label) })
        }
    }
}

@Composable
private fun ItemEditor(item: EditorItem, onRemove: () -> Unit, onChange: (Int, Int, Int, Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item.exerciseName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            TextButton(onClick = onRemove) { Text("Rimuovi") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            NumberField("Serie", item.sets, Modifier.weight(1f)) { onChange(it, item.repsMin, item.repsMax, item.restSec) }
            NumberField("Rip. min", item.repsMin, Modifier.weight(1f)) { onChange(item.sets, it, item.repsMax, item.restSec) }
            NumberField("Rip. max", item.repsMax, Modifier.weight(1f)) { onChange(item.sets, item.repsMin, it, item.restSec) }
            NumberField("Recupero s", item.restSec, Modifier.weight(1f)) { onChange(item.sets, item.repsMin, item.repsMax, it) }
        }
    }
}

@Composable
private fun NumberField(label: String, value: Int, modifier: Modifier, onValue: (Int) -> Unit) {
    OutlinedTextField(
        value = value.toString(),
        onValueChange = { text -> text.filter(Char::isDigit).take(4).toIntOrNull()?.let(onValue) ?: onValue(0) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

@Composable
internal fun ExercisePickerDialog(
    query: String,
    results: List<Exercise>,
    onQuery: (String) -> Unit,
    onPick: (Exercise) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Chiudi") } },
        title = { Text("Scegli un esercizio") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(query, onQuery, label = { Text("Cerca") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = Size.chartHeight * 2)) {
                    items(results, key = { it.id }) { ex ->
                        Text(
                            ex.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth().heightIn(min = Size.minTouch).clickable { onPick(ex) }.padding(vertical = Spacing.sm)
                        )
                    }
                }
            }
        }
    )
}

private val PreviewEditor = PlanEditorUiState(
    name = "Forza",
    days = listOf(EditorDay(1, "Push", listOf(EditorItem("ex", "Panca piana", true, 4, 6, 10, 120))))
)

@Preview(name = "Editor scuro")
@Composable
private fun EditorDark() = PlateauTheme(darkTheme = true) {
    ManualPlanEditorContent(PreviewEditor, {}, {}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, { _, _ -> }, { _, _, _, _, _, _ -> }, {})
}

@Preview(name = "Editor chiaro")
@Composable
private fun EditorLight() = PlateauTheme(darkTheme = false) {
    ManualPlanEditorContent(PreviewEditor, {}, {}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, { _, _ -> }, { _, _, _, _, _, _ -> }, {})
}
