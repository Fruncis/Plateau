package com.plateau.app.ui.plans

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.domain.model.GeneratedDay
import com.plateau.app.domain.model.GeneratedItem
import com.plateau.app.domain.model.GeneratedPlan
import com.plateau.app.domain.model.GeneratorWarning
import com.plateau.app.domain.model.GoalType
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.GlowMood
import com.plateau.app.ui.components.GoalToggle
import com.plateau.app.ui.components.LevelTiles
import com.plateau.app.ui.components.MultiChoiceChips
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.PlateauProgressBar
import com.plateau.app.ui.components.PlateauSecondaryButton
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.SkeletonList
import com.plateau.app.ui.components.muscleIcon
import com.plateau.app.ui.components.orb
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.profile.EQUIPMENT_OPTIONS
import com.plateau.app.ui.theme.NumberDisplay
import com.plateau.app.ui.theme.NumberMedium
import com.plateau.app.ui.theme.NumberSmall
import com.plateau.app.ui.theme.PillShape
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

private val WIZARD_MUSCLES = listOf(
    "chest", "back", "shoulders", "biceps", "triceps", "quads", "hamstrings", "glutes", "calves", "abs",
    "rear_delts", "traps", "forearms", "lower_back"
)

private fun stepLabel(step: WizardStep) = when (step) {
    WizardStep.DAYS -> "Giorni"
    WizardStep.MINUTES -> "Minuti"
    WizardStep.MUSCLES -> "Gruppi"
    WizardStep.LEVEL -> "Livello"
    WizardStep.EQUIPMENT -> "Attrezzi"
    WizardStep.PREVIEW -> "Anteprima"
}

@Composable
fun GeneratorWizard(viewModel: GeneratorViewModel, onDone: () -> Unit) {
    val s by viewModel.uiState.collectAsState()
    LaunchedEffect(s.savedPlanId) { if (s.savedPlanId != null) onDone() }
    GeneratorContent(
        s,
        GeneratorActions(
            onBack = { if (s.step == WizardStep.DAYS) onDone() else viewModel.back() },
            onGoTo = viewModel::goTo,
            onNext = viewModel::next,
            onDays = viewModel::setDays,
            onMinutes = viewModel::setMinutes,
            onToggleMuscle = viewModel::toggleMuscle,
            onLevel = viewModel::setLevel,
            onToggleEquipment = viewModel::toggleEquipment,
            onGoal = viewModel::setGoal,
            onSave = viewModel::save,
            onAddEquipment = viewModel::addEquipmentAndRegenerate,
            onRemoveMuscle = viewModel::removeMuscleAndRegenerate,
        ),
    )
}

internal data class GeneratorActions(
    val onBack: () -> Unit = {},
    val onGoTo: (WizardStep) -> Unit = {},
    val onNext: () -> Unit = {},
    val onDays: (Int) -> Unit = {},
    val onMinutes: (Int) -> Unit = {},
    val onToggleMuscle: (String) -> Unit = {},
    val onLevel: (Int) -> Unit = {},
    val onToggleEquipment: (String) -> Unit = {},
    val onGoal: (GoalType) -> Unit = {},
    val onSave: (Boolean) -> Unit = {},
    val onAddEquipment: (String) -> Unit = {},
    val onRemoveMuscle: (String) -> Unit = {},
)

