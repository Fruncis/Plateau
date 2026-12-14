package com.plateau.app.ui.photo

import com.plateau.app.ui.components.LocalWorkoutBarInset
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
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
import com.plateau.app.domain.body.Composition
import com.plateau.app.domain.body.Estimate
import com.plateau.app.domain.body.Measurements
import com.plateau.app.domain.body.Proportions
import com.plateau.app.domain.body.RegionEstimate
import com.plateau.app.domain.body.Symmetry
import com.plateau.app.domain.model.GoalType
import com.plateau.app.domain.model.KcalTarget
import com.plateau.app.domain.service.KcalAdvice
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.EmptyState
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.GlowMood
import com.plateau.app.ui.components.GoalToggle
import com.plateau.app.ui.components.MiniBar
import com.plateau.app.ui.components.OrbIcon
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.PlateauSecondaryButton
import com.plateau.app.ui.components.ReliabilityDot
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.SegmentedPill
import com.plateau.app.ui.components.TabBarScrim
import com.plateau.app.ui.photo.gallery.deleteQuestion
import com.plateau.app.ui.photo.components.blockMessage
import com.plateau.app.ui.components.glass
import com.plateau.app.ui.components.it
import com.plateau.app.ui.components.it2
import com.plateau.app.ui.components.muscleIcon
import com.plateau.app.ui.components.orb
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.NumberLarge
import com.plateau.app.ui.theme.NumberMedium
import com.plateau.app.ui.theme.NumberSmall
import com.plateau.app.ui.theme.PillShape
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/*
 * Report foto compatto: in alto il confronto prima/dopo con le date, poi tre numeri di riepilogo, poi una scheda alla
 * volta (Muscoli, Proporzioni, Corpo). Ogni valore porta la sua affidabilità come pallino con il numero; la spiegazione
 * sta una volta sola nella "i". Toccando una regione sale il dettaglio.
 */

private val Poses = listOf(CapturePose.FRONT, CapturePose.SIDE, CapturePose.BACK)
private val PoseLabels = listOf("Fronte", "Lato", "Schiena")
private val Tabs = listOf("Muscoli", "Proporzioni", "Corpo")

/** Nome e muscolo rappresentativo (per l'icona) di ogni regione del report; di schiena petto e addome sono dorsali e zona lombare. */
private fun BodyRegion.label(pose: CapturePose): Pair<String, String> = when (this) {
    BodyRegion.SHOULDERS -> "Spalle" to "shoulders"
    BodyRegion.CHEST -> if (pose == CapturePose.BACK) "Dorsali" to "back" else "Petto" to "chest"
    BodyRegion.ARMS -> "Braccia" to "biceps"
    BodyRegion.ABS -> if (pose == CapturePose.BACK) "Zona lombare" to "lower_back" else "Addome" to "abs"
    BodyRegion.LEGS -> "Gambe" to "quads"
}

/** Azioni del report. */
internal data class PhotoActions(
    val onSelectPose: (CapturePose) -> Unit = {},
    val onTakePhoto: () -> Unit = {},
    val onEditProfile: () -> Unit = {},
    val onDeletePhoto: (String) -> Unit = {},
    val onCompareWith: (String) -> Unit = {},
    val onGoal: (GoalType) -> Unit = {},
    val onTrainMuscle: (String) -> Unit = {},
    val onOpenGallery: () -> Unit = {},
    val onReplacePhoto: (String) -> Unit = {},
)

@Composable
fun PhotoScreen(
    viewModel: PhotoViewModel,
    onOpenDiscover: (muscleId: String) -> Unit,
    onTakePhoto: (CapturePose) -> Unit,
    onOpenGallery: () -> Unit = {},
    onReplacePhoto: (photoId: String) -> Unit = {},
) {
    val state by viewModel.state.collectAsState()
    val goal by viewModel.goal.collectAsState()
    val kcal by viewModel.kcal.collectAsState()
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
        goal = goal,
        kcal = kcal,
        actions = PhotoActions(
            onSelectPose = viewModel::selectPose,
            onTakePhoto = { onTakePhoto(state.selectedPose) },
            onEditProfile = { saveError = null; showProfile = true },
            onDeletePhoto = viewModel::deletePhoto,
            onCompareWith = viewModel::compareWith,
            onGoal = viewModel::selectGoal,
            onTrainMuscle = onOpenDiscover,
            onOpenGallery = onOpenGallery,
            onReplacePhoto = onReplacePhoto,
        ),
    )
}

