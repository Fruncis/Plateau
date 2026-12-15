package com.plateau.app.ui.importreview

import com.plateau.app.domain.model.ImportWarning
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.seed.CatalogSeed
import com.plateau.app.domain.model.CustomExerciseDraft
import com.plateau.app.domain.model.MatchStatus
import com.plateau.app.domain.service.ExerciseMatcher
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.EmptyState
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.GlassTextField
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.GlowMood
import com.plateau.app.ui.components.MuscleChip
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.SkeletonList
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.plans.ExercisePickerSheet
import com.plateau.app.ui.plans.WeekdayPicker
import com.plateau.app.ui.session.formatWeight
import com.plateau.app.ui.session.parseDecimal
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

@Composable
fun ImportReviewRoute(
    viewModel: ImportReviewViewModel,
    importId: String,
    onCancel: () -> Unit,
    onImported: () -> Unit,
    onBackToImport: () -> Unit = onCancel,
) {
    LaunchedEffect(importId) { viewModel.load(importId) }
    val state by viewModel.uiState.collectAsState()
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
            onBackToImport = { viewModel.onCancel(); onBackToImport() },
        ),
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
    val onBackToImport: () -> Unit = {},
)

private data class Target(val day: Int, val item: Int, val rawName: String)

@Composable
internal fun ImportReviewContent(state: ImportReviewUiState, actions: ReviewActions) {
    var activate by rememberSaveable(state.activateByDefault) { mutableStateOf(state.activateByDefault) }
    var picking by remember { mutableStateOf<Target?>(null) }
    var creating by remember { mutableStateOf<Target?>(null) }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    GlowBackdrop(mood = GlowMood.Day) {
        Column(Modifier.fillMaxSize().padding(top = top + Spacing.sm, bottom = bottom + Spacing.sm)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(PlateauIcons.Back, contentDescription = "Annulla import", onClick = actions.onCancel)
            }
            val list = rememberLazyListState()
            val scope = rememberCoroutineScope()
            // Elementi della lista prima dei giorni: serve a "tocca l'avviso, vai all'esercizio"
            val globalErrors = state.errors.distinct().filter { it is ReviewError.UnknownImport || it is ReviewError.SaveFailed }
            val hasDays = !state.isLoading && state.days.isNotEmpty()
            val nothing = !state.isLoading && state.days.all { it.items.isEmpty() } && state.errors.isEmpty()
            val firstDayItem = 1 + (if (state.isLoading) 1 else 0) + globalErrors.size + (if (hasDays) 1 else 0) + (if (nothing) 2 else 0)
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                state = list,
                contentPadding = PaddingValues(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        ScreenHeader(eyebrow = "Importa", title = "Rivedi la", accent = "scheda")
                        if (!state.isLoading && state.days.isNotEmpty()) {
                            Text(
                                "${state.resolvedCount} esercizi riconosciuti, ${state.toReviewCount} da controllare",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (state.toReviewCount > 0) PlateauTheme.extras.accentText else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (state.isLoading) item { SkeletonList(rows = 4) }
                // Errori senza un giorno preciso: il testo non è più disponibile o il salvataggio è fallito
                globalErrors.forEach { error ->
                    item {
                        ErrorCard(reviewErrorMessage(error), if (error is ReviewError.UnknownImport) "Torna all'import" else "Riprova") {
                            if (error is ReviewError.UnknownImport) actions.onBackToImport() else actions.onConfirm(activate)
                        }
                    }
                }
                if (!state.isLoading && state.days.isNotEmpty()) {
                    item { GlassTextField(state.name, actions.onName, placeholder = "Nome della scheda", modifier = Modifier.fillMaxWidth()) }
                }
                if (!state.isLoading && state.days.all { it.items.isEmpty() } && state.errors.isEmpty()) {
                    item {
                        EmptyState("Niente da importare", "Non ho trovato esercizi nel testo. Prova con un esercizio per riga.", Modifier.padding(vertical = Spacing.lg))
                    }
                    item { TextButton(onClick = actions.onBackToImport, modifier = Modifier.heightIn(min = Size.minTouch)) { Text("Torna al testo e correggilo", color = PlateauTheme.extras.accentText) } }
                }
                itemsIndexed(state.days) { d, day ->
                    DayCard(d, day, actions, state.errors, onPick = { i -> picking = Target(d, i, day.items[i].rawName) }, onCreate = { i -> creating = Target(d, i, day.items[i].rawName) })
                }
                // Ogni avviso dice cosa è successo; quelli su un esercizio portano alla sua riga
                if (state.warnings.isNotEmpty()) item {
                    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        SectionLabel("Da controllare")
                        state.warnings.forEach { w ->
                            val text = importWarningText(w, state.days)
                            val day = (w as? ImportWarning.DefaultsApplied)
                                ?.let { d -> state.days.indexOfFirst { day -> day.items.any { it.rawName == d.rawName && it.usedDefaults } } }
                                ?.takeIf { it >= 0 }
                            if (day == null) {
                                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                TextButton(
                                    onClick = { scope.launch { list.animateScrollToItem(firstDayItem + day) } },
                                    modifier = Modifier.heightIn(min = Size.minTouch),
                                    contentPadding = PaddingValues(Size.none),
                                ) { Text(text, style = MaterialTheme.typography.bodySmall, color = PlateauTheme.extras.accentText) }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                Text("Attiva subito", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Switch(checked = activate, onCheckedChange = { activate = it })
            }
            PlateauButton(
                if (state.isSaving) "Importazione…" else "Importa scheda",
                onClick = { actions.onConfirm(activate) },
                enabled = state.canImport && !state.isSaving,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            )
        }
    }
    picking?.let { target ->
        val results = remember(target, state.catalog) { filterCatalog(state.catalog, target.rawName).ifEmpty { state.catalog } }
        ExercisePickerSheet(results, onDismiss = { picking = null }, onPick = { id -> actions.onResolve(target.day, target.item, id); picking = null })
    }
    creating?.let { target ->
        CreateExerciseSheet(target.rawName, onDismiss = { creating = null }) { draft ->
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
private fun ErrorCard(message: String, actionLabel: String, onAction: () -> Unit) {
    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = onAction, modifier = Modifier.heightIn(min = Size.minTouch)) { Text(actionLabel, color = PlateauTheme.extras.accentText) }
    }
}

@Composable
private fun DayCard(d: Int, day: ReviewDay, actions: ReviewActions, errors: List<ReviewError>, onPick: (Int) -> Unit, onCreate: (Int) -> Unit) {
    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Text(day.label, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        WeekdayPicker(day.weekday, { actions.onWeekday(d, it) })
        if (errors.any { it is ReviewError.DuplicateWeekday && it.dayIndex == d }) {
            Text(reviewErrorMessage(ReviewError.DuplicateWeekday(d, 0)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        day.items.forEachIndexed { i, item ->
            if (!item.ignored) {
                ItemRow(d, i, item, actions, onPick, onCreate)
                if (errors.any { it is ReviewError.InvalidPrescription && it.dayIndex == d && it.itemIndex == i }) {
                    Text("Serie, ripetizioni o carico non validi: correggi i valori", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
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
                    else -> "Riconosciuto"
                }
                Text(status, style = MaterialTheme.typography.bodySmall, color = if (item.exercise == null || item.match == MatchStatus.FUZZY) PlateauTheme.extras.accentText else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item.exercise?.let { ex -> MuscleChip(muscleName(ex.primaryMuscleId), emphasized = true) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            NumberBox("Serie", item.sets.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.let { actions.onEdit(d, i, it, item.repsMin, item.repsMax, item.restSec, item.weightKg) } }
            NumberBox("Min", item.repsMin.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.let { actions.onEdit(d, i, item.sets, it, item.repsMax, item.restSec, item.weightKg) } }
            NumberBox("Max", item.repsMax.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.let { actions.onEdit(d, i, item.sets, item.repsMin, it, item.restSec, item.weightKg) } }
            NumberBox("Rec. s", item.restSec.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.let { actions.onEdit(d, i, item.sets, item.repsMin, item.repsMax, it, item.weightKg) } }
            NumberBox("kg", item.weightKg?.let(::formatWeight) ?: "", Modifier.weight(1f), decimal = true) { v ->
                actions.onEdit(d, i, item.sets, item.repsMin, item.repsMax, item.restSec, if (v.isBlank()) null else parseDecimal(v) ?: return@NumberBox)
            }
        }
        item.notes?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (item.exercise == null || item.match == MatchStatus.FUZZY) {
            if (item.candidates.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    item.candidates.forEach { c -> MuscleChip(c.name, onClick = { actions.onResolve(d, i, c.id) }) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                ReviewTextAction("Scegli dal catalogo") { onPick(i) }
                if (item.exercise == null) ReviewTextAction("Crea esercizio") { onCreate(i) }
                ReviewTextAction("Ignora", accent = false) { actions.onIgnore(d, i) }
            }
        }
    }
}

@Composable
private fun ReviewTextAction(label: String, accent: Boolean = true, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = Size.minTouch)) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = if (accent) PlateauTheme.extras.accentText else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Campo numerico piccolo: etichetta sopra, valore nel vetro. */
@Composable
private fun NumberBox(label: String, value: String, modifier: Modifier, decimal: Boolean = false, onValue: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        GlassTextField(
            value = text,
            onValueChange = { text = it; onValue(it) },
            placeholder = "–",
            keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        )
    }
}

private fun muscleName(id: String) = CatalogSeed.muscleGroups.firstOrNull { it.id == id }?.name ?: id

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateExerciseSheet(rawName: String, onDismiss: () -> Unit, onCreate: (CustomExerciseDraft) -> Unit) {
    var name by remember { mutableStateOf(rawName) }
    var muscle by remember { mutableStateOf<String?>(null) }
    FilterSheet(title = "Crea esercizio", onDismiss = onDismiss) {
        GlassTextField(name, { name = it }, placeholder = "Nome", modifier = Modifier.fillMaxWidth())
        SectionLabel("Gruppo muscolare")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            CatalogSeed.muscleGroups.forEach { g -> MuscleChip(g.name, emphasized = muscle == g.id, onClick = { muscle = g.id }) }
        }
        PlateauButton(
            "Crea",
            onClick = { muscle?.let { onCreate(CustomExerciseDraft(name, it)) } },
            enabled = name.isNotBlank() && muscle != null,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private val PreviewState = ImportReviewUiState(
    isLoading = false,
    name = "Scheda autunno",
    days = listOf(
        ReviewDay(
            "Lunedì - Petto", 1,
            listOf(
                ReviewItem("Panca piana", CatalogSeed.exercises.first(), MatchStatus.EXACT, emptyList(), 4, 8, 10, 60.0, 90, null, false),
                ReviewItem("Esercizio X", null, MatchStatus.UNRESOLVED, CatalogSeed.exercises.take(2), 3, 8, 12, null, 90, null, true),
            ),
        ),
    ),
    warnings = listOf(ImportWarning.UnparsedLine(4, "riscaldamento 10 min"), ImportWarning.DefaultsApplied("Esercizio X")),
    canImport = true,
)

@Preview(name = "Importa · scuro", widthDp = 380, heightDp = 900)
@Composable
private fun ReviewDark() = PlateauTheme(darkTheme = true) { ImportReviewContent(PreviewState, ReviewActions()) }

@Preview(name = "Importa · chiaro", widthDp = 380, heightDp = 900)
@Composable
private fun ReviewLight() = PlateauTheme(darkTheme = false) { ImportReviewContent(PreviewState, ReviewActions()) }

/** "Riga 4: «xyz» non riconosciuta" o "Panca: usati valori predefiniti 3 × 8–12". */
internal fun importWarningText(w: ImportWarning, days: List<ReviewDay>): String = when (w) {
    is ImportWarning.UnparsedLine -> "Riga ${w.number}: «${w.text}» non riconosciuta"
    is ImportWarning.DefaultsApplied -> {
        val item = days.flatMap { it.items }.firstOrNull { it.rawName == w.rawName && it.usedDefaults }
        if (item == null) "${w.rawName}: usati valori predefiniti"
        else "${w.rawName}: usati valori predefiniti ${item.sets} × ${item.repsMin}–${item.repsMax}"
    }
}
