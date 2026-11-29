package com.plateau.app.ui.plans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import com.plateau.app.ui.theme.staggerIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.entity.Plan
import com.plateau.app.data.local.entity.PlanDay
import com.plateau.app.data.local.entity.PlanExercise
import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.domain.model.PlanExerciseWithDetails
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.EmptyState
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.GlowMood
import com.plateau.app.ui.components.MetricCard
import com.plateau.app.ui.components.OrbTone
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.PlateauSecondaryButton
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.SkeletonList
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import java.util.Calendar

@Composable
fun PlansScreen(
    viewModel: PlansViewModel,
    onOpenPlan: (String) -> Unit,
    onEditPlan: (String) -> Unit,
    onNewPlan: () -> Unit,
) {
    val active by viewModel.active.collectAsState()
    val archived by viewModel.archived.collectAsState()
    PlansContent(active, archived, onOpenPlan, onEditPlan, onNewPlan)
}

@Composable
private fun PlansContent(
    active: Loadable<PlanDetail?>,
    archived: List<PlanDetail>,
    onOpenPlan: (String) -> Unit,
    onEditPlan: (String) -> Unit,
    onNewPlan: () -> Unit,
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val todayIso = Calendar.getInstance().get(Calendar.DAY_OF_WEEK).let { (it + 5) % 7 + 1 }
    val plan = (active as? Loadable.Ready)?.value
    GlowBackdrop(mood = GlowMood.Day) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.lg, top = top + Spacing.sm, bottom = Size.tabBarHeight + Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item {
                ScreenHeader(eyebrow = if (plan != null) "Scheda attiva" else null, title = plan?.plan?.name ?: "Le tue", accent = if (plan == null) "schede" else null) {
                    CircleIconButton(PlateauIcons.Plus, contentDescription = "Nuova scheda", onClick = onNewPlan)
                }
            }
            when {
                active is Loadable.Loading -> item { SkeletonList(rows = 4) }
                plan == null -> {
                    item { EmptyState("Nessuna scheda attiva", "Crea una scheda con i tuoi giorni di allenamento, poi aggiungi gli esercizi da Scopri.", Modifier.padding(vertical = Spacing.lg)) }
                    item { PlateauButton("Crea la tua prima scheda", onClick = onNewPlan, modifier = Modifier.fillMaxWidth()) }
                }
                else -> {
                    item { PlanChips(plan) }
                    item {
                        if (plan.days.isEmpty()) EmptyState("Nessun giorno", "Apri Modifica scheda per aggiungere i giorni.")
                        else PlanDaysList(
                            plan.days, todayIso,
                            onOpenDay = { onOpenPlan(plan.plan.id) },
                            onAddExercises = { onEditPlan(plan.plan.id) },
                        )
                    }
                    item { PlateauSecondaryButton("Modifica scheda", icon = PlateauIcons.Plan, onClick = { onEditPlan(plan.plan.id) }) }
                }
            }
            if (archived.isNotEmpty()) {
                item { SectionLabel("Archivio", Modifier.padding(top = Spacing.sm)) }
                itemsIndexed(archived, key = { _, p -> p.plan.id }) { i, p ->
                    MetricCard(
                        modifier = Modifier.staggerIn(i),
                        icon = null,
                        orbLabel = p.days.size.toString(),
                        tone = if (p.days.size % 2 == 0) OrbTone.Fresh else OrbTone.Dusk,
                        value = p.plan.name,
                        valueStyle = MaterialTheme.typography.titleMedium,
                        caption = "${planPeriod(p.plan.startDate, p.plan.updatedAt)} · ${p.days.size} giorni",
                        onClick = { onOpenPlan(p.plan.id) },
                    )
                }
            }
        }
    }
}

// --- Dati d'esempio per le preview -------------------------------------------------------------

internal fun previewPlan(id: String = "p1", name: String = "PPL", status: String = "active"): PlanDetail {
    val bench = Exercise("ex_panca_piana", "Panca piana", "[]", "chest", "triceps", "push", "barbell", 2, true, "", "catalog")
    val ohp = Exercise("ex_military_press", "Military press", "[]", "shoulders", "triceps", "push", "barbell", 2, true, "", "catalog")
    val row = Exercise("ex_rematore", "Rematore bilanciere", "[]", "back", "biceps", "pull", "barbell", 2, true, "", "catalog")
    val squat = Exercise("ex_squat", "Squat", "[]", "quads", "glutes", "squat", "barbell", 3, true, "", "catalog")
    fun pe(day: String, ex: Exercise, i: Int, kg: Double?) = PlanExerciseWithDetails(PlanExercise("$day$i", day, ex.id, i, 4, 8, 10, kg, 120, null), ex, emptyList())
    val days = listOf(
        PlanDayWithExercises(PlanDay("d1", id, 1, "Push A", 0), listOf(pe("d1", bench, 0, 80.0), pe("d1", ohp, 1, 50.0))),
        PlanDayWithExercises(PlanDay("d2", id, 3, "Pull A", 1), listOf(pe("d2", row, 0, 70.0))),
        PlanDayWithExercises(PlanDay("d3", id, 5, "Legs A", 2), listOf(pe("d3", squat, 0, 120.0))),
    )
    return PlanDetail(Plan(id, name, 2, "BULK", 1_767_225_600_000, status, "manual", null, 0, 1_774_000_000_000), days)
}

@Preview(name = "Schede · chiaro", widthDp = 380, heightDp = 820)
@Composable
private fun PlansLightPreview() = PlateauTheme(darkTheme = false) {
    PlansContent(Loadable.Ready(previewPlan()), listOf(previewPlan("p2", "Upper/Lower", "archived")), {}, {}, {})
}

@Preview(name = "Schede · scuro", widthDp = 380, heightDp = 820)
@Composable
private fun PlansDarkPreview() = PlateauTheme(darkTheme = true) {
    PlansContent(Loadable.Ready(previewPlan()), listOf(previewPlan("p2", "Upper/Lower", "archived")), {}, {}, {})
}

@Preview(name = "Schede · vuota", widthDp = 380, heightDp = 820)
@Composable
private fun PlansEmptyPreview() = PlateauTheme(darkTheme = false) {
    PlansContent(Loadable.Ready(null), emptyList(), {}, {}, {})
}
