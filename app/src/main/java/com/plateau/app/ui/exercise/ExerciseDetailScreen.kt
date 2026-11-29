package com.plateau.app.ui.exercise

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.entity.MuscleGroup
import com.plateau.app.domain.model.ExerciseDetail
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.EmptyState
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.GlowMood
import com.plateau.app.ui.components.MiniBar
import com.plateau.app.ui.components.MuscleChip
import com.plateau.app.ui.components.OrbIcon
import com.plateau.app.ui.components.OrbLabel
import com.plateau.app.ui.components.OrbTone
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.ValueStepper
import com.plateau.app.ui.components.glass
import com.plateau.app.ui.components.it
import com.plateau.app.ui.components.muscleIcon
import com.plateau.app.ui.components.orb
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.plans.weekdayName
import com.plateau.app.ui.theme.NumberMedium
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

@Composable
fun ExerciseDetailScreen(viewModel: ExerciseDetailViewModel, onBack: () -> Unit, onCreatePlan: () -> Unit) {
    val detail by viewModel.detail.collectAsState()
    val plan by viewModel.activePlan.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.added.collect { day -> snackbar.showSnackbar("Aggiunto a $day") }
    }
    ExerciseDetailContent(
        detail = detail,
        plan = plan,
        snackbar = snackbar,
        onBack = onBack,
        onCreatePlan = onCreatePlan,
        onAdd = viewModel::addToDay,
    )
}

