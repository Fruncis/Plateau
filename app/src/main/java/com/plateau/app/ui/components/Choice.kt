package com.plateau.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.NumberMedium
import com.plateau.app.ui.theme.NumberLarge
import com.plateau.app.ui.theme.PillShape
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

/*
 * Scelte distinguibili con forma e colore insieme (WCAG 1.4.1): la voce scelta ha bordo continuo, velo colorato e
 * spunta; le altre hanno il bordo tratteggiato e restano vuote. Così la differenza si legge anche senza colori.
 */

/** Bordo continuo se [selected], altrimenti tratteggiato e tenue. */
@Composable
fun Modifier.choiceBorder(selected: Boolean, accent: Color, shape: Shape = MaterialTheme.shapes.small): Modifier {
    val idle = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    val pill = shape == PillShape
    return if (selected) this.clip(shape).background(accent.copy(alpha = 0.16f)).border(Size.choiceBorder, accent, shape)
    else this.drawBehind {
        // Il tratto sta dentro il bordo (metà spessore di rientro) e segue la curva: pillola = metà altezza
        val w = Size.choiceBorder.toPx()
        val r = if (pill) size.height / 2 else 16.dp.toPx()
        drawRoundRect(
            color = idle,
            topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
            size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
            cornerRadius = CornerRadius(r - w / 2, r - w / 2),
            style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
        )
    }.clip(shape)
}

