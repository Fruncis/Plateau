package com.plateau.app.ui.plans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.EmptyState
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.GlowMood
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.PlateauSecondaryButton
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Spacing

/**
 * Scheda completa: giorni ed esercizi. È la stessa schermata per la scheda attiva e per quelle archiviate;
 * cambiano solo le azioni in fondo.
 */
@Composable
fun PlanDetailScreen(
    viewModel: PlanDetailViewModel,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenExercise: (String) -> Unit,
) {
    val plan by viewModel.plan.collectAsState()
    PlanDetailContent(plan, onBack, { onEdit(viewModel.planId) }, viewModel::activate, viewModel::archive, onOpenExercise,
        onDelete = { viewModel.delete(); onBack() })
}

@Composable
private fun PlanDetailContent(
    state: Loadable<PlanDetail?>,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onActivate: () -> Unit,
    onArchive: () -> Unit,
    onOpenExercise: (String) -> Unit,
    onDelete: () -> Unit = {},
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val plan = (state as? Loadable.Ready)?.value
    GlowBackdrop(mood = GlowMood.Day) {
        Column(Modifier.fillMaxSize().padding(top = top + Spacing.sm, bottom = bottom + Spacing.lg)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(PlateauIcons.Back, contentDescription = "Indietro", onClick = onBack)
                // Solo le schede non attive si possono eliminare (la scheda attiva va prima archiviata)
                if (plan != null && plan.plan.status != "active") {
                    Spacer(Modifier.weight(1f))
                    CircleIconButton(PlateauIcons.Trash, contentDescription = "Elimina scheda", onClick = { confirmDelete = true })
                }
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                when {
                    state is Loadable.Loading -> Unit
                    plan == null -> item { EmptyState("Scheda non trovata", "Potrebbe essere stata eliminata.") }
                    else -> {
                        val active = plan.plan.status == "active"
                        item {
                            ScreenHeader(
                                eyebrow = if (active) "Scheda attiva" else "Archivio · ${planPeriod(plan.plan.startDate, plan.plan.updatedAt)}",
                                title = plan.plan.name,
                            )
                        }
                        item { PlanChips(plan) }
                        val sets = plan.days.sumOf { d -> d.exercises.sumOf { it.planExercise.sets } }
                        item {
                            Text(
                                "${plan.days.sumOf { it.exercises.size }.let { if (it == 1) "1 esercizio" else "$it esercizi" }} · $sets serie a settimana",
                                style = MaterialTheme.typography.labelMedium,
                                color = PlateauTheme.extras.accentText,
                            )
                        }
                        if (plan.days.isEmpty()) item { EmptyState("Nessun giorno", "Apri Modifica scheda per aggiungere i giorni.") }
                        items(plan.days, key = { it.day.id }) { day -> PlanDayCard(day, onOpenExercise) }
                    }
                }
            }
            if (plan != null) {
                Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (plan.plan.status == "active") {
                        PlateauButton("Modifica scheda", icon = PlateauIcons.Plan, onClick = onEdit, modifier = Modifier.fillMaxWidth())
                        PlateauSecondaryButton("Archivia scheda", onClick = onArchive)
                    } else {
                        PlateauButton("Riattiva scheda", onClick = onActivate, modifier = Modifier.fillMaxWidth())
                        PlateauSecondaryButton("Modifica scheda", icon = PlateauIcons.Plan, onClick = onEdit)
                    }
                }
            }
        }
    }
    if (confirmDelete && plan != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Eliminare ${plan.plan.name}?") },
            text = { Text("La scheda e i suoi giorni spariscono. Le serie già registrate restano nei Progressi.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Elimina", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annulla") } },
        )
    }
}

@Preview(name = "Scheda · chiaro", widthDp = 380, heightDp = 900)
@Composable
private fun PlanDetailLightPreview() = PlateauTheme(darkTheme = false) {
    PlanDetailContent(Loadable.Ready(previewPlan()), {}, {}, {}, {}, {})
}

@Preview(name = "Scheda archiviata · scuro", widthDp = 380, heightDp = 900)
@Composable
private fun PlanDetailArchivedPreview() = PlateauTheme(darkTheme = true) {
    PlanDetailContent(Loadable.Ready(previewPlan("p2", "Upper/Lower", "archived")), {}, {}, {}, {}, {})
}