@Composable
internal fun PhotoContent(state: PhotoUiState, goal: GoalType, kcal: KcalAdvice?, actions: PhotoActions, initialTab: Int = 0) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    var pendingDelete by remember { mutableStateOf<BodyPhoto?>(null) }
    var openRegion by rememberSaveable { mutableStateOf<String?>(null) }
    var showChecks by rememberSaveable { mutableStateOf(false) }
    var showInfo by rememberSaveable { mutableStateOf(false) }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val latest = state.latest?.result

    GlowBackdrop(mood = GlowMood.Studio) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.lg, top = top + Spacing.sm, bottom = Size.tabBarHeight + LocalWorkoutBarInset.current + Size.buttonHeight + Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item {
                ScreenHeader(title = "Come stai cambiando") {
                    CircleIconButton(PlateauIcons.Gallery, contentDescription = "Tutte le foto", onClick = actions.onOpenGallery)
                    CircleIconButton(PlateauIcons.Info, contentDescription = "Come leggere il report", onClick = { showInfo = true })
                }
            }
            item { SegmentedPill(PoseLabels, Poses.indexOf(state.selectedPose), onSelect = { actions.onSelectPose(Poses[it]) }) }
            if (state.loading) return@LazyColumn
            if (state.history.isEmpty()) {
                item { EmptyState("Nessuna foto ancora", "Scatta la prima foto guidata: servirà da riferimento per i prossimi controlli.", Modifier.padding(vertical = Spacing.lg)) }
            } else {
                item { CompareCard(state, onCompareWith = actions.onCompareWith, onLongPress = { pendingDelete = it }, onShowChecks = { showChecks = true }) }
                // l'ultima foto della posa: si sostituisce o si elimina da qui
                item {
                    val newest = state.history.first().photo
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        PlateauSecondaryButton("Sostituisci", icon = PlateauIcons.Swap, onClick = { actions.onReplacePhoto(newest.id) }, modifier = Modifier.weight(1f))
                        PlateauSecondaryButton("Elimina", icon = PlateauIcons.Trash, onClick = { pendingDelete = newest }, modifier = Modifier.weight(1f))
                    }
                }
            }
            if (latest != null) {
                item { SummaryRow(latest, state) }
                item { SegmentedPill(Tabs, tab, onSelect = { tab = it }) }
                when (tab) {
                    0 -> item { RegionGrid(latest, state, onOpen = { openRegion = it.name }) }
                    1 -> item { ProportionsCard(latest) }
                    else -> item { BodyCard(state, goal, kcal, actions) }
                }
            } else if (state.history.isNotEmpty()) {
                // senza un'analisi riuscita restano obiettivo e calorie
                item { BodyCard(state, goal, kcal, actions) }
            } else {
                item { BodyCard(state, goal, kcal, actions, showComposition = false) }
            }
        }
        // Velo dietro il bottone fisso: il contenuto sfuma sotto il bottone invece di esserne tagliato
        TabBarScrim(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(Size.tabBarHeight + LocalWorkoutBarInset.current + Size.buttonHeight + Spacing.xxl))
        PlateauButton(
            text = "Scatta foto guidata",
            icon = PlateauIcons.Camera,
            onClick = actions.onTakePhoto,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = Spacing.lg, end = Spacing.lg, bottom = Size.tabBarHeight + LocalWorkoutBarInset.current + Spacing.xs),
        )
    }

    openRegion?.let { name ->
        val region = BodyRegion.entries.firstOrNull { it.name == name }
        if (region != null && latest != null) RegionSheet(region, state, onTrain = actions.onTrainMuscle, onDismiss = { openRegion = null })
        else openRegion = null
    }
    if (showChecks && latest != null) {
        FilterSheet(title = "Condizioni dello scatto", onDismiss = { showChecks = false }) {
            state.comparison?.let { c ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Simili all'ultima foto al ${(c.conditionMatch * 100).roundToInt()}%", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    ReliabilityDot(c.reliability)
                }
                c.warnings.forEach { w -> Note(w) }
            }
            latest.checks.forEach { CaptureCheckRow(it) }
        }
    }
    if (showInfo) {
        FilterSheet(title = "Come leggere il report", onDismiss = { showInfo = false }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                ReliabilityDot(78); ReliabilityDot(55); ReliabilityDot(38)
            }
            Text(
                "Il numero accanto a ogni valore è l'affidabilità: stima la qualità della misura (luce, posa, inquadratura, metodo). Verde da 70, arancio da 45, grigio sotto. Non è un'accuratezza clinica.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "Sviluppo e definizione vanno da 0 a 100 e si confrontano solo tra foto con la stessa posa. Tieni premuta una data per eliminare quella foto.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    pendingDelete?.let { photo ->
        FilterSheet(title = "Eliminare la foto?", onDismiss = { pendingDelete = null }) {
            Text(deleteQuestion(photo.date), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                PlateauSecondaryButton("Annulla", onClick = { pendingDelete = null }, modifier = Modifier.weight(1f))
                PlateauSecondaryButton("Elimina", icon = PlateauIcons.Trash, onClick = { actions.onDeletePhoto(photo.id); pendingDelete = null }, modifier = Modifier.weight(1f))
            }
        }
    }
}

// --- Confronto e date ---

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompareCard(state: PhotoUiState, onCompareWith: (String) -> Unit, onLongPress: (BodyPhoto) -> Unit, onShowChecks: () -> Unit) {
    val before = state.previous?.photo
    val after = state.latest?.photo
    GlassCard(contentPadding = PaddingValues(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        // Protagonista di Foto: prima e dopo sovrapposti, la maniglia scopre l'uno o l'altro
        if (before != null && after != null) CompareSlider(before, after)
        else (after ?: before ?: state.history.first().photo).let { PhotoFrame(it, Modifier.fillMaxWidth()) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            // Le date delle foto: tocca per confrontare, tieni premuto per eliminare
            LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                items(state.history, key = { it.photo.id }) { r -> // dalla più recente
                    val isLatest = r.photo.id == after?.id
                    val isBase = r.photo.id == before?.id
                    val analysed = r.result != null
                    val bg = when { isLatest -> MaterialTheme.colorScheme.onSurface; isBase -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f); else -> PlateauTheme.extras.glassChip }
                    // non analizzata: sbiadita e non confrontabile (lo dice anche allo screen reader)
                    val fg = when { isLatest -> MaterialTheme.colorScheme.background; isBase -> PlateauTheme.extras.accentText; !analysed -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f); else -> MaterialTheme.colorScheme.onSurfaceVariant }
                    Box(
                        Modifier
                            .heightIn(min = Size.minTouch)
                            .combinedClickable(
                                role = Role.Button,
                                onClickLabel = if (analysed) "Confronta con il ${longDate(r.photo.date)}" else "Foto del ${longDate(r.photo.date)} non analizzata",
                                onLongClickLabel = "Elimina la foto",
                                onClick = { if (analysed && !isLatest) onCompareWith(r.photo.id) },
                                onLongClick = { onLongPress(r.photo) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            shortDate(r.photo.date),
                            style = MaterialTheme.typography.labelMedium,
                            color = fg,
                            modifier = Modifier.clip(PillShape).background(bg).padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                        )
                    }
                }
            }
            state.latest?.result?.checks?.takeIf { it.isNotEmpty() }?.let { checks ->
                val ok = checks.count { it.status == CheckStatus.OK }
                Text(
                    "Condizioni $ok/${checks.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (ok == checks.size) PlateauTheme.extras.progressText else PlateauTheme.extras.accentText,
                    modifier = Modifier
                        .heightIn(min = Size.minTouch)
                        .clip(PillShape)
                        .combinedClickable(role = Role.Button, onClickLabel = "Vedi le condizioni dello scatto", onClick = onShowChecks)
                        .padding(horizontal = Spacing.sm, vertical = Spacing.md),
                )
            }
        }
        if (state.latest == null) Text(
            "Analisi non riuscita per queste foto: riprova con più luce e il corpo intero nell'inquadratura.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        ) else if (state.comparison == null) Text(
            "Alla prossima foto con la stessa posa vedrai il confronto.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
            .height(Size.compareCompact)
            .clip(shape)
            .border(Size.hairline, outline, shape)
            .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> split = (change.position.x / size.width).coerceIn(0.05f, 0.95f) } }
            .pointerInput(Unit) { detectTapGestures { o -> split = (o.x / size.width).coerceIn(0.05f, 0.95f) } }
            .semantics {
                contentDescription = "Confronto tra $beforeLabel e $afterLabel"
                stateDescription = "${(split * 100).roundToInt()}% $beforeLabel"
                setProgress { v -> split = v.coerceIn(0.05f, 0.95f); true }
            },
    ) {
        val w = maxWidth
        PhotoLayer(before, beforeLabel, Alignment.TopStart, MaterialTheme.colorScheme.onSurfaceVariant)
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent { clipRect(left = size.width * split) { this@drawWithContent.drawContent() } }
                .background(MaterialTheme.colorScheme.surface),
        ) { PhotoLayer(after, afterLabel, Alignment.TopEnd, MaterialTheme.colorScheme.onSurface) }
        Box(Modifier.fillMaxHeight().width(Size.hairline * 2).offset(x = w * split - Size.hairline).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)))
        // La maniglia sta sul bordo basso: al centro coprirebbe il corpo che si sta confrontando
        Box(
            Modifier.align(Alignment.BottomStart).offset(x = w * split - Size.compareHandle / 2, y = -Spacing.xs).size(Size.compareHandle).orb(),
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
        if (exists) AsyncImage(model = File(photo.filePath), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(PlateauIcons.BodyOutline, contentDescription = null, tint = tint, modifier = Modifier.size(Size.bodyOutlineWidth, Size.bodyOutlineHeight))
        Text(
            label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(labelAlignment).padding(Spacing.sm).glass(MaterialTheme.shapes.extraSmall).padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
        )
    }
}