/** Riquadro di scelta singola (sesso, intervallo di ripetizioni...): etichetta, sottotitolo facoltativo, spunta se scelto. */
@Composable
fun ChoiceTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    caption: String? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
    centered: Boolean = false,
) {
    Row(
        modifier
            .heightIn(min = Size.minTouch)
            .choiceBorder(selected, accent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.spacedBy(Spacing.sm),
    ) {
        Column(if (centered) Modifier else Modifier.weight(1f), horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
            Text(
                label,
                style = if (centered) NumberMedium else MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            )
            if (caption != null) Text(
                caption,
                // senza spaziatura larga: "Resistenza" deve stare su una riga anche in un riquadro stretto
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                softWrap = false,
                color = if (selected) PlateauTheme.extras.accentText else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            )
        }
        if (selected && !centered) CheckDot(accent)
    }
}

/** Pallino pieno con la spunta: il segno di "scelto" che non dipende dal colore. */
@Composable
fun CheckDot(color: Color, size: Dp = Size.iconSmall) {
    Box(Modifier.size(size).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Icon(PlateauIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(size * 0.7f))
    }
}

/** Livello 1–3 come riquadri con barrette crescenti: il livello scelto è lilla con le sue barrette accese. */
@Composable
fun LevelTiles(selected: Int?, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, labels: List<String> = LevelLabels) {
    val accent = PlateauTheme.extras.glow3
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        labels.forEachIndexed { i, label ->
            val level = i + 1
            val on = selected == level
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = Size.minTouch)
                    .choiceBorder(on, accent)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(level) })
                    .padding(vertical = Spacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                LevelBars(filled = level, lit = on)
                Text(label, style = MaterialTheme.typography.labelMedium, color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

val LevelLabels = listOf("Principiante", "Intermedio", "Esperto")

@Composable
private fun LevelBars(filled: Int, lit: Boolean) {
    val on = if (lit) PlateauTheme.extras.glow3 else MaterialTheme.colorScheme.onSurfaceVariant
    val off = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
    Canvas(Modifier.width(Size.levelBars).heightIn(min = Size.levelBarsHeight).size(Size.levelBars, Size.levelBarsHeight)) {
        val bar = size.width / 5f
        for (b in 0 until 3) {
            val h = size.height * (0.4f + 0.3f * b)
            drawRoundRect(
                color = if (b < filled) on else off,
                topLeft = androidx.compose.ui.geometry.Offset(b * bar * 2f, size.height - h),
                size = androidx.compose.ui.geometry.Size(bar, h),
                cornerRadius = CornerRadius(bar / 2, bar / 2),
            )
        }
    }
}

/** Più scelte (attrezzi): voci su più righe, quelle scelte verdi con la spunta, le altre tratteggiate. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiChoiceChips(options: List<Pair<String, String>>, selected: Set<String>, onToggle: (String) -> Unit, modifier: Modifier = Modifier) {
    val ok = PlateauTheme.extras.progress
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        options.forEach { (id, label) ->
            val on = id in selected
            Row(
                Modifier
                    .heightIn(min = Size.minTouch)
                    .choiceBorder(on, ok, PillShape)
                    .toggleable(value = on, role = Role.Checkbox, onValueChange = { onToggle(id) })
                    .padding(horizontal = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                if (on) Icon(PlateauIcons.Check, contentDescription = null, tint = PlateauTheme.extras.progressText, modifier = Modifier.size(Size.iconSmall))
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) PlateauTheme.extras.progressText else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Affidabilità compatta: pallino colorato e numero, sempre accanto al valore (verde da 70, arancio da 45, grigio sotto).
 * Lo screen reader legge "Affidabilità NN%".
 */
@Composable
fun ReliabilityDot(reliability: Int, modifier: Modifier = Modifier) {
    val extras = PlateauTheme.extras
    val color = when {
        reliability >= 70 -> extras.progressText
        reliability >= 45 -> extras.accentText
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = "Affidabilità $reliability%" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        Box(Modifier.size(Size.reliabilityDot).clip(CircleShape).background(color))
        Text("$reliability", style = MaterialTheme.typography.labelSmall, color = color)
    }
}

/** Stepper grande a pillola: − e + pieni da 44 dp, valore al centro. Per la scelta principale di un foglio. */
@Composable
fun BigStepper(
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusLabel: String,
    plusLabel: String,
    modifier: Modifier = Modifier,
    canMinus: Boolean = true,
    canPlus: Boolean = true,
) {
    Row(modifier.fillMaxWidth().glass(PillShape).padding(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        StepButton(PlateauIcons.Minus, minusLabel, canMinus, onMinus)
        Text(value, style = NumberLarge, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        StepButton(PlateauIcons.Plus, plusLabel, canPlus, onPlus)
    }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .size(Size.minTouch)
            .clip(CircleShape)
            .background(if (enabled) primary else primary.copy(alpha = 0.25f))
            .selectable(selected = false, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(Size.icon))
    }
}

/** Riga di pillole piccole per un dettaglio (recupero 1:00 / 1:30 / 2:00 / 3:00): la scelta è piena e scura. */
@Composable
fun MiniChoices(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        options.forEachIndexed { i, label ->
            val on = i == selectedIndex
            Box(
                Modifier
                    .heightIn(min = Size.minTouch)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(i) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(PillShape)
                        .background(if (on) MaterialTheme.colorScheme.onSurface else PlateauTheme.extras.glassChip)
                        .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                )
            }
        }
    }
}

@Preview(name = "Scelte · chiaro", widthDp = 380)
@Composable
private fun ChoiceLightPreview() = PlateauTheme(darkTheme = false) {
    Column(Modifier.background(MaterialTheme.colorScheme.background).padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ChoiceTile("Uomo", true, {}, Modifier.weight(1f))
            ChoiceTile("Donna", false, {}, Modifier.weight(1f))
        }
        LevelTiles(2, {})
        MultiChoiceChips(listOf("bodyweight" to "Corpo libero", "dumbbell" to "Manubri", "barbell" to "Bilanciere"), setOf("bodyweight", "dumbbell"), {})
        BigStepper("4", {}, {}, "Una serie in meno", "Una serie in più")
        MiniChoices(listOf("1:00", "1:30", "2:00", "3:00"), 2, {})
        ReliabilityDot(64)
    }
}

@Preview(name = "Scelte · scuro", widthDp = 380)
@Composable
private fun ChoiceDarkPreview() = PlateauTheme(darkTheme = true) {
    Column(Modifier.background(MaterialTheme.colorScheme.background).padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ChoiceTile("Uomo", false, {}, Modifier.weight(1f))
            ChoiceTile("Donna", true, {}, Modifier.weight(1f))
        }
        LevelTiles(3, {})
        MultiChoiceChips(listOf("bodyweight" to "Corpo libero", "dumbbell" to "Manubri", "barbell" to "Bilanciere"), setOf("barbell"), {})
        ReliabilityDot(76)
    }
}
