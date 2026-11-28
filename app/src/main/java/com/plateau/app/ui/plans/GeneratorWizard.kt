package com.plateau.app.ui.plans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plateau.app.domain.model.GeneratorWarning
import com.plateau.app.ui.components.GoalToggle
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.StepErrorCard
import com.plateau.app.ui.components.StepIndicator
import androidx.compose.material3.TextButton
import com.plateau.app.ui.profile.EQUIPMENT_OPTIONS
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeneratorWizard(viewModel: GeneratorViewModel, onDone: () -> Unit) {
    val s by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(s.savedPlanId) { if (s.savedPlanId != null) onDone() }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(horizontal = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (s.step == WizardStep.DAYS) onDone() else viewModel.back() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro")
                }
                Text("Genera scheda", style = MaterialTheme.typography.titleLarge)
            }
            StepIndicator(
                labels = WizardStep.entries.map { stepLabel(it) },
                current = s.step.ordinal,
                reachable = s.furthestStep.ordinal,
                onSelect = { viewModel.goTo(WizardStep.entries[it]) },
                errorSteps = s.errorSteps.map { it.ordinal }.toSet(),
                modifier = Modifier.padding(horizontal = Spacing.xl)
            )
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg)
            ) {
                GoalToggle(s.goal, viewModel::setGoal, Modifier.fillMaxWidth())
                when (s.step) {
                    WizardStep.DAYS -> {
                        Text("Quanti giorni a settimana?", style = MaterialTheme.typography.headlineMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            (1..6).forEach { d -> FilterChip(s.daysPerWeek == d, { viewModel.setDays(d) }, { Text("$d") }) }
                        }
                    }
                    WizardStep.MINUTES -> {
                        Text("Minuti per seduta: ${s.minutesPerSession}", style = MaterialTheme.typography.headlineMedium)
                        Slider(
                            value = s.minutesPerSession.toFloat(),
                            onValueChange = { viewModel.setMinutes((it / 5).toInt() * 5) },
                            valueRange = 20f..120f
                        )
                    }
                    WizardStep.MUSCLES -> {
                        Text("Gruppi muscolari", style = MaterialTheme.typography.headlineMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            WIZARD_MUSCLES.forEach { m -> FilterChip(m in s.muscleIds, { viewModel.toggleMuscle(m) }, { Text(s.muscleNames[m] ?: m) }) }
                        }
                    }
                    WizardStep.LEVEL -> {
                        Text("Livello", style = MaterialTheme.typography.headlineMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            listOf(1 to "Beginner", 2 to "Intermedio", 3 to "Esperto").forEach { (l, t) ->
                                FilterChip(s.level == l, { viewModel.setLevel(l) }, { Text(t) })
                            }
                        }
                    }
                    WizardStep.EQUIPMENT -> {
                        Text("Attrezzatura", style = MaterialTheme.typography.headlineMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            EQUIPMENT_OPTIONS.forEach { (id, t) -> FilterChip(id in s.equipment, { viewModel.toggleEquipment(id) }, { Text(t) }) }
                        }
                    }
                    WizardStep.PREVIEW -> Preview(s, viewModel::goTo)
                }
                s.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            }
            if (s.step == WizardStep.PREVIEW) {
                Column(Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    PlateauButton("Crea e attiva", onClick = { viewModel.save(true) }, enabled = s.preview != null && !s.isWorking, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(onClick = { viewModel.save(false) }, enabled = s.preview != null && !s.isWorking, modifier = Modifier.fillMaxWidth()) {
                        Text("Crea come bozza")
                    }
                }
            } else {
                PlateauButton("Avanti", onClick = viewModel::next, modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.lg))
            }
        }
    }
}

@Composable
private fun Preview(s: GeneratorUiState, goTo: (WizardStep) -> Unit) {
    if (s.isWorking) {
        Text("Creazione della scheda…", style = MaterialTheme.typography.bodyLarge)
        return
    }
    if (s.insufficientMuscles.isNotEmpty()) {
        StepErrorCard(
            "Non ci sono esercizi adatti per: ${s.insufficientMuscles.joinToString()}. Togli questi gruppi o aggiungi attrezzatura.",
            "Modifica i gruppi muscolari"
        ) { goTo(WizardStep.MUSCLES) }
        TextButton(onClick = { goTo(WizardStep.EQUIPMENT) }) { Text("Modifica l'attrezzatura") }
        return
    }
    val plan = s.preview ?: return
    Text(plan.name, style = MaterialTheme.typography.headlineMedium)
    plan.days.forEachIndexed { i, day ->
        Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text("${weekdayName(day.weekday)} · ${day.label}", style = MaterialTheme.typography.titleMedium)
                day.items.forEach { item ->
                    Text(
                        "${s.exerciseNames[item.exerciseId] ?: item.exerciseId}: ${item.sets} × ${item.repsMin}–${item.repsMax}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                s.warnings.filterIsInstance<GeneratorWarning.TimeExceeded>().firstOrNull { it.day == i }?.let {
                    StepErrorCard("Durata stimata ${it.estimatedMinutes} min: oltre i ${s.minutesPerSession} scelti", "Modifica i minuti") { goTo(WizardStep.MINUTES) }
                }
            }
        }
    }
    s.warnings.filterIsInstance<GeneratorWarning.BelowVolumeTarget>().forEach {
        Text("${s.muscleNames[it.muscleId] ?: it.muscleId}: ${it.sets} serie a settimana, sotto l'obiettivo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
