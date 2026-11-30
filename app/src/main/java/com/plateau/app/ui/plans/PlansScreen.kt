package com.plateau.app.ui.plans

import com.plateau.app.ui.components.LocalWorkoutBarInset
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import com.plateau.app.ui.components.Chevron
import com.plateau.app.ui.components.OrbIcon
import com.plateau.app.domain.usecase.DiscoverSummary
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.GlassCard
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
import com.plateau.app.ui.theme.staggerIn
import java.util.Calendar

/** Le strade per una scheda nuova, raccolte sotto il "+" (vuota, con esercizi, dal generatore, da un file). */
data class NewPlanActions(
    val onEmpty: () -> Unit = {},
    val onCompose: () -> Unit = {},
    val onGenerate: () -> Unit = {},
    val onImport: () -> Unit = {},
)

@Composable
fun PlansScreen(
    viewModel: PlansViewModel,
    onOpenPlan: (String) -> Unit,
    onEditPlan: (String) -> Unit,
    newPlan: NewPlanActions,
    onOpenDiscover: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    val archived by viewModel.archivedDetails.collectAsState()
    val discover by viewModel.discoverSummary.collectAsState()
    PlansContent(
        state = state,
        archived = archived,
        discover = discover,
        onOpenDiscover = onOpenDiscover,
        onOpenPlan = onOpenPlan,
        onEditPlan = onEditPlan,
        newPlan = newPlan,
        onActivateDraft = viewModel::activateDraft,
        onDiscardDraft = viewModel::discardDraft,
    )
}