@Composable
private fun PhotoFrame(photo: BodyPhoto, modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.small
    val label = shortDate(photo.date)
    val exists = remember(photo.filePath) { File(photo.filePath).exists() }
    Box(modifier.height(Size.compareCompact).clip(shape).border(Size.hairline, MaterialTheme.colorScheme.outline, shape), contentAlignment = Alignment.Center) {
        if (exists) AsyncImage(model = File(photo.filePath), contentDescription = "Foto del $label", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(PlateauIcons.BodyOutline, contentDescription = "Foto del $label", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(Size.bodyOutlineWidth, Size.bodyOutlineHeight))
    }
}

// --- Riepilogo ---

/** Tre numeri: sviluppo medio, simmetria, grasso corporeo. Rispondono a "sto migliorando?". */
@Composable
private fun SummaryRow(result: BodyAnalysisResult, state: PhotoUiState) {
    val measured = result.regions.mapNotNull { it.development }
    val devAvg = measured.map { it.value }.average().takeIf { measured.isNotEmpty() }
    val devRel = measured.minOfOrNull { it.reliability }
    val devDelta = state.comparison?.regions?.mapNotNull { it.developmentDelta }?.takeIf { it.isNotEmpty() }?.average()
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SummaryTile("sviluppo medio", devAvg?.roundToInt()?.toString() ?: "–", devDelta, devRel, Modifier.weight(1f))
        SummaryTile("simmetria", result.symmetry?.let { "${it.overall.value.roundToInt()}%" } ?: "–", state.comparison?.symmetryDelta, result.symmetry?.overall?.reliability, Modifier.weight(1f))
        val bf = state.composition?.bodyFatPercent
        SummaryTile("grasso", bf?.let { "${it.value.roundToInt()}%" } ?: "–", null, bf?.reliability, Modifier.weight(1f))
    }
}

