package com.plateau.app.ui.plans

import com.plateau.app.ui.components.GlowBackdrop
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plateau.app.data.local.entity.Plan
import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.domain.model.PlanExerciseWithDetails
import com.plateau.app.ui.components.Stepper
import com.plateau.app.ui.session.formatWeight
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

/** Azioni della schermata Schede che portano ad altri flussi (nuova, import, generatore). */
data class PlansActions(
    val onNewPlan: () -> Unit = {},
    val onImport: (() -> Unit)? = null,
    val onGenerate: (() -> Unit)? = null
)

/** Modifica di un esercizio della scheda in uso. */
fun interface ExerciseEditor {
    fun save(planExerciseId: String, sets: Int, repsMin: Int, repsMax: Int, restSec: Int, targetWeight: Double?): Boolean
}

@Composable
fun PlansScreen(viewModel: PlansViewModel, actions: PlansActions, header: @Composable () -> Unit = {}) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    NotificationPermissionOnDraft(state.drafts.isNotEmpty())
    PlansContent(
        state, actions, viewModel::activate, viewModel::delete, header, viewModel::activateDraft, viewModel::discardDraft,
        ExerciseEditor(viewModel::updateExercise)
    )
}

/**
 * Al centro la scheda in uso con tutti i suoi esercizi, modificabili con un tocco. Le altre azioni
 * (nuova, importa, genera) sono icone piccole in alto; archivio e bozze restano sotto, compatti.
 */
@Composable
internal fun PlansContent(
    state: PlansUiState,
    actions: PlansActions,
    onActivate: (String) -> Unit,
    onDelete: (String) -> Unit,
    header: @Composable () -> Unit = {},
    onActivateDraft: (String) -> Unit = {},
    onDiscardDraft: (String) -> Unit = {},
    editor: ExerciseEditor = ExerciseEditor { _, _, _, _, _, _ -> true }
) {
    var editing by remember { mutableStateOf<PlanExerciseWithDetails?>(null) }
    var showOthers by rememberSaveable { mutableStateOf(false) }
    GlowBackdrop {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(start = Spacing.xl, top = Spacing.xl, end = Spacing.xl, bottom = Spacing.xl + Size.tabBarHeight),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Schede", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
                actions.onImport?.let { IconButton(onClick = it) { Icon(Icons.Filled.FileUpload, contentDescription = "Importa scheda") } }
                actions.onGenerate?.let { IconButton(onClick = it) { Icon(Icons.Filled.AutoAwesome, contentDescription = "Genera scheda") } }
                IconButton(onClick = actions.onNewPlan) { Icon(Icons.Filled.Add, contentDescription = "Nuova scheda") }
            }
            header()
            val active = state.active
            if (active == null) {
                if (!state.isLoading) EmptyActive()
            } else {
                ActivePlan(active) { editing = it }
            }
            if (state.draftReviews.isNotEmpty()) {
                SectionTitle("Bozze da rivedere")
                state.draftReviews.forEach { review ->
                    DraftReviewCard(review, onActivate = { onActivateDraft(review.plan.id) }, onDiscard = { onDiscardDraft(review.plan.id) })
                }
            }
            if (state.archived.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Size.minTouch).clickable { showOthers = !showOthers },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Altre schede (${state.archived.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Icon(if (showOthers) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = if (showOthers) "Nascondi" else "Mostra")
                }
                if (showOthers) state.archived.forEach { PlanRow(it, onActivate, onDelete) }
            }
        }
    }
    editing?.let { item ->
        EditExerciseDialog(item, onDismiss = { editing = null }) { sets, min, max, rest, weight ->
            if (editor.save(item.planExercise.id, sets, min, max, rest, weight)) editing = null
        }
    }
}

@Composable
private fun EmptyActive() {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text("Nessuna scheda in uso", style = MaterialTheme.typography.titleLarge)
            Text(
                "Crea, importa o genera una scheda con le icone in alto.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) =
    Text(text, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)

/** La scheda in uso, giorno per giorno: ogni esercizio mostra serie, ripetizioni, carico ed è modificabile. */
@Composable
private fun ActivePlan(plan: PlanDetail, onEdit: (PlanExerciseWithDetails) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Text("In uso", style = MaterialTheme.typography.labelMedium, color = PlateauTheme.extras.accentText)
        Text(plan.plan.name, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        plan.days.forEach { DayCard(it, onEdit) }
    }
}

@Composable
private fun DayCard(day: PlanDayWithExercises, onEdit: (PlanExerciseWithDetails) -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(vertical = Spacing.sm)) {
            Text(
                "${weekdayName(day.day.weekday)} · ${day.day.label}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            )
            day.exercises.forEachIndexed { i, item ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = Spacing.lg), color = MaterialTheme.colorScheme.outline)
                ExerciseRow(item) { onEdit(item) }
            }
        }
    }
}

