package com.plateau.app.ui.photo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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

    GlowBackdrop {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.lg, end = Spacing.lg, top = top + Spacing.sm,
                bottom = Size.tabBarHeight + Size.buttonHeight + Spacing.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item { ScreenHeader(eyebrow = "Foto e report", title = "Come stai", accent = "cambiando") }
            item { SegmentedPill(Goals, goal, onSelect = { goal = it }) }
            item {
                GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        PhotoFrame("14 nov", Modifier.weight(1f))
                        PhotoFrame("Oggi", Modifier.weight(1f))
                    }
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

@Composable
private fun PhotoFrame(label: String, modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.small
    Box(
        modifier
            .height(Size.photoFrame)
            .clip(shape)
            .border(Size.hairline, MaterialTheme.colorScheme.outline, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            PlateauIcons.BodyOutline,
            contentDescription = "Foto del $label",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Size.bodyOutlineWidth, Size.bodyOutlineHeight),
        )
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.BottomStart).padding(Spacing.sm))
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
