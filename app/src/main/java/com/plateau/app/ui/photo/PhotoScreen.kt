package com.plateau.app.ui.photo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import com.plateau.app.ui.components.orb
import kotlin.math.roundToInt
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.ui.components.Chevron
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.GlowMood
import com.plateau.app.ui.components.MiniBar
import com.plateau.app.ui.components.OrbIcon
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.SegmentedPill
import com.plateau.app.ui.components.TabBarScrim
import com.plateau.app.ui.components.muscleIcon
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.NumberLarge
import com.plateau.app.ui.theme.NumberMedium
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

data class RegionUi(val muscleId: String, val name: String, val change: Int, val confidence: String, val targetChange: Int)
data class KcalUi(val bmr: Int, val tdee: Int, val target: Int, val protein: Int, val carbs: Int, val fat: Int)

private val Goals = listOf("Bulk", "Cut", "Mantenimento")

// TODO: sostituire con lo stato del PhotoViewModel (analisi foto + trend peso)
private val SampleRegions = listOf(
    RegionUi("shoulders", "Spalle", 5, "alta", 3),
    RegionUi("chest", "Petto", 3, "media", 3),
    RegionUi("quads", "Cosce", 4, "media", 3),
    RegionUi("biceps", "Braccia", 1, "bassa", 4),
    RegionUi("calves", "Polpacci", 0, "bassa", 3),
)
private val SampleKcal = listOf(
    KcalUi(1750, 2625, 2900, 144, 280, 72),
    KcalUi(1750, 2625, 2200, 160, 200, 60),
    KcalUi(1750, 2625, 2625, 144, 260, 70),
)

@Composable
fun PhotoScreen(viewModel: PhotoViewModel, onOpenDiscover: () -> Unit) {
    PhotoContent(SampleRegions, SampleKcal, onTakePhoto = { /* TODO: fotocamera con posa guidata */ }, onOpenDiscover = onOpenDiscover)
}

@Composable
private fun PhotoContent(regions: List<RegionUi>, kcalByGoal: List<KcalUi>, onTakePhoto: () -> Unit, onOpenDiscover: () -> Unit) {
    var goal by rememberSaveable { mutableIntStateOf(0) }
    var showMacros by rememberSaveable { mutableStateOf(false) }
    val kcal = kcalByGoal[goal]
    val extras = PlateauTheme.extras
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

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
            item { SegmentedPill(Goals, goal, onSelect = { goal = it }) }
            item {
                GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    // Protagonista di Foto: prima e dopo sovrapposti, la maniglia scopre l'uno o l'altro
                    CompareSlider(beforeLabel = "14 nov", afterLabel = "Oggi")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Crescita stimata · confidenza media", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("+2–4%", style = NumberMedium, color = extras.progressText)
                    }
                }
            }
            item {
                GlassCard(contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.xs), verticalArrangement = Arrangement.Top) {
                    regions.forEachIndexed { i, r ->
                        if (i > 0) HorizontalDivider(thickness = Size.hairline, color = extras.glassChip)
                        RegionRow(r, onOpenDiscover)
                    }
                }
            }
            item {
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
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.Top) {
                        Icon(PlateauIcons.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(Size.iconSmall))
                        Text(
                            "Stima dal trend del peso a 7 giorni, non è un consiglio medico. Tocca per vedere le macro.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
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
}

/**
 * Confronto prima/dopo: le due foto (per ora la sagoma guidata) stanno una sopra l'altra; la maniglia orb si trascina
 * o si tocca in un punto, e la foto "dopo" si scopre da destra. Parte a metà. Nessuna animazione propria: segue il dito.
 */
@Composable
private fun CompareSlider(beforeLabel: String, afterLabel: String, modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.small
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
        PhotoLayer(beforeLabel, Alignment.BottomStart, MaterialTheme.colorScheme.onSurfaceVariant)
        // Dopo: solo a destra della maniglia
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent { clipRect(left = size.width * split) { this@drawWithContent.drawContent() } }
                .background(MaterialTheme.colorScheme.surface),
        ) { PhotoLayer(afterLabel, Alignment.BottomEnd, MaterialTheme.colorScheme.onSurface) }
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

/** Uno strato del confronto: sagoma al centro e data nell'angolo. */
@Composable
private fun PhotoLayer(label: String, labelAlignment: Alignment, tint: Color) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Icon(PlateauIcons.BodyOutline, contentDescription = null, tint = tint, modifier = Modifier.size(Size.bodyOutlineWidth, Size.bodyOutlineHeight))
        Text(label, style = MaterialTheme.typography.bodySmall, color = tint, modifier = Modifier.align(labelAlignment).padding(Spacing.sm))
    }
}

@Composable
private fun RegionRow(r: RegionUi, onOpenDiscover: () -> Unit) {
    val (icon, tone) = muscleIcon(r.muscleId)
    val weak = r.change < r.targetChange
    val extras = PlateauTheme.extras
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Size.setRowMin)
            .then(if (weak) Modifier.clickable(role = Role.Button, onClickLabel = "Vedi esercizi per ${r.name}", onClick = onOpenDiscover) else Modifier)
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        OrbIcon(icon, tone = tone, size = Size.orbSmall)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(r.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                if (weak) "Target +${r.targetChange}%, vedi esercizi" else "Confidenza ${r.confidence}",
                style = MaterialTheme.typography.bodySmall,
                color = if (weak) extras.accentText else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text("${if (r.change > 0) "+" else ""}${r.change}%", style = NumberMedium, color = if (weak) MaterialTheme.colorScheme.onSurface else extras.progressText)
            MiniBar(fraction = r.change / r.targetChange.toFloat().coerceAtLeast(1f), reached = !weak)
        }
        if (weak) Chevron()
    }
}

@Composable
private fun KcalValue(label: String, value: Int, modifier: Modifier = Modifier, highlight: Boolean = false, unit: String = "kcal") {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            "%,d".format(java.util.Locale.ITALY, value),
            style = if (highlight) NumberLarge else NumberMedium,
            color = if (highlight) PlateauTheme.extras.accentText else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(unit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Preview(name = "Foto · scuro", widthDp = 380, heightDp = 900)
@Composable
private fun PhotoDarkPreview() = PlateauTheme(darkTheme = true) { PhotoContent(SampleRegions, SampleKcal, {}, {}) }

@Preview(name = "Foto · chiaro", widthDp = 380, heightDp = 900)
@Composable
private fun PhotoLightPreview() = PlateauTheme(darkTheme = false) { PhotoContent(SampleRegions, SampleKcal, {}, {}) }