@Composable
private fun ExerciseRow(item: PlanExerciseWithDetails, onClick: () -> Unit) {
    val pe = item.planExercise
    Row(
        Modifier.fillMaxWidth().heightIn(min = Size.minTouch).clickable(onClick = onClick).padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(item.exercise.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "${pe.sets} × ${pe.repsMin}" + (if (pe.repsMax != pe.repsMin) "–${pe.repsMax}" else "") +
                    (pe.targetWeight?.let { " · ${formatWeight(it)} kg" } ?: "") + " · rec. ${pe.restSec} s",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(Icons.Filled.Edit, contentDescription = "Modifica ${item.exercise.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Modifica comoda con − e +: serie, ripetizioni (min e max), carico a passi di 2,5 kg, recupero a passi di 15 s. */
@Composable
private fun EditExerciseDialog(item: PlanExerciseWithDetails, onDismiss: () -> Unit, onSave: (Int, Int, Int, Int, Double?) -> Unit) {
    val pe = item.planExercise
    var sets by remember { mutableStateOf(pe.sets) }
    var min by remember { mutableStateOf(pe.repsMin) }
    var max by remember { mutableStateOf(pe.repsMax) }
    var rest by remember { mutableStateOf(pe.restSec) }
    var weight by remember { mutableStateOf(pe.targetWeight ?: item.lastSets.firstOrNull()?.weight) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.exercise.name) },
        confirmButton = { TextButton(onClick = { onSave(sets, min, max, rest, weight) }) { Text("Salva") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Stepper("Serie", "$sets", { sets-- }, { sets++ }, minusEnabled = sets > 1, plusEnabled = sets < 20)
                Stepper("Ripetizioni minime", "$min", { min-- }, { min++; if (max < min) max = min }, minusEnabled = min > 1)
                Stepper("Ripetizioni massime", "$max", { max--; if (min > max) min = max }, { max++ }, minusEnabled = max > 1, plusEnabled = max < 100)
                Stepper(
                    "Peso (kg)", weight?.let(::formatWeight) ?: "–",
                    { weight = weight?.let { (it - WEIGHT_STEP).takeIf { w -> w > 0 } } },
                    { weight = (weight ?: 0.0) + WEIGHT_STEP },
                    minusEnabled = weight != null
                )
                Stepper("Recupero (s)", "$rest", { rest = (rest - REST_STEP).coerceAtLeast(0) }, { rest = (rest + REST_STEP).coerceAtMost(900) })
            }
        }
    )
}

private const val WEIGHT_STEP = 2.5
private const val REST_STEP = 15

/** Scheda archiviata: icone piccole per attivarla o eliminarla. */
@Composable
private fun PlanRow(plan: Plan, onActivate: (String) -> Unit, onDelete: (String) -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.padding(start = Spacing.lg, end = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = Spacing.sm)) {
                Text(plan.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(originLabel(plan.origin), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { onActivate(plan.id) }) { Icon(Icons.Filled.CheckCircle, contentDescription = "Usa ${plan.name}") }
            IconButton(onClick = { confirm = true }) { Icon(Icons.Filled.Delete, contentDescription = "Elimina ${plan.name}") }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Eliminare ${plan.name}?") },
            text = { Text("La scheda e i suoi giorni vengono eliminati. Gli allenamenti già registrati restano.") },
            confirmButton = { TextButton(onClick = { confirm = false; onDelete(plan.id) }) { Text("Elimina") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Annulla") } }
        )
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

/** Chiede il permesso delle notifiche (API 33+) la prima volta che c'è una bozza, non all'avvio. */
@Composable
private fun NotificationPermissionOnDraft(hasDraft: Boolean) {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(hasDraft) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (hasDraft && !granted && !asked) {
            asked = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

private val PreviewState = PlansUiState(
    archived = listOf(Plan("a", "Forza 2025", 2, "BULK", 0, "archived", "manual", null, 0, 0)),
    isLoading = false
)

@Preview(name = "Schede scuro")
@Composable
private fun PlansDark() = PlateauTheme(darkTheme = true) { PlansContent(PreviewState, PlansActions(onImport = {}, onGenerate = {}), {}, {}) }

@Preview(name = "Schede chiaro")
@Composable
private fun PlansLight() = PlateauTheme(darkTheme = false) { PlansContent(PreviewState, PlansActions(onImport = {}, onGenerate = {}), {}, {}) }