@Composable
internal fun GeneratorContent(s: GeneratorUiState, a: GeneratorActions) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val steps = WizardStep.entries
    GlowBackdrop(mood = GlowMood.Day) {
        Column(Modifier.fillMaxSize().padding(top = top + Spacing.sm, bottom = bottom + Spacing.lg)) {
            Column(Modifier.padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircleIconButton(PlateauIcons.Back, contentDescription = "Indietro", onClick = a.onBack)
                    Spacer(Modifier.weight(1f))
                    SectionLabel("Passo ${s.step.ordinal + 1} di ${steps.size} · ${stepLabel(s.step)}")
                    Spacer(Modifier.weight(1f))
                    Spacer(Modifier.size(Size.iconButton))
                }
                PlateauProgressBar(progress = (s.step.ordinal + 1) / steps.size.toFloat())
                // I passi già raggiunti si riaprono toccandoli; quelli da correggere hanno "!"
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    steps.forEach { step ->
                        val reachable = step.ordinal <= s.furthestStep.ordinal
                        val current = step == s.step
                        val error = step in s.errorSteps
                        Text(
                            (if (error) "! " else "") + stepLabel(step),
                            style = MaterialTheme.typography.labelLarge,
                            color = when {
                                error -> MaterialTheme.colorScheme.error
                                current -> PlateauTheme.extras.accentText
                                reachable -> MaterialTheme.colorScheme.onSurface
                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            },
                            modifier = Modifier
                                .heightIn(min = Size.minTouch)
                                .clip(PillShape)
                                .then(if (reachable && !current) Modifier.clickable(role = Role.Tab, onClickLabel = "Torna a ${stepLabel(step)}") { a.onGoTo(step) } else Modifier)
                                .padding(horizontal = Spacing.sm, vertical = Spacing.md),
                        )
                    }
                }
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                when (s.step) {
                    WizardStep.DAYS -> {
                        item { ScreenHeader(title = "Quanti giorni a", accent = "settimana?") }
                        item { DayOrbs(s.daysPerWeek, a.onDays) }
                        item {
                            GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                SectionLabel("Ti propongo")
                                WeekPreview(defaultWeekdays(s.daysPerWeek))
                                Text(
                                    defaultWeekdays(s.daysPerWeek).joinToString(", ") { WeekdayNames[it - 1].lowercase() }.replaceFirstChar { it.uppercase() } +
                                        if (s.daysPerWeek <= 3) ": un giorno di recupero tra le sedute." else ".",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                SectionLabel("Obiettivo")
                                GoalToggle(s.goal, a.onGoal)
                            }
                        }
                    }
                    WizardStep.MINUTES -> {
                        item { ScreenHeader(title = "Quanto dura una", accent = "seduta?") }
                        item {
                            GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                Text("${s.minutesPerSession} min", style = NumberDisplay, color = MaterialTheme.colorScheme.onSurface)
                                Slider(
                                    value = s.minutesPerSession.toFloat(),
                                    onValueChange = { a.onMinutes((it / 5).toInt() * 5) },
                                    valueRange = 20f..120f,
                                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.semantics { contentDescription = "Minuti per seduta" },
                                )
                                Row { Text("20", style = NumberSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(Modifier.weight(1f)); Text("120", style = NumberSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    }
                    WizardStep.MUSCLES -> {
                        item { ScreenHeader(title = "Cosa vuoi", accent = "allenare?") }
                        item { MultiChoiceChips(WIZARD_MUSCLES.map { it to (s.muscleNames[it] ?: it) }, s.muscleIds, a.onToggleMuscle) }
                    }
                    WizardStep.LEVEL -> {
                        item { ScreenHeader(title = "Da quanto ti", accent = "alleni?") }
                        item { LevelTiles(s.level, a.onLevel) }
                    }
                    WizardStep.EQUIPMENT -> {
                        item { ScreenHeader(title = "Che attrezzi", accent = "hai?") }
                        item { MultiChoiceChips(EQUIPMENT_OPTIONS.map { it.key to it.value }, s.equipment, a.onToggleEquipment) }
                    }
                    WizardStep.PREVIEW -> previewItems(s, a)
                }
                s.error?.let { e -> item { Text(e, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) } }
            }
            Column(Modifier.padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
                if (s.step == WizardStep.PREVIEW) {
                    val ready = s.preview != null && !s.isWorking
                    PlateauButton("Attiva subito", onClick = { a.onSave(true) }, enabled = ready, modifier = Modifier.fillMaxWidth())
                    PlateauSecondaryButton("Salva come bozza", onClick = { a.onSave(false) }, enabled = ready)
                } else {
                    PlateauButton("Avanti", onClick = a.onNext, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** I giorni come orb: quello scelto si accende. */
@Composable
private fun DayOrbs(selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        (1..6).forEach { d ->
            val on = d == selected
            Box(
                Modifier
                    .size(Size.minTouch + Spacing.xs)
                    .clip(CircleShape)
                    .then(if (on) Modifier.orb() else Modifier.background(PlateauTheme.extras.glassChip))
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(d) })
                    .semantics { contentDescription = "$d giorni" },
                contentAlignment = Alignment.Center,
            ) {
                Text("$d", style = NumberMedium, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Settimana con i giorni proposti accesi (solo lettura). */
@Composable
private fun WeekPreview(days: List<Int>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        WeekdayShort.forEachIndexed { i, short ->
            val on = (i + 1) in days
            Box(
                Modifier.size(Size.weekRing).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primary else PlateauTheme.extras.glassChip),
                contentAlignment = Alignment.Center,
            ) {
                Text(short, style = MaterialTheme.typography.labelMedium, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.previewItems(s: GeneratorUiState, a: GeneratorActions) {
    if (s.isWorking) { item { SkeletonList(rows = 4) }; return }
    if (s.insufficient.isNotEmpty()) {
        // Un gruppo per card: cosa manca e le due correzioni a un tocco (l'anteprima si rigenera)
        s.insufficient.forEach { m ->
            item(key = "missing-${m.muscleId}") {
                GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    AlertLine(
                        if (m.equipmentLabel != null) "Con gli attrezzi scelti non ci sono esercizi per ${m.muscleName}: aggiungi ${m.equipmentLabel} o togli ${m.muscleName}"
                        else "Nel catalogo non ci sono esercizi per ${m.muscleName}: toglilo per continuare"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        val eq = m.suggestedEquipment
                        if (eq != null) {
                            PlateauSecondaryButton("Aggiungi ${m.equipmentLabel}", icon = PlateauIcons.Plus, onClick = { a.onAddEquipment(eq) }, modifier = Modifier.weight(1f))
                        }
                        TextButton(onClick = { a.onRemoveMuscle(m.muscleId) }, modifier = Modifier.heightIn(min = Size.minTouch)) {
                            Text("Togli ${m.muscleName}", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
        return
    }
    val plan = s.preview ?: return
    item { ScreenHeader(title = plan.name, accent = "${plan.days.size} giorni") }
    plan.days.forEachIndexed { i, day ->
        item(key = "day-$i") {
            val over = s.warnings.filterIsInstance<GeneratorWarning.TimeExceeded>().firstOrNull { it.day == i }
            PreviewDayCard(day, i, s.exercises, s.exerciseNames, over?.estimatedMinutes, s.minutesPerSession) { a.onGoTo(WizardStep.MINUTES) }
        }
    }
    val below = s.warnings.filterIsInstance<GeneratorWarning.BelowVolumeTarget>()
    if (below.isNotEmpty()) item {
        Text(
            below.joinToString("\n") { "${s.muscleNames[it.muscleId] ?: it.muscleId}: ${it.sets} serie a settimana, sotto l'obiettivo" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PreviewDayCard(
    day: GeneratedDay,
    index: Int,
    exercises: Map<String, Exercise>,
    names: Map<String, String>,
    overMinutes: Int?,
    limit: Int,
    onEditMinutes: () -> Unit,
) {
    // I primi due giorni aperti, gli altri chiusi in una riga: si aprono toccandoli
    var open by rememberSaveable(index) { mutableStateOf(index < 2 || overMinutes != null) }
    val minutes = overMinutes ?: day.items.sumOf { estimatedMinutes(it.sets, it.restSec) }
    val error = MaterialTheme.colorScheme.error
    GlassCard(
        modifier = if (overMinutes != null) Modifier.border(Size.choiceBorder, error.copy(alpha = 0.5f), MaterialTheme.shapes.medium) else Modifier,
        onClick = { open = !open },
        onClickLabel = if (open) "Chiudi ${day.label}" else "Apri ${day.label}",
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(day.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            weekdayName(day.weekday)?.let {
                Text(it.take(3), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.clip(PillShape).background(PlateauTheme.extras.glassChip).padding(horizontal = Spacing.sm, vertical = Spacing.xxs))
            }
            Spacer(Modifier.weight(1f))
            Text("≈ $minutes min", style = NumberSmall, color = if (overMinutes != null) error else MaterialTheme.colorScheme.onSurface)
        }
        if (overMinutes != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { AlertLine("${overMinutes - limit} minuti oltre i $limit scelti") }
                TextButton(onClick = onEditMinutes, modifier = Modifier.heightIn(min = Size.minTouch)) { Text("Modifica", color = PlateauTheme.extras.accentText) }
            }
        }
        if (open) {
            day.items.forEachIndexed { i, item ->
                if (i > 0) HorizontalDivider(thickness = Size.hairline, color = PlateauTheme.extras.glassChip)
                val ex = exercises[item.exerciseId]
                ExerciseSummaryRow(
                    name = names[item.exerciseId] ?: item.exerciseId,
                    muscleId = ex?.primaryMuscleId.orEmpty(),
                    equipment = ex?.equipment.orEmpty(),
                    sets = item.sets, repsMin = item.repsMin, repsMax = item.repsMax, restSec = null,
                    role = ex?.isCompound,
                )
            }
        } else {
            // Riga chiusa: un pallino per muscolo, numero di esercizi e muscoli
            val muscles = day.items.mapNotNull { exercises[it.exerciseId]?.primaryMuscleId }.distinct()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                muscles.take(4).forEach { m -> Box(Modifier.size(Size.iconSmall).clip(CircleShape).orb(muscleIcon(m).second)) }
                Text(
                    "${day.items.size} esercizi · " + muscles.joinToString(", ") { com.plateau.app.ui.components.muscleName(it) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Avviso leggibile anche senza colore: icona "!" in un cerchio pieno e frase. */
@Composable
private fun AlertLine(text: String) {
    val error = MaterialTheme.colorScheme.error
    Row(
        Modifier.clip(MaterialTheme.shapes.extraSmall).background(error.copy(alpha = 0.08f)).padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Box(Modifier.size(Size.iconSmall).clip(CircleShape).background(error), contentAlignment = Alignment.Center) {
            Text("!", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onError)
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = error)
    }
}

private val PreviewExercises = listOf(
    Exercise("sq", "Squat", "[]", "quads", "glutes", "squat", "barbell", 2, true, "", "catalog"),
    Exercise("bp", "Panca piana", "[]", "chest", "triceps", "push", "barbell", 2, true, "", "catalog"),
    Exercise("rw", "Rematore con manubri", "[]", "back", "biceps", "pull", "dumbbell", 1, false, "", "catalog"),
    Exercise("rdl", "Stacco rumeno", "[]", "hamstrings", "glutes", "hinge", "barbell", 2, true, "", "catalog"),
).associateBy { it.id }

private val PreviewGenerated = GeneratorUiState(
    step = WizardStep.PREVIEW,
    furthestStep = WizardStep.PREVIEW,
    preview = GeneratedPlan("Full body", 2, GoalType.BULK, listOf(
        GeneratedDay(1, "Full body A", listOf(GeneratedItem("sq", 4, 6, 10, 120), GeneratedItem("bp", 4, 6, 10, 120), GeneratedItem("rw", 3, 8, 12, 90))),
        GeneratedDay(3, "Full body B", listOf(GeneratedItem("rdl", 4, 6, 10, 150), GeneratedItem("bp", 3, 6, 10, 120))),
        GeneratedDay(5, "Full body C", listOf(GeneratedItem("sq", 3, 8, 12, 90), GeneratedItem("rw", 3, 8, 12, 90))),
    )),
    warnings = listOf(GeneratorWarning.TimeExceeded(1, 68)),
    exercises = PreviewExercises,
    exerciseNames = PreviewExercises.mapValues { it.value.name },
)

@Preview(name = "Generatore · passo 1 · chiaro", widthDp = 380, heightDp = 820)
@Composable
private fun GeneratorDaysLight() = PlateauTheme(darkTheme = false) { GeneratorContent(GeneratorUiState(goal = GoalType.BULK), GeneratorActions()) }

@Preview(name = "Generatore · anteprima · chiaro", widthDp = 380, heightDp = 1000)
@Composable
private fun GeneratorPreviewLight() = PlateauTheme(darkTheme = false) { GeneratorContent(PreviewGenerated, GeneratorActions()) }

@Preview(name = "Generatore · anteprima · scuro", widthDp = 380, heightDp = 1000)
@Composable
private fun GeneratorPreviewDark() = PlateauTheme(darkTheme = true) { GeneratorContent(PreviewGenerated, GeneratorActions()) }

private val PreviewInsufficient = GeneratorUiState(
    step = WizardStep.PREVIEW,
    furthestStep = WizardStep.PREVIEW,
    insufficient = listOf(
        InsufficientMuscle("calves", "Polpacci", "machine", "Macchine"),
        InsufficientMuscle("forearms", "Avambracci", null, null),
    ),
)

@Preview(name = "Generatore · mancano esercizi · chiaro", widthDp = 380, heightDp = 820)
@Composable
private fun GeneratorInsufficientLight() = PlateauTheme(darkTheme = false) { GeneratorContent(PreviewInsufficient, GeneratorActions()) }

@Preview(name = "Generatore · mancano esercizi · scuro", widthDp = 380, heightDp = 820)
@Composable
private fun GeneratorInsufficientDark() = PlateauTheme(darkTheme = true) { GeneratorContent(PreviewInsufficient, GeneratorActions()) }
