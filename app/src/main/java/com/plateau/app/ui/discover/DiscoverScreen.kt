package com.plateau.app.ui.discover

import com.plateau.app.ui.components.GlowBackdrop
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.entity.MuscleGroup
import com.plateau.app.domain.service.RecommendationReason
import com.plateau.app.ui.components.MuscleChip
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Spacing

@Composable
fun DiscoverScreen(viewModel: DiscoverViewModel, onCreatePlan: () -> Unit = {}) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf<Exercise?>(null) }
    DiscoverContent(
        state = state,
        equipmentOptions = viewModel.equipmentOptions,
        actions = DiscoverActions(
            onSearch = viewModel::onSearchChanged,
            onMuscle = viewModel::onMuscleSelected,
            onEquipment = viewModel::onEquipmentSelected,
            onDifficulty = viewModel::onDifficultySelected,
            onMovement = viewModel::onMovementPatternSelected,
            onClear = viewModel::clearFilters,
            onAdd = { ex -> if (viewModel.onAddRequested()) adding = ex }
        )
    )
    adding?.let { ex ->
        AddToPlanSheet(
            exercise = ex,
            days = state.planDays,
            defaults = DiscoverViewModel.addToPlanDefaults(ex),
            onDismiss = { adding = null },
            onConfirm = { dayId, sets, min, max, rest ->
                viewModel.onAddToPlan(ex.id, dayId, sets, min, max, rest); adding = null
            }
        )
    }
    if (state.showCreatePlanPrompt) {
        AlertDialog(
            onDismissRequest = viewModel::dismissPrompt,
            title = { Text("Nessuna scheda attiva") },
            text = { Text("Crea o importa una scheda per aggiungere esercizi.") },
            confirmButton = { TextButton(onClick = { viewModel.dismissPrompt(); onCreatePlan() }) { Text("Vai alle schede") } },
            dismissButton = { TextButton(onClick = viewModel::dismissPrompt) { Text("Chiudi") } }
        )
    }
}

internal data class DiscoverActions(
    val onSearch: (String) -> Unit = {},
    val onMuscle: (String?) -> Unit = {},
    val onEquipment: (String?) -> Unit = {},
    val onDifficulty: (Int?) -> Unit = {},
    val onMovement: (String?) -> Unit = {},
    val onClear: () -> Unit = {},
    val onAdd: (Exercise) -> Unit = {}
)

@Composable
internal fun DiscoverContent(state: DiscoverUiState, equipmentOptions: List<String>, actions: DiscoverActions) {
    GlowBackdrop {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.xl),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = Spacing.xl + com.plateau.app.ui.theme.Size.tabBarHeight),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text("Scopri", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(top = Spacing.lg))
                    OutlinedTextField(
                        value = state.activeFilters.searchQuery,
                        onValueChange = actions.onSearch,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Cerca esercizio") },
                        singleLine = true
                    )
                }
            }
            item { FilterRow("Gruppo muscolare", state.muscles.map { it.name to it.id }, state.activeFilters.muscleId, actions.onMuscle) }
            item {
                FilterRow(
                    "Difficoltà",
                    listOf("Beginner" to "1", "Fino a Intermedio" to "2", "Fino a Esperto" to "3"),
                    state.activeFilters.maxDifficulty?.toString()
                ) { actions.onDifficulty(it?.toIntOrNull()) }
            }
            item { FilterRow("Attrezzatura", equipmentOptions.map { equipmentLabel(it) to it }, state.activeFilters.equipment, actions.onEquipment) }
            item { FilterRow("Schema motorio", MOVEMENT_PATTERNS.map { patternLabel(it) to it }, state.activeFilters.movementPattern, actions.onMovement) }
            if (state.activeFilters.hasActiveFilters) {
                item { TextButton(onClick = actions.onClear) { Text("Rimuovi filtri") } }
            }
            if (!state.activeFilters.hasActiveFilters) {
                item {
                    Text("Consigliati per te", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                    if (!state.hasActivePlan && !state.isLoading) {
                        Text(
                            "Senza una scheda attiva ti proponiamo i fondamentali adatti al tuo livello. Crea una scheda per consigli mirati.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(state.recommendations.take(5), key = { "rec-${it.card.exercise.id}" }) { rec ->
                    ExerciseCard(rec.card, reasonText(rec.reasons), actions.onAdd)
                }
            }
            item { Text("Catalogo", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground) }
            if (state.isEmptyForFilters) {
                item {
                    Column {
                        Text("Nessun esercizio con questi filtri", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = actions.onClear) { Text("Rimuovi filtri") }
                    }
                }
            }
            items(state.filteredExercises, key = { it.exercise.id }) { card -> ExerciseCard(card, null, actions.onAdd) }
        }
    }
}

