package com.plateau.app.ui.plans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plateau.app.data.local.entity.Plan
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Spacing

/** Azioni secondarie della schermata Schede che portano ad altri flussi (import, generatore). */
data class PlansActions(
    val onNewPlan: () -> Unit = {},
    val onImport: (() -> Unit)? = null,
    val onGenerate: (() -> Unit)? = null
)

@Composable
fun PlansScreen(viewModel: PlansViewModel, actions: PlansActions, header: @Composable () -> Unit = {}) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    NotificationPermissionOnDraft(state.drafts.isNotEmpty())
    PlansContent(state, actions, viewModel::activate, viewModel::delete, header, viewModel::activateDraft, viewModel::discardDraft)
}

@Composable
internal fun PlansContent(
    state: PlansUiState,
    actions: PlansActions,
    onActivate: (String) -> Unit,
    onDelete: (String) -> Unit,
    header: @Composable () -> Unit = {},
    onActivateDraft: (String) -> Unit = {},
    onDiscardDraft: (String) -> Unit = {}
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            Text("Schede", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            // Azione primaria: l'import se disponibile (Fase 2), altrimenti la nuova scheda manuale.
            val primaryImport = actions.onImport
            if (primaryImport != null) {
                PlateauButton("Importa scheda", onClick = primaryImport, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    OutlinedButton(onClick = actions.onNewPlan) { Text("Nuova scheda") }
                    actions.onGenerate?.let { OutlinedButton(onClick = it) { Text("Genera scheda") } }
                }
            } else {
                PlateauButton("Nuova scheda", onClick = actions.onNewPlan, modifier = Modifier.fillMaxWidth())
                actions.onGenerate?.let { OutlinedButton(onClick = it) { Text("Genera scheda") } }
            }
            header()
            ActivePlanCard(state.active)
            if (state.draftReviews.isNotEmpty()) {
                SectionTitle("Bozze da rivedere")
                state.draftReviews.forEach { review ->
                    DraftReviewCard(review, onActivate = { onActivateDraft(review.plan.id) }, onDiscard = { onDiscardDraft(review.plan.id) })
                }
            }
            SectionTitle("Archivio")
            if (state.archived.isEmpty()) {
                Text("Nessuna scheda archiviata", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.archived.forEach { PlanRow(it, "Attiva", onActivate, onDelete) }
        }
    }
}

@Composable
private fun SectionTitle(text: String) =
    Text(text, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)

@Composable
private fun ActivePlanCard(active: PlanDetail?) {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text("Scheda attiva", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (active == null) {
                Text("Nessuna scheda attiva", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                return@Column
            }
            Text(active.plan.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            active.days.forEach { day ->
                Text(
                    "${weekdayName(day.day.weekday)} · ${day.day.label}: " + day.exercises.joinToString { it.exercise.name },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PlanRow(plan: Plan, activateLabel: String, onActivate: (String) -> Unit, onDelete: (String) -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(plan.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(originLabel(plan.origin), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { onActivate(plan.id) }) { Text(activateLabel) }
            TextButton(onClick = { onDelete(plan.id) }) { Text("Elimina") }
        }
    }
}

internal fun weekdayName(weekday: Int?): String = when (weekday) {
    1 -> "Lunedì"; 2 -> "Martedì"; 3 -> "Mercoledì"; 4 -> "Giovedì"
    5 -> "Venerdì"; 6 -> "Sabato"; 7 -> "Domenica"; else -> "Non assegnato"
}

private fun originLabel(origin: String) = when (origin) {
    "imported" -> "Importata"
    "generated" -> "Generata"
    "rotated" -> "Rotazione"
    else -> "Manuale"
}

private val PreviewState = PlansUiState(
    archived = listOf(Plan("a", "Forza 2025", 2, "BULK", 0, "archived", "manual", null, 0, 0)),
    isLoading = false
)

@Preview(name = "Schede scuro")
@Composable
private fun PlansDark() = PlateauTheme(darkTheme = true) { PlansContent(PreviewState, PlansActions(), {}, {}) }

@Preview(name = "Schede chiaro")
@Composable
private fun PlansLight() = PlateauTheme(darkTheme = false) { PlansContent(PreviewState, PlansActions(), {}, {}) }

/** Chiede il permesso delle notifiche (API 33+) la prima volta che c'è una bozza, non all'avvio. */
@Composable
private fun NotificationPermissionOnDraft(hasDraft: Boolean) {
    if (android.os.Build.VERSION.SDK_INT < 33) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    var asked by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(hasDraft) {
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.POST_NOTIFICATIONS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (hasDraft && !granted && !asked) {
            asked = true
            launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
