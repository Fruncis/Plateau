package com.plateau.app.ui.photo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import com.plateau.app.ui.components.GlowMood
import com.plateau.app.ui.components.TabBarScrim
import com.plateau.app.ui.components.orb
import coil.compose.AsyncImage
import com.plateau.app.data.local.entity.BodyPhoto
import com.plateau.app.data.repository.PhotoReport
import com.plateau.app.domain.body.BodyAnalysisResult
import com.plateau.app.domain.body.BodyComparison
import com.plateau.app.domain.body.BodyComposition
import com.plateau.app.domain.body.BodyProfile
import com.plateau.app.domain.body.BodyRegion
import com.plateau.app.domain.body.CaptureCheck
import com.plateau.app.domain.body.CaptureConditions
import com.plateau.app.domain.body.CapturePose
import com.plateau.app.domain.body.CheckStatus
import com.plateau.app.domain.body.ComparisonResult
import com.plateau.app.domain.body.Composition
import com.plateau.app.domain.body.Estimate
import com.plateau.app.domain.body.Measurements
import com.plateau.app.domain.body.Proportions
import com.plateau.app.domain.body.RegionEstimate
import com.plateau.app.domain.body.Symmetry
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.EmptyState
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.MiniBar
import com.plateau.app.ui.components.OrbIcon
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.PlateauSecondaryButton
import com.plateau.app.ui.components.ReliabilityLabel
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.SegmentedPill
import com.plateau.app.ui.components.glass
import com.plateau.app.ui.components.it
import com.plateau.app.ui.components.it2
import com.plateau.app.ui.components.muscleIcon
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.NumberLarge
import com.plateau.app.ui.theme.NumberMedium
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class KcalUi(val bmr: Int, val tdee: Int, val target: Int, val protein: Int, val carbs: Int, val fat: Int)

private val Goals = listOf("Bulk", "Cut", "Mantenimento")
private val Poses = listOf(CapturePose.FRONT, CapturePose.SIDE, CapturePose.BACK)
private val PoseLabels = listOf("Fronte", "Lato", "Schiena")

/** Nome e muscolo rappresentativo (per l'icona) di ogni regione del report; di schiena petto e addome sono dorsali e zona lombare. */
private fun BodyRegion.label(pose: CapturePose): Pair<String, String> = when (this) {
    BodyRegion.SHOULDERS -> "Spalle" to "shoulders"
    BodyRegion.CHEST -> if (pose == CapturePose.BACK) "Dorsali" to "back" else "Petto" to "chest"
    BodyRegion.ARMS -> "Braccia" to "biceps"
    BodyRegion.ABS -> if (pose == CapturePose.BACK) "Zona lombare" to "lower_back" else "Addome" to "abs"
    BodyRegion.LEGS -> "Gambe" to "quads"
}

// TODO: sostituire con il calcolo dal trend del peso (fuori dal flusso foto)
private val SampleKcal = listOf(
    KcalUi(1750, 2625, 2900, 144, 280, 72),
    KcalUi(1750, 2625, 2200, 160, 200, 60),
    KcalUi(1750, 2625, 2625, 144, 260, 70),
)