@Composable
private fun FilterRow(title: String, options: List<Pair<String, String>>, selected: String?, onSelect: (String?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            options.forEach { (label, value) ->
                val isSelected = selected == value
                FilterChip(selected = isSelected, onClick = { onSelect(if (isSelected) null else value) }, label = { Text(label) })
            }
        }
    }
}

@Composable
private fun ExerciseCard(card: ExerciseCardModel, note: String?, onAdd: (Exercise) -> Unit) {
    val ex = card.exercise
    Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(ex.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                MuscleChip(card.muscleName, emphasized = true)
            }
            Text(
                listOfNotNull(card.secondaryMuscleName?.let { "anche $it" }, equipmentLabel(ex.equipment), difficultyLabel(ex.difficulty)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = PlateauTheme.extras.accentText) }
            if (card.inPlan) {
                Text("Già in scheda", style = MaterialTheme.typography.labelMedium, color = PlateauTheme.extras.progressText)
            } else {
                TextButton(onClick = { onAdd(ex) }) { Text("Aggiungi alla scheda") }
            }
        }
    }
}

private fun reasonText(reasons: List<RecommendationReason>) = reasons.joinToString(" · ") {
    when (it) {
        RecommendationReason.MUSCLE_BELOW_TARGET -> "gruppo sotto il volume consigliato"
        RecommendationReason.MISSING_MOVEMENT_PATTERN -> "schema motorio assente dalla scheda"
        RecommendationReason.COMPOUND -> "multiarticolare"
    }
}.replaceFirstChar { it.uppercase() }

private val MOVEMENT_PATTERNS = listOf("push", "pull", "hinge", "squat", "lunge", "carry", "rotation", "core")

internal fun equipmentLabel(id: String) = when (id) {
    "barbell" -> "Bilanciere"; "dumbbell" -> "Manubri"; "machine" -> "Macchina"; "cable" -> "Cavi"
    "bodyweight" -> "Corpo libero"; "band" -> "Elastico"; else -> id
}

private fun patternLabel(id: String) = when (id) {
    "push" -> "Spinta"; "pull" -> "Tirata"; "hinge" -> "Hinge"; "squat" -> "Squat"; "lunge" -> "Affondo"
    "carry" -> "Trasporto"; "rotation" -> "Rotazione"; "core" -> "Core"; else -> id
}

private fun difficultyLabel(d: Int) = when (d) { 1 -> "Beginner"; 2 -> "Intermedio"; else -> "Esperto" }

private val PreviewBench = Exercise("bench", "Panca piana", "[]", "chest", "triceps", "push", "barbell", 2, true, "", "catalog")
private val PreviewState = DiscoverUiState(
    filteredExercises = listOf(ExerciseCardModel(PreviewBench, "Petto", "Tricipiti", true)),
    recommendations = listOf(RecommendationCard(ExerciseCardModel(PreviewBench.copy(id = "sq", name = "Squat"), "Quadricipiti", null, false), listOf(RecommendationReason.COMPOUND), 0.4)),
    muscles = listOf(MuscleGroup("chest", "Petto", "Chest", 1)),
    hasActivePlan = true,
    isLoading = false
)

@Preview(name = "Scopri scuro")
@Composable
private fun DiscoverDark() = PlateauTheme(darkTheme = true) { DiscoverContent(PreviewState, listOf("barbell"), DiscoverActions()) }

@Preview(name = "Scopri chiaro")
@Composable
private fun DiscoverLight() = PlateauTheme(darkTheme = false) { DiscoverContent(PreviewState, listOf("barbell"), DiscoverActions()) }