@Composable
private fun SummaryTile(label: String, value: String, delta: Double?, reliability: Int?, modifier: Modifier) {
    Column(modifier.glass(MaterialTheme.shapes.small).padding(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value, style = NumberMedium, color = MaterialTheme.colorScheme.onSurface)
            delta?.roundToInt()?.takeIf { it != 0 }?.let { Text(" ${signed(it)}", style = NumberSmall, color = if (it > 0) PlateauTheme.extras.progressText else MaterialTheme.colorScheme.onSurfaceVariant) }
            Spacer(Modifier.weight(1f))
            if (reliability != null) ReliabilityDot(reliability)
        }
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

// --- Muscoli ---

@Composable
private fun RegionGrid(result: BodyAnalysisResult, state: PhotoUiState, onOpen: (BodyRegion) -> Unit) {
    val deltas = state.comparison?.regions?.associateBy { it.region }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        // Cinque regioni più la separazione: sei riquadri in tre righe da due (null = separazione)
        val cells: List<RegionEstimate?> = result.regions + listOf(null)
        cells.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                pair.forEach { r ->
                    if (r == null) SeparationTile(result, Modifier.weight(1f))
                    else RegionTile(r, result.pose, deltas?.get(r.region)?.let { it.developmentDelta ?: it.definitionDelta }, Modifier.weight(1f)) { onOpen(r.region) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RegionTile(r: RegionEstimate, pose: CapturePose, delta: Double?, modifier: Modifier, onClick: () -> Unit) {
    val (name, muscleId) = r.region.label(pose)
    val (_, tone) = muscleIcon(muscleId)
    // Sviluppo se misurato, altrimenti la definizione (e lo dice)
    val main = r.development ?: r.definition
    val reliability = minOf(r.development?.reliability ?: r.definition.reliability, r.definition.reliability)
    GlassCard(modifier.heightIn(min = Size.regionTile), onClick = onClick, onClickLabel = "Dettagli di $name", contentPadding = PaddingValues(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Box(Modifier.size(Size.iconSmall).clip(CircleShape).orb(tone))
            Text(name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1)
            ReliabilityDot(reliability)
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(main.value.roundToInt().toString(), style = NumberLarge, color = MaterialTheme.colorScheme.onSurface)
            delta?.roundToInt()?.let { Text(signed(it), style = NumberSmall, color = if (it > 0) PlateauTheme.extras.progressText else MaterialTheme.colorScheme.onSurfaceVariant) }
            if (r.development == null) Text("definizione", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MiniBar(fraction = (main.value / 100).toFloat(), reached = main.value >= 75.0)
    }
}

@Composable
private fun SeparationTile(result: BodyAnalysisResult, modifier: Modifier) {
    GlassCard(modifier.heightIn(min = Size.regionTile), contentPadding = PaddingValues(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Separazione", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            ReliabilityDot(result.separation.reliability)
        }
        Text(result.separationGrade, style = NumberMedium, color = MaterialTheme.colorScheme.onSurface)
        MiniBar(fraction = (result.separation.value / 100).toFloat())
    }
}

/** Dettaglio di una regione: sviluppo e definizione, andamento, perché quell'affidabilità, allenarla in Scopri. */
@Composable
private fun RegionSheet(region: BodyRegion, state: PhotoUiState, onTrain: (String) -> Unit, onDismiss: () -> Unit) {
    val latest = state.latest?.result ?: return
    val r = latest.regions.firstOrNull { it.region == region } ?: return
    val (name, muscleId) = region.label(latest.pose)
    val (icon, tone) = muscleIcon(muscleId)
    val d = state.comparison?.regions?.firstOrNull { it.region == region }
    FilterSheet(title = name, onDismiss = onDismiss) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            OrbIcon(icon, tone = tone, size = Size.orbSmall)
            Text("Foto del ${longDate(state.latest.photo.date)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterVertically))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ScoreTile("sviluppo", r.development, d?.developmentDelta, Modifier.weight(1f))
            ScoreTile("definizione", r.definition, d?.definitionDelta, Modifier.weight(1f))
        }
        // Andamento della regione nelle ultime foto analizzate della stessa posa
        val points = state.history.filter { it.result != null }.take(4).reversed()
            .mapNotNull { rep -> rep.result!!.regions.firstOrNull { it.region == region }?.let { rep.photo.date to (it.development ?: it.definition).value } }
        if (points.size >= 2) {
            GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SectionLabel("Ultime ${points.size} foto")
                Row(Modifier.fillMaxWidth().height(Size.sparkHeight * 2), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                    points.forEachIndexed { i, (_, v) ->
                        Box(
                            Modifier.width(Size.iconButton / 2).fillMaxHeight((v / 100).toFloat().coerceIn(0.08f, 1f)).clip(MaterialTheme.shapes.extraSmall)
                                .then(if (i == points.lastIndex) Modifier.orb(tone) else Modifier.background(PlateauTheme.extras.glassChip)),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    points.forEach { (date, v) -> Text("${shortDate(date)} · ${v.roundToInt()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
                }
            }
        }
        state.comparison?.warnings?.forEach { Note(it) }
        PlateauSecondaryButton("Allena ${name.lowercase()} in Scopri", icon = PlateauIcons.Search, onClick = { onDismiss(); onTrain(muscleId) })
        PlateauButton("Chiudi", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ScoreTile(label: String, e: Estimate?, delta: Double?, modifier: Modifier) {
    Column(modifier.glass(MaterialTheme.shapes.small).padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (e != null) ReliabilityDot(e.reliability)
        }
        if (e == null) Text("non misurato", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(e.value.roundToInt().toString(), style = NumberLarge, color = MaterialTheme.colorScheme.onSurface)
            delta?.roundToInt()?.let { Text(signed(it), style = NumberSmall, color = if (it > 0) PlateauTheme.extras.progressText else MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

// --- Proporzioni ---

@Composable
private fun ProportionsCard(result: BodyAnalysisResult) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        result.symmetry?.let { s ->
            GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Simmetria", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Text("${s.overall.value.roundToInt()}%", style = NumberLarge, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.width(Spacing.sm))
                    ReliabilityDot(s.overall.reliability)
                }
                // una sola affidabilità per tutte le voci: quella della simmetria complessiva
                s.items.forEach { (name, v) -> PropRow(name, "${v.roundToInt()}%", null) }
            }
        }
        result.proportions?.let { p ->
            GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                PropRow("Spalle / vita", p.shoulderToWaist.value.it2(), p.shoulderToWaist.reliability, note = "riferimento estetico ~1,6")
                PropRow("Petto / vita", p.chestToWaist.value.it2(), p.chestToWaist.reliability)
                PropRow("Vita / anche", p.waistToHip.value.it2(), p.waistToHip.reliability)
                PropRow("Parte alta / bassa", p.upperToLower.value.it2(), p.upperToLower.reliability)
            }
        }
        if (result.symmetry == null && result.proportions == null) {
            Text("Di lato simmetria e proporzioni non si misurano: scegli Fronte o Schiena.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PropRow(label: String, value: String, reliability: Int?, note: String? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = Size.minTouch), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            if (note != null) Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = NumberSmall, color = MaterialTheme.colorScheme.onSurface)
        Box(Modifier.width(Size.iconButton), contentAlignment = Alignment.CenterEnd) { if (reliability != null) ReliabilityDot(reliability) }
    }
}

// --- Corpo: grasso, FFMI, calorie ---

@Composable
private fun BodyCard(state: PhotoUiState, goal: GoalType, kcal: KcalAdvice?, actions: PhotoActions, showComposition: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        if (showComposition) GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            val c = state.composition
            when {
                state.profile == null -> {
                    Text("Inserisci altezza e peso per stimare grasso corporeo e FFMI.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    PlateauSecondaryButton("Inserisci altezza e peso", icon = PlateauIcons.User, onClick = actions.onEditProfile)
                }
                c == null -> Text("Scatta una foto di fronte per stimare grasso corporeo e FFMI.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                else -> {
                    RangeRow("Grasso corporeo", "${range(c.bodyFatPercent) { it.roundToInt().toString() }}%", c.bodyFatPercent.reliability)
                    RangeRow("FFMI", range(c.ffmi) { it.it() }, c.ffmi.reliability)
                    RangeRow("FFMI normalizzato", range(c.normalizedFfmi) { it.it() }, c.normalizedFfmi.reliability)
                    Text("Metodo: ${c.method} · indicazione orientativa, non un valore clinico.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    PlateauSecondaryButton("Modifica i tuoi dati", icon = PlateauIcons.User, onClick = actions.onEditProfile)
                }
            }
        }
        SectionLabel("Calorie per l'obiettivo", Modifier.padding(top = Spacing.xs))
        GoalToggle(goal, actions.onGoal)
        KcalCard(kcal, onEditProfile = actions.onEditProfile)
    }
}

@Composable
private fun RangeRow(label: String, interval: String, reliability: Int) {
    Row(Modifier.fillMaxWidth().heightIn(min = Size.minTouch), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Text(interval, style = NumberMedium, color = MaterialTheme.colorScheme.onSurface)
        ReliabilityDot(reliability)
    }
}

/** Intervallo "basso–alto" di una stima; se manca l'intervallo, il solo valore. */
private fun range(e: Estimate, format: (Double) -> String): String {
    val low = e.low
    val high = e.high
    return if (low != null && high != null) "${format(low)}–${format(high)}" else format(e.value)
}

/** Calorie dai dati reali di main: obiettivo, BMR e TDEE; tocca per le macro. Bloccata o senza peso: dice cosa manca. */
@Composable
private fun KcalCard(advice: KcalAdvice?, onEditProfile: () -> Unit) {
    var showMacros by rememberSaveable { mutableStateOf(false) }
    when (advice) {
        null -> GlassCard { Text("Calcolo delle calorie…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        is KcalAdvice.Blocked -> GlassCard { Note(blockMessage(advice.reason)) }
        KcalAdvice.NeedsWeight -> GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text("Serve il tuo peso per calcolare l'obiettivo calorico.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            PlateauSecondaryButton("Inserisci il peso", icon = PlateauIcons.Scale, onClick = onEditProfile)
        }
        is KcalAdvice.Allowed -> {
            val t: KcalTarget = advice.target
            GlassCard(onClick = { showMacros = !showMacros }, onClickLabel = if (showMacros) "Nascondi macro" else "Mostra macro", verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Obiettivo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("BMR ${t.bmr.roundToInt().it()} · TDEE ${t.tdee.roundToInt().it()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("${t.targetKcal.roundToInt().it()} kcal", style = NumberLarge, color = PlateauTheme.extras.accentText)
                }
                AnimatedVisibility(
                    visible = showMacros,
                    enter = expandVertically(Motion.enter()) + fadeIn(Motion.enter()),
                    exit = shrinkVertically(Motion.exit()) + fadeOut(Motion.exit()),
                ) {
                    Row(Modifier.fillMaxWidth()) {
                        Macro("Proteine", t.proteinGrams, Modifier.weight(1f))
                        Macro("Carboidrati", t.carbGrams, Modifier.weight(1f))
                        Macro("Grassi", t.fatGrams, Modifier.weight(1f))
                    }
                }
                Text(
                    if (showMacros) "Stima dal trend del peso a 7 giorni, non è un consiglio medico." else "Tocca per le macro · stima, non un consiglio medico",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Macro(label: String, grams: Double, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${grams.roundToInt()} g", style = NumberMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Note(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.Top) {
        Icon(PlateauIcons.Info, contentDescription = null, tint = PlateauTheme.extras.accentText, modifier = Modifier.size(Size.iconSmall))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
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

private val SampleKcal = KcalAdvice.Allowed(KcalTarget(1750.0, 2625.0, 2900.0, 144.0, 280.0, 72.0, "BULK"))

@Preview(name = "Foto · Muscoli · chiaro", widthDp = 380, heightDp = 1000)
@Composable
private fun PhotoLightPreview() = PlateauTheme(darkTheme = false) { PhotoContent(sampleState(true), GoalType.BULK, SampleKcal, PhotoActions()) }

@Preview(name = "Foto · Muscoli · scuro", widthDp = 380, heightDp = 1000)
@Composable
private fun PhotoDarkPreview() = PlateauTheme(darkTheme = true) { PhotoContent(sampleState(true), GoalType.BULK, SampleKcal, PhotoActions()) }

@Preview(name = "Foto · Proporzioni · chiaro", widthDp = 380, heightDp = 1000)
@Composable
private fun PhotoProportionsPreview() = PlateauTheme(darkTheme = false) { PhotoContent(sampleState(true), GoalType.BULK, SampleKcal, PhotoActions(), initialTab = 1) }

@Preview(name = "Foto · Corpo · scuro", widthDp = 380, heightDp = 1000)
@Composable
private fun PhotoBodyPreview() = PlateauTheme(darkTheme = true) { PhotoContent(sampleState(false), GoalType.CUT, KcalAdvice.NeedsWeight, PhotoActions(), initialTab = 2) }

@Preview(name = "Foto vuota · chiaro", widthDp = 380, heightDp = 900)
@Composable
private fun PhotoEmptyLightPreview() = PlateauTheme(darkTheme = false) { PhotoContent(PhotoUiState(loading = false), GoalType.MAINTENANCE, SampleKcal, PhotoActions()) }