@Suppress("UNUSED_PARAMETER") // onOpenDiscover: resta collegato in MainActivity per i suggerimenti di esercizi
@Composable
fun PhotoScreen(viewModel: PhotoViewModel, onOpenDiscover: () -> Unit, onTakePhoto: (CapturePose) -> Unit) {
    val state by viewModel.state.collectAsState()
    var showProfile by rememberSaveable { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    if (showProfile) {
        ProfileSheet(
            profile = state.profile,
            currentYear = Calendar.getInstance().get(Calendar.YEAR),
            saveError = saveError,
            onSave = { h, w, y, male ->
                saveError = null
                viewModel.saveProfile(h, w, y, male) { ok ->
                    if (ok) showProfile = false else saveError = "Non sono riuscito a salvare. Riprova."
                }
            },
            onDismiss = { showProfile = false; saveError = null },
        )
    }
    PhotoContent(
        state = state,
        kcalByGoal = SampleKcal,
        onSelectPose = viewModel::selectPose,
        onTakePhoto = { onTakePhoto(state.selectedPose) },
        onEditProfile = { saveError = null; showProfile = true },
        onDeletePhoto = viewModel::deletePhoto,
    )
}

@Composable
private fun PhotoContent(
    state: PhotoUiState,
    kcalByGoal: List<KcalUi>,
    onSelectPose: (CapturePose) -> Unit,
    onTakePhoto: () -> Unit,
    onEditProfile: () -> Unit,
    onDeletePhoto: (String) -> Unit,
) {
    var goal by rememberSaveable { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<BodyPhoto?>(null) }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val latest = state.latest?.result

    GlowBackdrop(mood = GlowMood.Studio) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.lg, end = Spacing.lg, top = top + Spacing.sm,
                bottom = Size.tabBarHeight + Size.buttonHeight + Spacing.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item { ScreenHeader(title = "Come stai cambiando") }
            item {
                SegmentedPill(PoseLabels, Poses.indexOf(state.selectedPose), onSelect = { onSelectPose(Poses[it]) })
            }
            if (!state.loading) {
                if (state.history.isEmpty()) {
                    item {
                        EmptyState(
                            "Nessuna foto ancora",
                            "Scatta la prima foto guidata: servirà da riferimento per i prossimi controlli.",
                            Modifier.padding(vertical = Spacing.lg),
                        )
                    }
                } else {
                    item { ComparisonCard(state, onDelete = { pendingDelete = it }) }
                }
                if (latest != null) {
                    item { RegionsSection(latest, state.comparison) }
                    if (latest.symmetry != null || latest.proportions != null) item { SymmetrySection(latest) }
                }
                if (state.history.isNotEmpty()) {
                    item { CompositionSection(state.composition, hasProfile = state.profile != null, onEditProfile = onEditProfile) }
                }
                if (latest != null && latest.checks.isNotEmpty()) item { ChecksSection(latest.checks) }
            }
            item { SectionLabel("Calorie per obiettivo", Modifier.padding(top = Spacing.sm)) }
            item { SegmentedPill(Goals, goal, onSelect = { goal = it }) }
            item { KcalCard(kcalByGoal[goal]) }
            item {
                Note("Le percentuali di affidabilità stimano la qualità della misura (luce, posa, inquadratura, metodo). Non sono un'accuratezza clinica.")
            }
        }
        // Velo dietro il bottone fisso: la card kcal sfuma sotto il bottone invece di esserne tagliata
        TabBarScrim(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(Size.tabBarHeight + Size.buttonHeight + Spacing.xxl),
        )
        PlateauButton(
            text = "Scatta foto guidata",
            icon = PlateauIcons.Camera,
            onClick = onTakePhoto,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = Spacing.lg, end = Spacing.lg, bottom = Size.tabBarHeight + Spacing.xs),
        )
    }

    pendingDelete?.let { photo ->
        FilterSheet(title = "Eliminare la foto del ${longDate(photo.date)}?", onDismiss = { pendingDelete = null }) {
            Text(
                "La foto e la sua analisi vengono cancellate dal telefono. Non si può annullare.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                PlateauSecondaryButton("Annulla", onClick = { pendingDelete = null }, modifier = Modifier.weight(1f))
                PlateauSecondaryButton(
                    "Elimina foto",
                    icon = PlateauIcons.Trash,
                    onClick = { onDeletePhoto(photo.id); pendingDelete = null },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

// --- Confronto e storico ---

@Composable
private fun ComparisonCard(state: PhotoUiState, onDelete: (BodyPhoto) -> Unit) {
    val extras = PlateauTheme.extras
    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        val before = state.previous?.photo
        val after = state.latest?.photo
        // Protagonista di Foto: prima e dopo sovrapposti, la maniglia scopre l'uno o l'altro
        if (before != null && after != null) CompareSlider(before, after)
        else (after ?: before)?.let { PhotoFrame(it, Modifier.fillMaxWidth()) }
        val comparison = state.comparison
        when {
            comparison != null -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Condizioni simili al ${(comparison.conditionMatch * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ReliabilityLabel(comparison.reliability)
                }
                comparison.warnings.forEach { w ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.Top) {
                        Icon(PlateauIcons.Info, contentDescription = null, tint = extras.accentText, modifier = Modifier.size(Size.iconSmall))
                        Text(w, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            state.latest != null -> Text(
                "Alla prossima foto con la stessa posa vedrai il confronto.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> Text(
                "Analisi non riuscita per queste foto: riprova con più luce e il corpo intero nell'inquadratura.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider(thickness = Size.hairline, color = extras.glassChip)
        SectionLabel("Tutte le foto")
        Column {
            state.history.forEach { HistoryRow(it, onDelete) }
        }
    }
}

/**
 * Confronto prima/dopo: le due foto stanno una sopra l'altra; la maniglia orb si trascina o si tocca in un punto,
 * e la foto "dopo" si scopre da destra. Parte a metà. Nessuna animazione propria: segue il dito.
 */
@Composable
private fun CompareSlider(before: BodyPhoto, after: BodyPhoto, modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.small
    val beforeLabel = shortDate(before.date)
    val afterLabel = shortDate(after.date)
    var split by rememberSaveable { mutableFloatStateOf(0.5f) }
    val outline = MaterialTheme.colorScheme.outline
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(Size.compareHeight)
            .clip(shape)
            .border(Size.hairline, outline, shape)
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ -> split = (change.position.x / size.width).coerceIn(0.05f, 0.95f) }
            }
            .pointerInput(Unit) { detectTapGestures { o -> split = (o.x / size.width).coerceIn(0.05f, 0.95f) } }
            .semantics {
                contentDescription = "Confronto tra $beforeLabel e $afterLabel"
                stateDescription = "${(split * 100).roundToInt()}% $beforeLabel"
                setProgress { v -> split = v.coerceIn(0.05f, 0.95f); true }
            },
    ) {
        val w = maxWidth
        // Prima: tutta la cornice
        PhotoLayer(before, beforeLabel, Alignment.BottomStart, MaterialTheme.colorScheme.onSurfaceVariant)
        // Dopo: solo a destra della maniglia
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent { clipRect(left = size.width * split) { this@drawWithContent.drawContent() } }
                .background(MaterialTheme.colorScheme.surface),
        ) { PhotoLayer(after, afterLabel, Alignment.BottomEnd, MaterialTheme.colorScheme.onSurface) }
        // Linea e maniglia
        Box(Modifier.fillMaxHeight().width(Size.hairline * 2).offset(x = w * split - Size.hairline).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)))
        // La maniglia sta sul bordo basso, tra le due date: al centro coprirebbe il corpo che si sta confrontando
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .offset(x = w * split - Size.compareHandle / 2, y = -Spacing.xs)
                .size(Size.compareHandle)
                .orb(),
            contentAlignment = Alignment.Center,
        ) {
            Row {
                Icon(PlateauIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(Size.iconSmall).graphicsLayer { rotationZ = 180f })
                Icon(PlateauIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(Size.iconSmall))
            }
        }
    }
}

/** Uno strato del confronto: la foto (o la sagoma se il file manca) e la data nell'angolo. */
@Composable
private fun PhotoLayer(photo: BodyPhoto, label: String, labelAlignment: Alignment, tint: Color) {
    val exists = remember(photo.filePath) { File(photo.filePath).exists() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (exists) {
            AsyncImage(model = File(photo.filePath), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(PlateauIcons.BodyOutline, contentDescription = null, tint = tint, modifier = Modifier.size(Size.bodyOutlineWidth, Size.bodyOutlineHeight))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .align(labelAlignment)
                .padding(Spacing.sm)
                .glass(MaterialTheme.shapes.extraSmall)
                .padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
        )
    }
}

@Composable
private fun PhotoFrame(photo: BodyPhoto, modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.small
    val label = shortDate(photo.date)
    val exists = remember(photo.filePath) { File(photo.filePath).exists() }
    Box(
        modifier
            .height(Size.photoFrame)
            .clip(shape)
            .border(Size.hairline, MaterialTheme.colorScheme.outline, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (exists) {
            AsyncImage(
                model = File(photo.filePath),
                contentDescription = "Foto del $label",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                PlateauIcons.BodyOutline,
                contentDescription = "Foto del $label",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Size.bodyOutlineWidth, Size.bodyOutlineHeight),
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(Spacing.sm)
                .glass(MaterialTheme.shapes.extraSmall)
                .padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
        )
    }
}

@Composable
private fun HistoryRow(report: PhotoReport, onDelete: (BodyPhoto) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Size.setRowMin),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(longDate(report.photo.date), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            val result = report.result
            if (result != null) ReliabilityLabel(result.overallReliability)
            else Text("Analisi non riuscita", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        CircleIconButton(
            PlateauIcons.Trash,
            contentDescription = "Elimina la foto del ${longDate(report.photo.date)}",
            onClick = { onDelete(report.photo) },
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// --- Sviluppo e definizione ---

@Composable
private fun RegionsSection(result: BodyAnalysisResult, comparison: ComparisonResult?) {
    val extras = PlateauTheme.extras
    val deltas = comparison?.regions?.associateBy { it.region }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SectionLabel("Sviluppo e definizione")
        GlassCard(contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.xs), verticalArrangement = Arrangement.Top) {
            result.regions.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(thickness = Size.hairline, color = extras.glassChip)
                val d = deltas?.get(r.region)
                RegionRow(r, result.pose, d?.developmentDelta, d?.definitionDelta)
            }
            HorizontalDivider(thickness = Size.hairline, color = extras.glassChip)
            Row(
                Modifier.fillMaxWidth().heightIn(min = Size.setRowMin),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Text(
                    "Separazione muscolare: ${result.separationGrade}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                ReliabilityLabel(result.separation.reliability)
            }
        }
    }
}

@Composable
private fun RegionRow(r: RegionEstimate, pose: CapturePose, developmentDelta: Double?, definitionDelta: Double?) {
    val (name, muscleId) = r.region.label(pose)
    val (icon, tone) = muscleIcon(muscleId)
    Row(
        Modifier.fillMaxWidth().padding(vertical = Spacing.md),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        OrbIcon(icon, tone = tone, size = Size.orbSmall)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                // una sola affidabilità per regione: la più bassa tra sviluppo (se misurato) e definizione
                ReliabilityLabel(minOf(r.development?.reliability ?: r.definition.reliability, r.definition.reliability))
            }
            ScoreLine("Sviluppo", r.development?.value, developmentDelta)
            ScoreLine("Definizione", r.definition.value, definitionDelta)
        }
    }
}

/** [value] null = non misurato: niente numero né barra, solo la scritta. */
@Composable
private fun ScoreLine(label: String, value: Double?, delta: Double?) {
    val extras = PlateauTheme.extras
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        if (value == null) {
            Text("non misurato", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Row
        }
        if (delta != null) {
            val d = delta.roundToInt()
            Text(
                signed(d),
                style = MaterialTheme.typography.labelMedium,
                color = if (d > 0) extras.progressText else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(value.roundToInt().toString(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        // Verde quando il valore è già alto, come le zone che hanno raggiunto il target
        MiniBar(fraction = (value / 100).toFloat(), reached = value >= 75.0)
    }
}

// --- Simmetria e proporzioni ---

@Composable
private fun SymmetrySection(result: BodyAnalysisResult) {
    val extras = PlateauTheme.extras
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SectionLabel("Simmetria e proporzioni")
        GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            result.symmetry?.let { s ->
                ValueRow("Simmetria complessiva", "${s.overall.value.roundToInt()}%", s.overall.reliability, large = true)
                s.items.forEach { (name, v) -> ValueRow(name, "${v.roundToInt()}%") }
                if (s.items.isNotEmpty()) {
                    Text(
                        "Affidabilità ${s.overall.reliability}% per tutte le voci",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (result.symmetry != null && result.proportions != null) HorizontalDivider(thickness = Size.hairline, color = extras.glassChip)
            result.proportions?.let { p ->
                ValueRow("Spalle/vita", p.shoulderToWaist.value.it2(), p.shoulderToWaist.reliability, note = "riferimento estetico ~1,6")
                ValueRow("Petto/vita", p.chestToWaist.value.it2(), p.chestToWaist.reliability)
                ValueRow("Vita/anche", p.waistToHip.value.it2(), p.waistToHip.reliability)
                ValueRow("Parte alta/parte bassa", p.upperToLower.value.it2(), p.upperToLower.reliability)
            }
        }
    }
}

@Composable
private fun ValueRow(label: String, value: String, reliability: Int? = null, note: String? = null, large: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(
                label,
                style = if (large || reliability != null) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
                color = if (large || reliability != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (reliability != null) ReliabilityLabel(reliability)
        }
        Text(value, style = if (large) NumberMedium else MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

// --- Grasso corporeo e FFMI ---

@Composable
private fun CompositionSection(composition: Composition?, hasProfile: Boolean, onEditProfile: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SectionLabel("Grasso corporeo e FFMI")
        GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            when {
                !hasProfile -> {
                    Text(
                        "Inserisci altezza e peso per una stima più precisa.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    PlateauSecondaryButton("Inserisci altezza e peso", icon = PlateauIcons.User, onClick = onEditProfile)
                }
                composition == null -> Text(
                    "Scatta una foto di fronte per stimare grasso corporeo e FFMI.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                else -> {
                    val bf = composition.bodyFatPercent
                    RangeRow("Grasso corporeo", "${range(bf) { it.roundToInt().toString() }}%", "valore centrale ${bf.value.roundToInt()}%", bf.reliability)
                    RangeRow("FFMI", range(composition.ffmi) { it.it() }, "valore centrale ${composition.ffmi.value.it()}", composition.ffmi.reliability)
                    RangeRow(
                        "FFMI normalizzato",
                        range(composition.normalizedFfmi) { it.it() },
                        "valore centrale ${composition.normalizedFfmi.value.it()}",
                        composition.normalizedFfmi.reliability,
                    )
                    Text("Metodo: ${composition.method}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Note("Indicazione orientativa, non un valore clinico.")
                }
            }
            if (hasProfile) PlateauSecondaryButton("Modifica i tuoi dati", icon = PlateauIcons.User, onClick = onEditProfile)
        }
    }
}

@Composable
private fun RangeRow(label: String, interval: String, center: String, reliability: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            ReliabilityLabel(reliability)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(interval, style = NumberMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(center, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Intervallo "basso–alto" di una stima; se manca l'intervallo, il solo valore. */
private fun range(e: Estimate, format: (Double) -> String): String {
    val low = e.low
    val high = e.high
    return if (low != null && high != null) "${format(low)}–${format(high)}" else format(e.value)
}

// --- Condizioni dello scatto, kcal, note ---

@Composable
private fun ChecksSection(checks: List<CaptureCheck>) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SectionLabel("Condizioni dello scatto")
        GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            checks.forEach { CaptureCheckRow(it) }
        }
    }
}

@Composable
private fun KcalCard(kcal: KcalUi) {
    var showMacros by rememberSaveable { mutableStateOf(false) }
    GlassCard(
        onClick = { showMacros = !showMacros },
        onClickLabel = if (showMacros) "Nascondi macro" else "Mostra macro",
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Row(Modifier.fillMaxWidth()) {
            KcalValue("BMR", kcal.bmr, Modifier.weight(1f))
            KcalValue("TDEE", kcal.tdee, Modifier.weight(1f))
            KcalValue("Target", kcal.target, Modifier.weight(1f), highlight = true)
        }
        AnimatedVisibility(
            visible = showMacros,
            enter = expandVertically(Motion.enter()) + fadeIn(Motion.enter()),
            exit = shrinkVertically(Motion.exit()) + fadeOut(Motion.exit()),
        ) {
            Row(Modifier.fillMaxWidth()) {
                KcalValue("Proteine", kcal.protein, Modifier.weight(1f), unit = "g")
                KcalValue("Carboidrati", kcal.carbs, Modifier.weight(1f), unit = "g")
                KcalValue("Grassi", kcal.fat, Modifier.weight(1f), unit = "g")
            }
        }
        Note("Stima dal trend del peso a 7 giorni, non è un consiglio medico. Tocca per vedere le macro.")
    }
}

@Composable
private fun Note(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.Top) {
        Icon(PlateauIcons.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(Size.iconSmall))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun KcalValue(label: String, value: Int, modifier: Modifier = Modifier, highlight: Boolean = false, unit: String = "kcal") {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value.it(),
            style = if (highlight) NumberLarge else NumberMedium,
            color = if (highlight) PlateauTheme.extras.accentText else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(unit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun signed(n: Int): String = when {
    n > 0 -> "+$n"
    n < 0 -> "−${-n}"
    else -> "0"
}

private fun shortDate(epochMs: Long): String = SimpleDateFormat("d MMM", Locale.ITALIAN).format(Date(epochMs))
private fun longDate(epochMs: Long): String = SimpleDateFormat("d MMMM yyyy", Locale.ITALIAN).format(Date(epochMs))

// --- Preview: stato costruito a mano, nessun file reale (le cornici mostrano la sagoma) ---

private fun sampleResult(shift: Double, hour: Int, pose: CapturePose = CapturePose.FRONT, legsMeasured: Boolean = true): BodyAnalysisResult {
    fun e(v: Double, r: Int) = Estimate(v + shift, r)
    return BodyAnalysisResult(
        pose = pose,
        regions = listOf(
            RegionEstimate(BodyRegion.SHOULDERS, e(68.0, 78), e(55.0, 64)),
            RegionEstimate(BodyRegion.CHEST, e(61.0, 74), e(48.0, 58)),
            RegionEstimate(BodyRegion.ARMS, e(57.0, 66), e(52.0, 52)),
            RegionEstimate(BodyRegion.ABS, e(42.0, 61), e(38.0, 41)),
            RegionEstimate(BodyRegion.LEGS, e(64.0, 72).takeIf { legsMeasured }, e(45.0, 55)),
        ),
        separation = Estimate(52.0, 49),
        separationGrade = "Media",
        proportions = Proportions(
            shoulderToWaist = Estimate(1.48 + shift / 100, 76),
            chestToWaist = Estimate(1.31, 71),
            waistToHip = Estimate(0.86, 68),
            upperToLower = Estimate(1.04, 44),
        ),
        symmetry = Symmetry(
            Estimate(93.0, 72),
            // cosce non misurate: la voce non c'è, come nell'analisi vera
            listOfNotNull("Spalle" to 96.0, "Braccia" to 91.0, ("Cosce" to 94.0).takeIf { legsMeasured }, "Altezza spalle" to 97.0).toMap(),
        ),
        measurements = Measurements(1800.0, 460.0, 400.0, 310.0, 340.0, listOf(95.0, 93.0), listOf(170.0, 168.0), listOf(110.0, 108.0)),
        conditions = CaptureConditions(0.52, 0.91, 0.14, 0.82, 0.95, true, listOf(2.0, 1.0), hour, 0.78),
        checks = listOf(
            CaptureCheck("light", "Luce frontale e uniforme", CheckStatus.OK, "Equilibrio tra i due lati 91%"),
            CaptureCheck("shadows", "Niente ombre dure", CheckStatus.WARN, "Bordi duri sul 14% del corpo"),
            CaptureCheck("framing", "Corpo intero nell'inquadratura", CheckStatus.OK, "Testa e piedi visibili"),
            CaptureCheck("time", "Stesso orario dell'ultima foto", CheckStatus.WARN, "3 ore di differenza"),
        ),
        overallReliability = 63,
    )
}

private const val SampleNow = 1_795_000_000_000L // novembre 2026
private const val Day = 24L * 60 * 60 * 1000

private fun samplePhoto(id: String, date: Long, pose: CapturePose = CapturePose.FRONT) =
    BodyPhoto(id, date, pose.name.lowercase(), "/anteprima/$id.jpg", 0.78, "BULK")

/** [pose] BACK mostra le etichette di schiena; di fronte l'ultima foto ha le cosce non misurate. */
private fun sampleState(withProfile: Boolean, pose: CapturePose = CapturePose.FRONT): PhotoUiState {
    val current = sampleResult(3.0, 12, pose, legsMeasured = pose != CapturePose.FRONT)
    val previous = sampleResult(0.0, 9, pose)
    val latest = PhotoReport(samplePhoto("b", SampleNow, pose), current)
    val prev = PhotoReport(samplePhoto("a", SampleNow - 14 * Day, pose), previous)
    val failed = PhotoReport(samplePhoto("c", SampleNow - 30 * Day, pose), null)
    val profile = BodyProfile(180.0, 80.0, 1995, true).takeIf { withProfile }
    return PhotoUiState(
        loading = false,
        selectedPose = pose,
        latest = latest,
        previous = prev,
        comparison = BodyComparison.compare(current, previous),
        composition = profile?.let { BodyComposition.estimate(current.measurements, it, current.conditions.quality, 140.0, 2026) },
        profile = profile,
        history = listOf(latest, prev, failed),
    )
}

@Preview(name = "Foto · scuro", widthDp = 380, heightDp = 3000)
@Composable
private fun PhotoDarkPreview() = PlateauTheme(darkTheme = true) { PhotoContent(sampleState(true), SampleKcal, {}, {}, {}, {}) }

@Preview(name = "Foto · chiaro", widthDp = 380, heightDp = 3000)
@Composable
private fun PhotoLightPreview() = PlateauTheme(darkTheme = false) { PhotoContent(sampleState(false), SampleKcal, {}, {}, {}, {}) }

@Preview(name = "Foto schiena · scuro", widthDp = 380, heightDp = 3000)
@Composable
private fun PhotoBackDarkPreview() = PlateauTheme(darkTheme = true) { PhotoContent(sampleState(true, CapturePose.BACK), SampleKcal, {}, {}, {}, {}) }

@Preview(name = "Foto vuota · scuro", widthDp = 380, heightDp = 1100)
@Composable
private fun PhotoEmptyDarkPreview() = PlateauTheme(darkTheme = true) { PhotoContent(PhotoUiState(loading = false), SampleKcal, {}, {}, {}, {}) }

@Preview(name = "Foto vuota · chiaro", widthDp = 380, heightDp = 1100)
@Composable
private fun PhotoEmptyLightPreview() = PlateauTheme(darkTheme = false) { PhotoContent(PhotoUiState(loading = false), SampleKcal, {}, {}, {}, {}) }
