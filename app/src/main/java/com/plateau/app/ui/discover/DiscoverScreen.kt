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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.animateContentSize
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.staggerIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.OrbIcon
import com.plateau.app.ui.theme.NumberLarge
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.entity.MuscleGroup
import com.plateau.app.ui.components.Chevron
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.EmptyState
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.GlowMood
import com.plateau.app.ui.components.MetricCard
import com.plateau.app.ui.components.MuscleChip
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.SearchPill
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.SkeletonList
import com.plateau.app.ui.components.muscleIcon
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.NumberMedium
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import com.plateau.app.domain.service.RecommendationReason

@Composable
fun DiscoverScreen(viewModel: DiscoverViewModel, onOpenExercise: (String) -> Unit, onBack: (() -> Unit)? = null) {
    val state by viewModel.uiState.collectAsState()
    DiscoverContent(
        onBack = onBack,
        state = state,
        muscles = state.muscles,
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
    onBack: (() -> Unit)? = null,
) {
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val f = state.activeFilters
    val sheetFilters = listOf(f.equipment, f.maxDifficulty, f.movementPattern).count { it != null }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val accent = PlateauTheme.extras.accentText
    GlowBackdrop(mood = GlowMood.Dusk) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.lg, top = top + Spacing.sm, bottom = Spacing.xxxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            // Scopri si apre da Schede (o da Foto): tasto indietro in alto
            if (onBack != null) item { CircleIconButton(PlateauIcons.Back, contentDescription = "Indietro", onClick = onBack) }
            item { ScreenHeader(title = "Cosa ti", accent = "manca") }
            item {
                SearchPill(value = f.searchQuery, onValueChange = onSearch, placeholder = "Cerca esercizio") {
                    CircleIconButton(PlateauIcons.Filter, contentDescription = "Filtri", onClick = { showFilters = true }, badge = sheetFilters)
                }
            }
            item {
                // Le righe orizzontali escono dal margine e scorrono fino al bordo dello schermo
                LazyRow(
                    Modifier.bleed(Spacing.lg),
                    contentPadding = PaddingValues(horizontal = Spacing.lg),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    item { MuscleChip("Tutti", emphasized = f.muscleId == null, onClick = { onMuscle(null) }) }
                    items(muscles, key = { it.id }) { m ->
                        MuscleChip(m.name, emphasized = f.muscleId == m.id, onClick = { onMuscle(if (f.muscleId == m.id) null else m.id) })
                    }
                }
            }
            if (state.recommendations.isNotEmpty() && !f.hasActiveFilters) {
                item { SectionLabel("Consigliati per te", Modifier.padding(top = Spacing.xs)) }
                item {
                    // Protagonista di Scopri: un carosello di muscoli che restano indietro, il deficit in grande
                    LazyRow(
                        Modifier.bleed(Spacing.lg),
                        contentPadding = PaddingValues(horizontal = Spacing.lg),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        itemsIndexed(state.recommendations.topByMuscle(), key = { _, r -> "recommend-${r.card.exercise.id}" }) { i, r ->
                            RecommendationTile(r, onClick = { onOpenExercise(r.card.exercise.id) }, modifier = Modifier.staggerIn(i))
                        }
                    }
                }
            }
            item { SectionLabel("Catalogo · ${state.filteredExercises.size} esercizi", Modifier.padding(top = Spacing.xs)) }
            if (state.filteredExercises.isEmpty() && !state.isLoading) {
                item { EmptyState("Nessun esercizio", "Prova un'altra parola o togli qualche filtro.", Modifier.padding(vertical = Spacing.lg)) }
            } else if (state.isLoading) {
                item { SkeletonList(rows = 5) }
            } else {
                // Il catalogo è un elenco da scorrere, non una pila di card: righe dentro un solo vetro
                item {
                    // Con i filtri la card si accorcia o si allunga con un assestamento, senza salti
                    GlassCard(
                        modifier = Modifier.animateContentSize(Motion.settle()),
                        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.xs),
                        verticalArrangement = Arrangement.Top,
                    ) {
                        state.filteredExercises.forEachIndexed { i, card ->
                            if (i > 0) HorizontalDivider(thickness = Size.hairline, color = PlateauTheme.extras.glassChip)
                            CatalogRow(card, onClick = { onOpenExercise(card.exercise.id) }, modifier = Modifier.staggerIn(i))
                        }
                    }
                }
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

/**
 * Un consiglio per muscolo (il migliore per punteggio), dal più urgente al meno:
 * cinque esercizi dello stesso muscolo non dicono niente, cinque muscoli diversi sì.
 */
private fun List<RecommendationCard>.topByMuscle(limit: Int = 5) =
    sortedByDescending { it.score }
        .distinctBy { it.card.exercise.primaryMuscleId }
        .take(limit)

/** Perché è consigliato, in una riga. */
private fun RecommendationReason.label() = when (this) {
    RecommendationReason.MUSCLE_BELOW_TARGET -> "Muscolo sotto obiettivo"
    RecommendationReason.MISSING_MOVEMENT_PATTERN -> "Schema che manca"
    RecommendationReason.COMPOUND -> "Multiarticolare"
}

/** Allarga il contenuto di [amount] a destra e a sinistra, oltre il margine della lista (per i caroselli). */
private fun Modifier.bleed(amount: Dp) = layout { measurable, constraints ->
    val extra = amount.roundToPx() * 2
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(placeable.width - extra, placeable.height) { placeable.place(-extra / 2, 0) }
}

/** Card del carosello consigliati: orb del muscolo, muscolo, esercizio e le serie che mancano in grande. */
@Composable
private fun RecommendationTile(r: RecommendationCard, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val exercise = r.card.exercise
    val (icon, tone) = muscleIcon(exercise.primaryMuscleId)
    GlassCard(
        modifier = modifier.width(Size.recommendTile),
        onClick = onClick,
        onClickLabel = "Apri ${exercise.name}",
        contentPadding = PaddingValues(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            OrbIcon(icon, tone = tone)
            if (r.card.inPlan) MuscleChip("In scheda", emphasized = true)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(r.card.muscleName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                exercise.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            r.reasons.firstOrNull()?.let { Text(it.label(), style = MaterialTheme.typography.labelMedium, color = PlateauTheme.extras.accentText) }
        }
    }
}

/** Riga del catalogo: orb piccola, nome, schema · difficoltà · attrezzo, freccia. */
@Composable
private fun CatalogRow(card: ExerciseCardModel, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val exercise = card.exercise
    val (icon, tone) = muscleIcon(exercise.primaryMuscleId)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = Size.setRowMin)
            .clickable(role = Role.Button, onClickLabel = "Apri ${exercise.name}", onClick = onClick)
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        OrbIcon(icon, tone = tone, size = Size.orbSmall)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(exercise.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "${exercise.movementPattern.toMovementLabel()} · ${exercise.difficulty.toDifficultyLabel()} · ${exercise.equipment.toEquipmentLabel()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (card.inPlan) MuscleChip("In scheda", emphasized = true)
        Chevron()
    }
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
private val PreviewCards = PreviewExercises.mapIndexed { i, e -> ExerciseCardModel(e, PreviewMuscles.firstOrNull { it.id == e.primaryMuscleId }?.name ?: e.primaryMuscleId, null, inPlan = i == 0) }

@Preview(name = "Scopri · scuro", widthDp = 380, heightDp = 820)
@Composable
private fun DiscoverDarkPreview() = PlateauTheme(darkTheme = true) {
    DiscoverContent(DiscoverUiState(filteredExercises = PreviewCards, isLoading = false), PreviewMuscles, emptyList(), {}, {}, {}, {}, {}, {})
}

@Preview(name = "Scopri · chiaro", widthDp = 380, heightDp = 820)
@Composable
private fun DiscoverLightPreview() = PlateauTheme(darkTheme = false) {
    DiscoverContent(DiscoverUiState(filteredExercises = PreviewCards, isLoading = false), PreviewMuscles, emptyList(), {}, {}, {}, {}, {}, {})
}
