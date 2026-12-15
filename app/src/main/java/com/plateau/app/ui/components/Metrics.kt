package com.plateau.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.NumberMedium
import com.plateau.app.ui.theme.PillShape
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import com.plateau.app.ui.theme.rememberReducedMotion
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private val ItFormat = DecimalFormat("#,##0.#", DecimalFormatSymbols(Locale.ITALY))

/** Numero all'italiana: 82,5 · 8.400 · 100. */
fun Double.it(): String = ItFormat.format(this)
fun Float.it(): String = toDouble().it()
fun Int.it(): String = toDouble().it()

private val ItFormat2 = DecimalFormat("0.00", DecimalFormatSymbols(Locale.ITALY))

/** Rapporto all'italiana con due decimali: 1,48. */
fun Double.it2(): String = ItFormat2.format(this)

/**
 * "Affidabilità NN%": stima della qualità della misura (luce, posa, metodo), non un'accuratezza clinica.
 * Verde da 70, arancione da 45, altrimenti testo secondario.
 */
@Composable
fun ReliabilityLabel(reliability: Int, modifier: Modifier = Modifier) {
    val extras = PlateauTheme.extras
    Text(
        "Affidabilità $reliability%",
        style = MaterialTheme.typography.labelMedium,
        color = when {
            reliability >= 70 -> extras.progressText
            reliability >= 45 -> extras.accentText
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = modifier,
    )
}

/**
 * Card metrica del brand: orb con icona, valore in Space Grotesk, didascalia, e a destra una sparkline,
 * un chip o una freccia.
 */
@Composable
fun MetricCard(
    icon: ImageVector?,
    value: String,
    caption: String,
    modifier: Modifier = Modifier,
    tone: OrbTone = OrbTone.Ember,
    captionColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    valueStyle: TextStyle = NumberMedium,
    onClick: (() -> Unit)? = null,
    orbLabel: String? = null,
    trailing: (@Composable () -> Unit)? = if (onClick != null) { { Chevron() } } else null,
) {
    GlassCard(modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            if (orbLabel != null || icon == null) OrbLabel(orbLabel.orEmpty(), tone = tone) else OrbIcon(icon, tone = tone)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(value, style = valueStyle, color = MaterialTheme.colorScheme.onSurface)
                Text(caption, style = MaterialTheme.typography.bodySmall, color = captionColor)
            }
            trailing?.invoke()
        }
    }
}

@Composable
fun Chevron(modifier: Modifier = Modifier) =
    Icon(PlateauIcons.Chevron, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.size(Size.icon))

/**
 * Pillola per un confronto breve ("+8% vs media"). positive = true: velo verde e testo `progressText`, così il
 * confronto accompagna il numero principale invece di pesare più di lui. Altrimenti velo neutro di vetro.
 */
@Composable
fun StatPill(text: String, modifier: Modifier = Modifier, positive: Boolean = false) {
    val fg = if (positive) PlateauTheme.extras.progressText else MaterialTheme.colorScheme.onSurfaceVariant
    val bg = if (positive) PlateauTheme.extras.progressText.copy(alpha = 0.12f) else PlateauTheme.extras.glassChip
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = fg,
        modifier = modifier
            .background(bg, PillShape)
            .padding(horizontal = Spacing.md, vertical = Spacing.xs + Spacing.xxs),
    )
}

/**
 * Numero che cambia: la cifra nuova arriva dall'alto se il valore sale, dal basso se scende (150 ms, decelerate).
 * Con movimento ridotto cambia con una dissolvenza.
 */
@Composable
fun RollingNumber(value: Double, text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    AnimatedContent(
        targetState = value to text,
        transitionSpec = {
            val up = targetState.first >= initialState.first
            if (reduced) fadeIn(Motion.enter(Motion.Duration.short)) togetherWith fadeOut(Motion.exit(Motion.Duration.instant))
            else (slideInVertically(Motion.enter(Motion.Duration.short), Motion.numberShift(up)) + fadeIn(Motion.enter(Motion.Duration.short))) togetherWith
                (slideOutVertically(Motion.exit(Motion.Duration.short)) { h -> if (up) -h / 2 else h / 2 } + fadeOut(Motion.exit(Motion.Duration.instant)))
        },
        modifier = modifier,
        label = "rollingNumber",
    ) { (_, t) -> Text(t, style = style, color = color) }
}

/**
 * Caricamento: [rows] righe scheletro dentro un vetro, con un riflesso che scorre ogni 1,2 s (lineare).
 * Con movimento ridotto il riflesso è fermo. Al posto di uno spinner: mostra già la forma di quello che arriva.
 */
@Composable
fun SkeletonList(rows: Int, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val base = PlateauTheme.extras.glassChip
    val shine = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    val t = if (reduced) 0f else {
        val transition = rememberInfiniteTransition(label = "skeleton")
        transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1200, easing = Motion.Easing.linear)), label = "shine").value
    }
    GlassCard(modifier, contentPadding = PaddingValues(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        repeat(rows) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Box(Modifier.size(Size.orbSmall).clip(PillShape).background(base))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Box(Modifier.fillMaxWidth(0.6f).height(Spacing.md).clip(PillShape).skeletonShine(base, shine, t))
                    Box(Modifier.fillMaxWidth(0.4f).height(Spacing.sm + Spacing.xxs).clip(PillShape).skeletonShine(base, shine, t))
                }
            }
        }
        // Lettori di schermo: un solo annuncio, non una lista di riquadri vuoti
        Box(Modifier.semantics { contentDescription = "Caricamento" })
    }
}

