package com.plateau.app.ui.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.entity.MuscleGroup
import com.plateau.app.ui.components.Chevron
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.EmptyState
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.MetricCard
import com.plateau.app.ui.components.MuscleChip
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.SearchPill
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.muscleIcon
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.NumberMedium
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

@Composable
fun DiscoverScreen(viewModel: DiscoverViewModel, onOpenExercise: (String) -> Unit) {
    val state by viewModel.uiState.collectAsState()
    val muscles by viewModel.muscleGroups.collectAsState(initial = emptyList())
    DiscoverContent(
        state = state,
        muscles = muscles,
        equipmentOptions = viewModel.equipmentOptions,
        onSearch = viewModel::onSearchChanged,
        onMuscle = viewModel::onMuscleSelected,
        onEquipment = viewModel::onEquipmentSelected,
        onDifficulty = viewModel::onDifficultySelected,
        onMovement = viewModel::onMovementPatternSelected,
        onClear = viewModel::clearFilters,
        onOpenExercise = onOpenExercise,
    )
}

@Composable
private fun DiscoverContent(
    state: DiscoverUiState,
    muscles: List<MuscleGroup>,
    equipmentOptions: List<String>,
    onSearch: (String) -> Unit,
    onMuscle: (String?) -> Unit,
    onEquipment: (String?) -> Unit,
    onDifficulty: (Int?) -> Unit,
    onMovement: (String?) -> Unit,
    onClear: () -> Unit,
    onOpenExercise: (String) -> Unit = {},
) {
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val f = state.activeFilters
    val sheetFilters = listOf(f.equipment, f.maxDifficulty, f.movementPattern).count { it != null }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val accent = PlateauTheme.extras.accentText
    GlowBackdrop {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.lg, top = top + Spacing.sm, bottom = Size.tabBarHeight + Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item { ScreenHeader(eyebrow = "Scopri", title = "Cosa ti", accent = "manca") }
            item {
                SearchPill(value = f.searchQuery, onValueChange = onSearch, placeholder = "Cerca esercizio") {
                    CircleIconButton(PlateauIcons.Filter, contentDescription = "Filtri", onClick = { showFilters = true }, badge = sheetFilters)
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    item { MuscleChip("Tutti", emphasized = f.muscleId == null, onClick = { onMuscle(null) }) }
                    items(muscles, key = { it.id }) { m ->
                        MuscleChip(m.name, emphasized = f.muscleId == m.id, onClick = { onMuscle(if (f.muscleId == m.id) null else m.id) })
                    }
                }
            }
            if (state.recommendations.isNotEmpty() && !f.hasActiveFilters) {
                item { SectionLabel("Consigliati per te", Modifier.padding(top = Spacing.xs)) }
                items(state.recommendations.topByMuscle(), key = { "recommend-${it.exercise.id}" }) { r ->
                    ExerciseCard(
                        r.exercise,
                        note = r.volumeGap.muscleGroup.name,
                        onClick = { onOpenExercise(r.exercise.id) },
                        trailing = { MissingSets(r.missingSets) },
                    )
                }
            }
            item { SectionLabel("Catalogo · ${state.filteredExercises.size} esercizi", Modifier.padding(top = Spacing.xs)) }
            if (state.filteredExercises.isEmpty() && !state.isLoading) {
                item { EmptyState("Nessun esercizio", "Prova un'altra parola o togli qualche filtro.", Modifier.padding(vertical = Spacing.lg)) }
            } else {
                items(state.filteredExercises, key = { it.id }) { exercise -> ExerciseCard(exercise, onClick = { onOpenExercise(exercise.id) }) }
            }
        }
    }
    if (showFilters) {
        FilterSheet(title = "Filtri", onDismiss = { showFilters = false }) {
            FilterGroup("Attrezzi", equipmentOptions.map { it.toEquipmentLabel() to it }, f.equipment, onEquipment)
            FilterGroup("Difficoltà massima", listOf("Principiante" to "1", "Intermedio" to "2", "Avanzato" to "3"), f.maxDifficulty?.toString()) { onDifficulty(it?.toIntOrNull()) }
            FilterGroup("Schema motorio", MOVEMENT_PATTERNS.map { it.toMovementLabel() to it }, f.movementPattern, onMovement)
            if (f.hasActiveFilters) {
                TextButton(onClick = onClear, modifier = Modifier.heightIn(min = Size.minTouch)) {
                    Text("Azzera filtri", style = MaterialTheme.typography.titleSmall, color = accent)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterGroup(title: String, options: List<Pair<String, String>>, selected: String?, onSelect: (String?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SectionLabel(title)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            options.forEach { (label, value) ->
                MuscleChip(label, emphasized = selected == value, onClick = { onSelect(if (selected == value) null else value) })
            }
        }
    }
}

private val ExerciseRecommendation.missingSets: Int
    get() = (volumeGap.targetVolume - volumeGap.currentVolume).coerceAtLeast(0)

/**
 * Un consiglio per muscolo (il primo esercizio del catalogo per quel muscolo), dal deficit più grande al più piccolo:
 * cinque esercizi dello stesso deficit non dicono niente, cinque muscoli diversi sì.
 */
private fun List<ExerciseRecommendation>.topByMuscle(limit: Int = 5) =
    distinctBy { it.volumeGap.muscleGroup.id }
        .sortedWith(compareByDescending<ExerciseRecommendation> { it.missingSets }.thenByDescending { it.score })
        .take(limit)

/** Serie che mancano al muscolo questa settimana: il numero è il dato, l'accento lo fa leggere per primo. */
@Composable
private fun MissingSets(sets: Int) {
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Text("−$sets", style = NumberMedium, color = PlateauTheme.extras.accentText)
        Text("serie", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ExerciseCard(
    exercise: Exercise,
    note: String? = null,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = { Chevron() },
) {
    val (icon, tone) = muscleIcon(exercise.primaryMuscleId)
    MetricCard(
        icon = icon,
        tone = tone,
        value = exercise.name,
        valueStyle = MaterialTheme.typography.titleMedium,
        caption = note ?: "${exercise.movementPattern.toMovementLabel()} · ${exercise.difficulty.toDifficultyLabel()} · ${exercise.equipment.toEquipmentLabel()}",
        onClick = onClick,
        trailing = trailing,
    )
}

private val MOVEMENT_PATTERNS = listOf("push", "pull", "hinge", "squat", "lunge", "carry", "rotation", "core")
private fun String.toEquipmentLabel() = when (this) {
    "barbell" -> "Bilanciere"; "dumbbell" -> "Manubri"; "machine" -> "Macchina"; "cable" -> "Cavi"
    "bodyweight" -> "Corpo libero"; "band" -> "Elastico"; else -> replaceFirstChar { it.uppercase() }
}
private fun String.toMovementLabel() = when (this) {
    "push" -> "Spinta"; "pull" -> "Tirata"; "hinge" -> "Hinge"; "squat" -> "Squat"; "lunge" -> "Affondo"
    "carry" -> "Trasporto"; "rotation" -> "Rotazione"; "core" -> "Core"; else -> replaceFirstChar { it.uppercase() }
}
private fun Int.toDifficultyLabel() = when (this) { 1 -> "Principiante"; 2 -> "Intermedio"; else -> "Avanzato" }

private val PreviewMuscles = listOf(
    MuscleGroup("chest", "Petto", "Chest"), MuscleGroup("back", "Dorso", "Back"),
    MuscleGroup("shoulders", "Spalle", "Shoulders"), MuscleGroup("biceps", "Bicipiti", "Biceps"),
)
private val PreviewExercises = listOf(
    Exercise("1", "Panca piana", "[]", "chest", "triceps", "push", "barbell", 2, true, "", "catalog"),
    Exercise("2", "Curl con manubri", "[]", "biceps", null, "pull", "dumbbell", 1, false, "", "catalog"),
    Exercise("3", "Calf raise", "[]", "calves", null, "squat", "machine", 1, false, "", "catalog"),
)

@Preview(name = "Scopri · scuro", widthDp = 380, heightDp = 820)
@Composable
private fun DiscoverDarkPreview() = PlateauTheme(darkTheme = true) {
    DiscoverContent(DiscoverUiState(filteredExercises = PreviewExercises, isLoading = false), PreviewMuscles, emptyList(), {}, {}, {}, {}, {}, {})
}

@Preview(name = "Scopri · chiaro", widthDp = 380, heightDp = 820)
@Composable
private fun DiscoverLightPreview() = PlateauTheme(darkTheme = false) {
    DiscoverContent(DiscoverUiState(filteredExercises = PreviewExercises, isLoading = false), PreviewMuscles, emptyList(), {}, {}, {}, {}, {}, {})
}