@Composable
private fun PlansContent(
    state: PlansUiState,
    archived: List<PlanDetail>,
    discover: DiscoverSummary?,
    onOpenDiscover: () -> Unit,
    onOpenPlan: (String) -> Unit,
    onEditPlan: (String) -> Unit,
    newPlan: NewPlanActions,
    onActivateDraft: (String) -> Unit,
    onDiscardDraft: (String) -> Unit,
) {
    var showNew by rememberSaveable { mutableStateOf(false) }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val todayIso = Calendar.getInstance().get(Calendar.DAY_OF_WEEK).let { (it + 5) % 7 + 1 }
    val plan = state.active
    GlowBackdrop(mood = GlowMood.Day) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.lg, top = top + Spacing.sm, bottom = Size.tabBarHeight + LocalWorkoutBarInset.current + Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item {
                ScreenHeader(eyebrow = if (plan != null) "Scheda attiva" else null, title = plan?.plan?.name ?: "Le tue", accent = if (plan == null) "schede" else null) {
                    CircleIconButton(PlateauIcons.Plus, contentDescription = "Nuova scheda", onClick = { showNew = true })
                }
            }
            // Bozze in attesa (rotazione automatica o schede generate): prima di tutto, si decide qui
            if (state.draftReviews.isNotEmpty()) {
                item { SectionLabel("Da rivedere") }
                items(state.draftReviews, key = { "draft-${it.plan.id}" }) { review ->
                    DraftCard(review, onActivate = { onActivateDraft(review.plan.id) }, onDiscard = { onDiscardDraft(review.plan.id) }, onOpen = { onOpenPlan(review.plan.id) })
                }
            }
            when {
                state.isLoading -> item { SkeletonList(rows = 4) }
                plan == null -> {
                    item { EmptyState("Nessuna scheda attiva", "Crea una scheda con i tuoi giorni di allenamento, generane una o importala da un file.", Modifier.padding(vertical = Spacing.lg)) }
                    item { PlateauButton("Crea la tua prima scheda", onClick = { showNew = true }, modifier = Modifier.fillMaxWidth()) }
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
            // Scopri non e' piu' una tab: si apre da qui, con quanti esercizi ci sono e quanti ne consigliamo
            if (!state.isLoading) item { DiscoverCard(discover, onOpenDiscover) }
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
    if (showNew) {
        FilterSheet(title = "Nuova scheda", onDismiss = { showNew = false }) {
            NewPlanOption(PlateauIcons.Plan, "Vuota", "Nome, obiettivo e giorni: gli esercizi li aggiungi dopo.") { showNew = false; newPlan.onEmpty() }
            NewPlanOption(PlateauIcons.Lift, "Con gli esercizi", "Componi giorni ed esercizi in una volta, con il controllo dei volumi.") { showNew = false; newPlan.onCompose() }
            NewPlanOption(PlateauIcons.Bolt, "Generata per te", "Rispondi a poche domande: livello, giorni, attrezzi.") { showNew = false; newPlan.onGenerate() }
            NewPlanOption(PlateauIcons.Filter, "Importata", "Da un file o da un testo incollato, poi la rivedi.") { showNew = false; newPlan.onImport() }
        }
    }
}

@Composable
private fun NewPlanOption(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String, onClick: () -> Unit) {
    MetricCard(icon = icon, tone = OrbTone.Ember, value = title, valueStyle = MaterialTheme.typography.titleMedium, caption = body, onClick = onClick)
}

/** Bozza da rivedere: per una rotazione gli esercizi cambiati; Attiva o Scarta. */
@Composable
private fun DraftCard(review: DraftReview, onActivate: () -> Unit, onDiscard: () -> Unit, onOpen: () -> Unit) {
    GlassCard(onClick = onOpen, onClickLabel = "Apri ${review.plan.name}", verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(review.plan.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        if (review.plan.origin == "rotated") {
            Text(
                if (review.changes.isEmpty()) "Nuovo ciclo, nessun esercizio sostituito." else "Esercizi nuovi per il prossimo ciclo:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            review.changes.forEach { (old, new) ->
                Text("$old → $new", style = MaterialTheme.typography.bodyMedium, color = PlateauTheme.extras.accentText)
            }
        } else {
            Text("Bozza pronta da attivare.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            PlateauSecondaryButton("Attiva", icon = PlateauIcons.Check, onClick = onActivate)
            PlateauSecondaryButton("Scarta", icon = PlateauIcons.Close, onClick = onDiscard)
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

private val PreviewDraft = DraftReview(
    Plan("d", "PPL · ciclo 2", 2, "BULK", 0, "draft", "rotated", "p1", 0, 0),
    listOf("Panca piana" to "Panca inclinata", "Curl manubri" to "Hammer curl"),
)

@Preview(name = "Schede · chiaro", widthDp = 380, heightDp = 900)
@Composable
private fun PlansLightPreview() = PlateauTheme(darkTheme = false) {
    PlansContent(PlansUiState(active = previewPlan(), draftReviews = listOf(PreviewDraft), isLoading = false), listOf(previewPlan("p2", "Upper/Lower", "archived")), DiscoverSummary(67, 2), {}, {}, {}, NewPlanActions(), {}, {})
}

@Preview(name = "Schede · scuro", widthDp = 380, heightDp = 900)
@Composable
private fun PlansDarkPreview() = PlateauTheme(darkTheme = true) {
    PlansContent(PlansUiState(active = previewPlan(), isLoading = false), listOf(previewPlan("p2", "Upper/Lower", "archived")), DiscoverSummary(67, 2), {}, {}, {}, NewPlanActions(), {}, {})
}

@Preview(name = "Schede · vuota", widthDp = 380, heightDp = 820)
@Composable
private fun PlansEmptyPreview() = PlateauTheme(darkTheme = false) {
    PlansContent(PlansUiState(isLoading = false), emptyList(), DiscoverSummary(67, 2), {}, {}, {}, NewPlanActions(), {}, {})
}

/** Card che apre Scopri: orb con la lente, "67 esercizi · 2 consigliati per te", chevron. */
@Composable
private fun DiscoverCard(summary: DiscoverSummary?, onOpen: () -> Unit) {
    GlassCard(onClick = onOpen, onClickLabel = "Apri Scopri") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            OrbIcon(PlateauIcons.Search, tone = OrbTone.Fresh)
            Column(Modifier.weight(1f)) {
                Text("Scopri esercizi", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                if (summary != null) {
                    val recs = if (summary.recommended > 0) " · ${summary.recommended} consigliati per te" else ""
                    Text("${summary.catalogCount} esercizi$recs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Chevron()
        }
    }
}