private fun Modifier.skeletonShine(base: Color, shine: Color, t: Float) = drawBehind {
    drawRect(base)
    val w = size.width
    val x = -w + t * 3 * w
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, shine, Color.Transparent), startX = x, endX = x + w))
}

/** Grafica degli stati vuoti: il logo (masso in cima all'altopiano), poi titolo e testo. */
@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        // lo stesso logo del Profilo: altopiano pieno nel colore opposto allo sfondo
        PlateauMark(Modifier.size(Size.emptyArt))
        Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** Una voce del carosello muscoli di Oggi. */
data class MuscleSlot(val muscleId: String, val name: String, val sets: Int)

/**
 * Carosello dei muscoli del giorno: pillola grande al centro (muscolo principale con le serie), pillole piccole ai lati.
 */
@Composable
fun MuscleCarousel(slots: List<MuscleSlot>, modifier: Modifier = Modifier) {
    if (slots.isEmpty()) return
    val n = slots.size
    // muscolo al centro; toccando un laterale scorre al centro (giro ad anello)
    var center by androidx.compose.runtime.saveable.rememberSaveable(slots) { androidx.compose.runtime.mutableIntStateOf(0) }
    val reduced = rememberReducedMotion()
    AnimatedContent(
        targetState = center.coerceIn(0, n - 1),
        transitionSpec = {
            if (reduced) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            else {
                // tocco a destra: la fila scorre verso sinistra; tocco a sinistra: verso destra
                val forward = n >= 3 && (targetState - initialState + n) % n == 1
                val dir = if (forward) 1 else -1
                (androidx.compose.animation.slideInHorizontally(tween(Motion.Duration.medium)) { it / 3 * dir } + fadeIn(tween(Motion.Duration.medium))) togetherWith
                    (androidx.compose.animation.slideOutHorizontally(tween(Motion.Duration.medium)) { -it / 3 * dir } + fadeOut(tween(Motion.Duration.medium)))
            }
        },
        modifier = modifier.fillMaxWidth(),
        label = "muscleCarousel",
    ) { c ->
        MuscleCarouselRow(
            main = slots[c],
            left = if (n >= 3) slots[(c - 1 + n) % n] else if (n == 2) slots[1 - c] else null,
            right = if (n >= 3) slots[(c + 1) % n] else null,
            onSelect = { slot -> center = slots.indexOf(slot) },
        )
    }
}

@Composable
private fun MuscleCarouselRow(main: MuscleSlot, left: MuscleSlot?, right: MuscleSlot?, onSelect: (MuscleSlot) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        if (left != null) SmallPill(left) { onSelect(left) } else Box(Modifier.width(Size.carouselSmallWidth))
        val (icon, tone) = muscleIcon(main.muscleId)
        Column(
            Modifier
                .size(Size.carouselLargeWidth, Size.carouselLargeHeight)
                .shadow(Size.glow, PillShape, ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                .glass(PillShape),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterVertically),
        ) {
            OrbIcon(icon, tone = tone, size = Size.orbLarge)
            Text(main.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text("${main.sets} SERIE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (right != null) SmallPill(right) { onSelect(right) } else Box(Modifier.width(Size.carouselSmallWidth))
    }
}

@Composable
private fun SmallPill(slot: MuscleSlot, onClick: () -> Unit) {
    val (icon, tone) = muscleIcon(slot.muscleId)
    Box(
        Modifier.size(Size.carouselSmallWidth, Size.carouselSmallHeight).alpha(0.85f).glass(PillShape)
            .clip(PillShape)
            .clickable(onClickLabel = "Mostra ${slot.name}", role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { OrbIcon(icon, tone = tone, contentDescription = "${slot.name}, ${slot.sets} serie") }
}

/**
 * Barra orizzontale sottile per confronti brevi (es. regione rispetto al target).
 * reached = true: il target è raggiunto e la barra è piena di `progressText` (verde leggibile nel tema);
 * altrimenti è la sfumatura Alba che dice "manca ancora". Il colore non è mai l'unico segnale: accanto c'è sempre il valore.
 */
@Composable
fun MiniBar(fraction: Float, modifier: Modifier = Modifier, reached: Boolean = false) {
    val track = PlateauTheme.extras.glassChip
    val g1 = PlateauTheme.extras.glow1
    val p = MaterialTheme.colorScheme.primary
    val ok = PlateauTheme.extras.progressText
    Canvas(modifier.width(Size.sparkWidth).height(Spacing.xs + Spacing.xxs)) {
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
        val fill = size.copy(width = size.width * fraction.coerceIn(0f, 1f))
        drawRoundRect(track, cornerRadius = r)
        if (reached) drawRoundRect(ok, size = fill, cornerRadius = r)
        else drawRoundRect(Brush.horizontalGradient(listOf(g1, p)), size = fill, cornerRadius = r)
    }
}