@Composable
private fun ExerciseDetailContent(
    detail: ExerciseDetail?,
    plan: PlanDetail?,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onCreatePlan: () -> Unit,
    onAdd: (dayId: String, dayLabel: String, sets: Int, repsMin: Int, repsMax: Int) -> Unit,
) {
    var showAdd by rememberSaveable { mutableStateOf(false) }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    GlowBackdrop(mood = GlowMood.Dusk) {
        Column(Modifier.fillMaxSize().padding(top = top + Spacing.sm, bottom = bottom + Spacing.lg)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg)) {
                CircleIconButton(PlateauIcons.Back, contentDescription = "Indietro", onClick = onBack)
            }
            if (detail == null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Caricamento…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                return@Column
            }
            val ex = detail.exercise
            val (icon, tone) = muscleIcon(ex.primaryMuscleId)
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        OrbIcon(icon, tone = tone, size = Size.orbLarge)
                        ScreenHeader(eyebrow = detail.primaryMuscle.name, title = ex.name, modifier = Modifier.weight(1f))
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        MuscleChip(equipmentLabel(ex.equipment), emphasized = true)
                        MuscleChip(difficultyLabel(ex.difficulty))
                        MuscleChip(if (ex.isCompound) "Multiarticolare" else "Isolamento")
                    }
                }
                item {
                    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        SectionLabel("Come si esegue")
                        formSteps(ex).forEachIndexed { i, step ->
                            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
                                OrbLabel("${i + 1}", tone = if (i == 0) OrbTone.Ember else OrbTone.Dusk, size = Size.orbSmall)
                                Text(step, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f).padding(top = Spacing.xs))
                            }
                        }
                    }
                }
                item {
                    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        SectionLabel("Da evitare")
                        formMistakes(ex.movementPattern).forEach { m ->
                            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.Top) {
                                Icon(PlateauIcons.Info, contentDescription = null, tint = PlateauTheme.extras.accentText, modifier = Modifier.size(Size.iconSmall).padding(top = Spacing.xxs))
                                Text(m, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                item {
                    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        SectionLabel("Muscoli coinvolti")
                        MuscleRow(detail.primaryMuscle, "Principale", 1f)
                        detail.secondaryMuscle?.let { MuscleRow(it, "Secondario", 0.5f) }
                    }
                }
                detail.lastSet?.let { last ->
                    item {
                        GlassCard {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                                    Text("Ultima serie", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${last.weight.it()} kg × ${last.reps}", style = NumberMedium, color = MaterialTheme.colorScheme.onSurface)
                                }
                                detail.e1rm?.let {
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                                        Text("e1RM stimato", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("${Math.round(it)} kg", style = NumberMedium, color = PlateauTheme.extras.progressText)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.padding(horizontal = Spacing.lg))
            PlateauButton(
                "Aggiungi alla scheda",
                icon = PlateauIcons.Plus,
                onClick = { showAdd = true },
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
            )
        }
    }
    if (showAdd && detail != null) {
        AddToPlanSheet(
            exerciseName = detail.exercise.name,
            plan = plan,
            onDismiss = { showAdd = false },
            onCreatePlan = { showAdd = false; onCreatePlan() },
            onAdd = { dayId, label, sets, min, max -> showAdd = false; onAdd(dayId, label, sets, min, max) },
        )
    }
}

@Composable
private fun MuscleRow(muscle: MuscleGroup, role: String, share: Float) {
    val (icon, tone) = muscleIcon(muscle.id)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        OrbIcon(icon, tone = tone, size = Size.orbSmall)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(muscle.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(role, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MiniBar(share)
    }
}

/** Pannello "Aggiungi alla scheda": giorno della scheda attiva + serie e ripetizioni. */
@Composable
private fun AddToPlanSheet(
    exerciseName: String,
    plan: PlanDetail?,
    onDismiss: () -> Unit,
    onCreatePlan: () -> Unit,
    onAdd: (dayId: String, dayLabel: String, sets: Int, repsMin: Int, repsMax: Int) -> Unit,
) {
    FilterSheet(title = "Aggiungi $exerciseName", onDismiss = onDismiss) {
        if (plan == null || plan.days.isEmpty()) {
            EmptyState("Nessuna scheda attiva", "Crea una scheda per aggiungere questo esercizio a un giorno.")
            PlateauButton("Crea una scheda", onClick = onCreatePlan, modifier = Modifier.fillMaxWidth())
            return@FilterSheet
        }
        var selected by rememberSaveable { mutableIntStateOf(0) }
        var sets by rememberSaveable { mutableIntStateOf(3) }
        var repsMin by rememberSaveable { mutableIntStateOf(8) }
        val repsMax = repsMin + 2
        SectionLabel("Giorno · ${plan.plan.name}")
        Column(Modifier.fillMaxWidth().glass(MaterialTheme.shapes.medium).padding(horizontal = Spacing.lg)) {
            plan.days.forEachIndexed { i, d ->
                if (i > 0) HorizontalDivider(thickness = Size.hairline, color = PlateauTheme.extras.glassChip)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = Size.setRowMin)
                        .clickable(role = Role.RadioButton) { selected = i },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    RadioDot(selected == i)
                    Column(Modifier.weight(1f).padding(vertical = Spacing.sm)) {
                        Text(d.day.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            listOfNotNull(weekdayName(d.day.weekday), if (d.exercises.size == 1) "1 esercizio" else "${d.exercises.size} esercizi").joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ValueStepper(sets.toDouble(), "$sets", "serie", { if (sets > 1) sets-- }, { sets++ }, "Una serie in meno", "Una serie in più", Modifier.weight(1f), canMinus = sets > 1)
            ValueStepper(repsMin.toDouble(), "$repsMin–$repsMax", "reps", { if (repsMin > 1) repsMin-- }, { repsMin++ }, "Meno ripetizioni", "Più ripetizioni", Modifier.weight(1f), canMinus = repsMin > 1)
        }
        val day = plan.days[selected.coerceIn(0, plan.days.lastIndex)]
        PlateauButton("Aggiungi a ${day.day.label}", onClick = { onAdd(day.day.id, day.day.label, sets, repsMin, repsMax) }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun RadioDot(selected: Boolean) {
    Box(
        Modifier
            .size(Size.check)
            .clip(CircleShape)
            .then(if (selected) Modifier.orb() else Modifier.border(Size.hairline * 2, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(PlateauIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(Size.iconSmall))
    }
}

private fun equipmentLabel(e: String) = when (e) {
    "barbell" -> "Bilanciere"; "dumbbell" -> "Manubri"; "machine" -> "Macchina"; "cable" -> "Cavi"
    "bodyweight" -> "Corpo libero"; "band" -> "Elastico"; else -> e.replaceFirstChar { it.uppercase() }
}
private fun difficultyLabel(d: Int) = when (d) { 1 -> "Principiante"; 2 -> "Intermedio"; else -> "Avanzato" }

/** Passi di esecuzione: l'istruzione del catalogo più i punti chiave dello schema motorio. */
internal fun formSteps(ex: Exercise): List<String> {
    val cues = when (ex.movementPattern) {
        "push" -> listOf("Scapole addotte e depresse, petto alto prima di spingere.", "Scendi in 2–3 secondi fino al punto più basso controllato.", "Spingi espirando e blocca senza perdere la posizione delle spalle.")
        "pull" -> listOf("Parti con le scapole: abbassale e avvicinale prima di piegare i gomiti.", "Porta i gomiti verso i fianchi, busto fermo.", "Torna in allungamento completo in 2 secondi.")
        "hinge" -> listOf("Schiena neutra e addome contratto, peso su talloni e metà piede.", "Spingi i fianchi indietro tenendo il carico vicino alle gambe.", "Risali stendendo le anche, senza iperestendere la schiena.")
        "squat" -> listOf("Piedi alla larghezza delle spalle, punte leggermente aperte.", "Scendi con le ginocchia in linea con le punte, busto stabile.", "Risali spingendo il pavimento con tutto il piede.")
        "lunge" -> listOf("Passo lungo abbastanza da tenere il ginocchio sopra la caviglia.", "Scendi verticale fino a sfiorare il pavimento con il ginocchio dietro.", "Risali spingendo con il tallone della gamba avanti.")
        "carry" -> listOf("Afferra il carico e stai dritto, spalle basse.", "Cammina a passi corti senza inclinarti di lato.", "Respira in modo regolare tenendo l'addome contratto.")
        "rotation" -> listOf("Bacino stabile, la rotazione parte dal busto.", "Muoviti lento e controllato in entrambe le direzioni.", "Fermati quando senti tirare la zona lombare.")
        else -> listOf("Addome contratto e bacino in posizione neutra.", "Respira senza perdere la tensione.", "Mantieni la posizione per il tempo stabilito.")
    }
    return listOf(ex.instructions.trim().removeSuffix(".") + ".") + cues
}

internal fun formMistakes(pattern: String): List<String> = when (pattern) {
    "push" -> listOf("Gomiti a 90° dal busto: stressano la spalla, tienili a 45–60°.", "Rimbalzare il carico sul petto.")
    "pull" -> listOf("Tirare con le braccia e lo slancio invece che con la schiena.", "Accorciare il movimento in basso.")
    "hinge" -> listOf("Arrotondare la schiena per raggiungere il pavimento.", "Allontanare il carico dalle gambe.")
    "squat" -> listOf("Ginocchia che cedono verso l'interno.", "Talloni che si staccano da terra.")
    "lunge" -> listOf("Ginocchio avanti che supera di molto la punta.", "Busto che crolla in avanti.")
    else -> listOf("Trattenere il respiro a lungo.", "Perdere la posizione per finire la serie.")
}

private val PreviewDetail = ExerciseDetail(
    exercise = Exercise("ex_panca_piana", "Panca piana", "[]", "chest", "triceps", "push", "barbell", 2, true, "Sdraiato su panca, bilanciere al petto, spingi verso l'alto", "catalog"),
    primaryMuscle = MuscleGroup("chest", "Petto", "Chest"),
    secondaryMuscle = MuscleGroup("triceps", "Tricipiti", "Triceps"),
    lastSet = com.plateau.app.domain.model.SetLogSummary(80.0, 8, 0L),
    e1rm = 101.3,
    volumeTrend = null,
)

@Preview(name = "Esercizio · chiaro", widthDp = 380, heightDp = 1100)
@Composable
private fun ExerciseLightPreview() = PlateauTheme(darkTheme = false) {
    ExerciseDetailContent(PreviewDetail, null, remember { SnackbarHostState() }, {}, {}, { _, _, _, _, _ -> })
}

@Preview(name = "Esercizio · scuro", widthDp = 380, heightDp = 1100)
@Composable
private fun ExerciseDarkPreview() = PlateauTheme(darkTheme = true) {
    ExerciseDetailContent(PreviewDetail, null, remember { SnackbarHostState() }, {}, {}, { _, _, _, _, _ -> })
}
