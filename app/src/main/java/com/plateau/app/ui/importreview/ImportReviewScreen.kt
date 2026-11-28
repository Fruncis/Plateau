package com.plateau.app.ui.importreview

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.seed.CatalogSeed
import com.plateau.app.domain.model.CustomExerciseDraft
import com.plateau.app.domain.model.MatchStatus
import com.plateau.app.domain.service.ExerciseMatcher
import com.plateau.app.ui.components.MuscleChip
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.StepErrorCard
import com.plateau.app.ui.plans.ExercisePickerDialog
import com.plateau.app.ui.plans.WeekdayPicker
import com.plateau.app.ui.session.formatWeight
import com.plateau.app.ui.session.parseDecimal
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Spacing

@Composable
fun ImportReviewRoute(
    viewModel: ImportReviewViewModel,
    importId: String,
    onCancel: () -> Unit,
    onImported: () -> Unit,
    onBackToImport: () -> Unit = onCancel
) {
    LaunchedEffect(importId) { viewModel.load(importId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.importedPlanId) { if (state.importedPlanId != null) onImported() }
    val cancel = { viewModel.onCancel(); onCancel() }
    BackHandler(onBack = cancel)
    ImportReviewContent(
        state = state,
        actions = ReviewActions(
            onCancel = cancel,
            onName = viewModel::onNameChange,
            onWeekday = viewModel::onWeekdayChange,
            onEdit = viewModel::onItemEdit,
            onResolve = viewModel::onResolve,
            onCreateCustom = viewModel::onCreateCustom,
            onIgnore = viewModel::onIgnore,
            onConfirm = viewModel::onConfirm,
            onBackToImport = { viewModel.onCancel(); onBackToImport() }
        )
    )
}

internal data class ReviewActions(
    val onCancel: () -> Unit = {},
    val onName: (String) -> Unit = {},
    val onWeekday: (Int, Int?) -> Unit = { _, _ -> },
    val onEdit: (Int, Int, Int, Int, Int, Int, Double?) -> Unit = { _, _, _, _, _, _, _ -> },
    val onResolve: (Int, Int, String) -> Unit = { _, _, _ -> },
    val onCreateCustom: (Int, Int, CustomExerciseDraft) -> Unit = { _, _, _ -> },
    val onIgnore: (Int, Int) -> Unit = { _, _ -> },
    val onConfirm: (Boolean) -> Unit = {},
    val onBackToImport: () -> Unit = {}
)

private data class Target(val day: Int, val item: Int, val rawName: String)

@Composable
internal fun ImportReviewContent(state: ImportReviewUiState, actions: ReviewActions) {
    var activate by rememberSaveable(state.activateByDefault) { mutableStateOf(state.activateByDefault) }
    var picking by remember { mutableStateOf<Target?>(null) }
    var creating by remember { mutableStateOf<Target?>(null) }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(horizontal = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = actions.onCancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Annulla import") }
                Text("Rivedi la scheda", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg)
            ) {
                if (state.isLoading) {
                    Text("Lettura della scheda…", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // Errori senza un giorno preciso: il testo non è più disponibile o il salvataggio è fallito.
                state.errors.distinct().filter { it is ReviewError.UnknownImport || it is ReviewError.SaveFailed }.forEach {
                    StepErrorCard(reviewErrorMessage(it), if (it is ReviewError.UnknownImport) "Torna all'import" else "Riprova") {
                        if (it is ReviewError.UnknownImport) actions.onBackToImport() else actions.onConfirm(activate)
                    }
                }
                if (!state.isLoading && state.days.isNotEmpty()) {
                    Text(
                        "${state.resolvedCount} esercizi riconosciuti, ${state.toReviewCount} da controllare",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(state.name, actions.onName, label = { Text("Nome della scheda") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (!state.isLoading && state.days.all { it.items.isEmpty() } && state.errors.isEmpty()) {
                    StepErrorCard("Nessun esercizio trovato nel testo.", "Torna al testo e correggilo", onAction = actions.onBackToImport)
                }
                state.days.forEachIndexed { d, day ->
                    DayCard(d, day, actions, state.errors, onPick = { i -> picking = Target(d, i, day.items[i].rawName) }, onCreate = { i -> creating = Target(d, i, day.items[i].rawName) })
                }
                if (state.warnings.isNotEmpty()) {
                    Text(
                        "${state.warnings.size} avvisi: righe non capite o valori predefiniti applicati",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(Modifier.padding(horizontal = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = activate, onCheckedChange = { activate = it })
                Text("Attiva subito", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
            PlateauButton(
                "Importa scheda",
                onClick = { actions.onConfirm(activate) },
                enabled = state.canImport && !state.isSaving,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.lg)
            )
        }
    }
    picking?.let { target ->
        var query by remember(target) { mutableStateOf(target.rawName) }
        val results = remember(query, state.catalog) { filterCatalog(state.catalog, query) }
        ExercisePickerDialog(query, results, { query = it }, { ex -> actions.onResolve(target.day, target.item, ex.id); picking = null }, { picking = null })
    }
    creating?.let { target ->
        CreateExerciseDialog(target.rawName, onDismiss = { creating = null }) { draft ->
            actions.onCreateCustom(target.day, target.item, draft); creating = null
        }
    }
}

private fun filterCatalog(catalog: List<Exercise>, query: String): List<Exercise> {
    val q = ExerciseMatcher.normalize(query)
    if (q.isEmpty()) return catalog.take(50)
    val tokens = q.split(' ')
    return catalog.filter { ex ->
        val name = ExerciseMatcher.normalize(ex.name + " " + ex.aliases)
        tokens.any { it.length >= 3 && name.contains(it) } || name.contains(q)
    }.take(50)
}

@Composable
private fun DayCard(d: Int, day: ReviewDay, actions: ReviewActions, errors: List<ReviewError>, onPick: (Int) -> Unit, onCreate: (Int) -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(day.label, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            WeekdayPicker(day.weekday) { actions.onWeekday(d, it) }
            if (errors.any { it is ReviewError.DuplicateWeekday && it.dayIndex == d }) {
                Text("! " + reviewErrorMessage(ReviewError.DuplicateWeekday(d, 0)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            day.items.forEachIndexed { i, item ->
                if (!item.ignored) {
                    ItemRow(d, i, item, actions, onPick, onCreate)
                    if (errors.any { it is ReviewError.InvalidPrescription && it.dayIndex == d && it.itemIndex == i }) {
                        Text("! Serie, ripetizioni o carico non validi: correggi i valori", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemRow(d: Int, i: Int, item: ReviewItem, actions: ReviewActions, onPick: (Int) -> Unit, onCreate: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Column(Modifier.weight(1f)) {
                Text(item.exercise?.name ?: item.rawName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                val status = when {
                    item.exercise == null -> "Da scegliere"
                    item.match == MatchStatus.FUZZY -> "Simile a \"${item.rawName}\""
                    else -> "Esatto"
                }
                Text(status, style = MaterialTheme.typography.bodySmall, color = if (item.exercise == null) PlateauTheme.extras.accentText else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item.exercise?.let { ex -> MuscleChip(muscleName(ex.primaryMuscleId), emphasized = true) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            NumberBox("Serie", item.sets.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.let { actions.onEdit(d, i, it, item.repsMin, item.repsMax, item.restSec, item.weightKg) } }
            NumberBox("Rip. min", item.repsMin.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.let { actions.onEdit(d, i, item.sets, it, item.repsMax, item.restSec, item.weightKg) } }
            NumberBox("Rip. max", item.repsMax.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.let { actions.onEdit(d, i, item.sets, item.repsMin, it, item.restSec, item.weightKg) } }
            NumberBox("Rec. s", item.restSec.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.let { actions.onEdit(d, i, item.sets, item.repsMin, item.repsMax, it, item.weightKg) } }
            NumberBox("kg", item.weightKg?.let(::formatWeight) ?: "", Modifier.weight(1f), decimal = true) { v ->
                actions.onEdit(d, i, item.sets, item.repsMin, item.repsMax, item.restSec, if (v.isBlank()) null else parseDecimal(v) ?: return@NumberBox)
            }
        }
        item.notes?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (item.exercise == null || item.match == MatchStatus.FUZZY) {
            if (item.candidates.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    item.candidates.forEach { c -> AssistChip(onClick = { actions.onResolve(d, i, c.id) }, label = { Text(c.name) }) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                TextButton(onClick = { onPick(i) }) { Text("Scegli dal catalogo") }
                if (item.exercise == null) TextButton(onClick = { onCreate(i) }) { Text("Crea esercizio") }
                TextButton(onClick = { actions.onIgnore(d, i) }) { Text("Ignora") }
            }
        }
    }
}

@Composable
private fun NumberBox(label: String, value: String, modifier: Modifier, decimal: Boolean = false, onValue: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it; onValue(it) },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier
    )
}

private fun muscleName(id: String) = CatalogSeed.muscleGroups.firstOrNull { it.id == id }?.name ?: id

@Composable
private fun CreateExerciseDialog(rawName: String, onDismiss: () -> Unit, onCreate: (CustomExerciseDraft) -> Unit) {
    var name by remember { mutableStateOf(rawName) }
    var muscle by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Crea esercizio") },
        confirmButton = {
            TextButton(onClick = { muscle?.let { onCreate(CustomExerciseDraft(name, it)) } }, enabled = name.isNotBlank() && muscle != null) { Text("Crea") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nome") }, singleLine = true)
                Text("Gruppo muscolare", style = MaterialTheme.typography.labelMedium)
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    CatalogSeed.muscleGroups.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            row.forEach { g -> FilterChip(selected = muscle == g.id, onClick = { muscle = g.id }, label = { Text(g.name) }) }
                        }
                    }
                }
            }
        }
    )
}

private val PreviewState = ImportReviewUiState(
    isLoading = false,
    name = "Scheda autunno",
    days = listOf(
        ReviewDay(
            "Lunedì - Petto", 1,
            listOf(
                ReviewItem("Panca piana", CatalogSeed.exercises.first(), MatchStatus.EXACT, emptyList(), 4, 8, 10, 60.0, 90, null, false),
                ReviewItem("Esercizio X", null, MatchStatus.UNRESOLVED, CatalogSeed.exercises.take(2), 3, 8, 12, null, 90, null, true)
            )
        )
    ),
    canImport = true
)

@Preview(name = "Revisione scuro")
@Composable
private fun ReviewDark() = PlateauTheme(darkTheme = true) { ImportReviewContent(PreviewState, ReviewActions()) }

@Preview(name = "Revisione chiaro")
@Composable
private fun ReviewLight() = PlateauTheme(darkTheme = false) { ImportReviewContent(PreviewState, ReviewActions()) }
