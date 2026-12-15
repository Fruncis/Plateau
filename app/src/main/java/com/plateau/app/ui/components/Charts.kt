package com.plateau.app.ui.components

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.onClick
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import com.plateau.app.ui.theme.PillShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as GeoSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import com.plateau.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

private val DayLabels = listOf("L", "M", "M", "G", "V", "S", "D")

/** Linea di tendenza piccola con il punto finale evidenziato. */
@Composable
fun Sparkline(values: List<Float>, modifier: Modifier = Modifier, contentDescription: String? = null) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(
        modifier
            .size(Size.sparkWidth, Size.sparkHeight)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier),
    ) {
        if (values.size < 2) return@Canvas
        val pad = Size.dot.toPx() / 2.5f
        val mn = values.min(); val mx = values.max(); val span = (mx - mn).takeIf { it > 0f } ?: 1f
        val pts = values.mapIndexed { i, v ->
            Offset(pad + i * (size.width - 2 * pad) / (values.size - 1), size.height - pad - (v - mn) / span * (size.height - 2 * pad))
        }
        val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
        val w = Size.hairline.toPx() * 2
        drawPath(path, color, style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, radius = w * 1.5f, center = pts.last())
    }
}

/**
 * Grafico di tendenza grande (e1RM in Progressi): linea in `accentText` con un velo sfumato sotto.
 * Alla prima apparizione la linea si disegna da sinistra a destra (500 ms, decelerate), una volta sola.
 * Trascinando il dito si sceglie un punto ([onSelect] riceve l'indice, null quando il dito si alza):
 * compaiono una riga verticale e il pallino sul valore. Toccare un punto fa lo stesso.
 */
@Composable
fun TrendChart(
    values: List<Float>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val line = PlateauTheme.extras.accentText
    val primary = MaterialTheme.colorScheme.primary
    val guide = MaterialTheme.colorScheme.outline
    val dotRing = MaterialTheme.colorScheme.surface
    val reduced = rememberReducedMotion()
    var played by rememberSaveable { mutableStateOf(false) }
    val draw = remember { Animatable(if (reduced || played) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduced || played) return@LaunchedEffect
        draw.animateTo(1f, tween(Motion.Duration.extraLong, easing = Motion.Easing.decelerate))
        played = true
    }
    fun indexAt(x: Float, width: Float) =
        if (values.size < 2) null else ((x / width) * (values.size - 1)).roundToInt().coerceIn(0, values.lastIndex)

    Canvas(
        modifier
            .fillMaxWidth()
            .height(Size.trendChart)
            .pointerInput(values.size) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> onSelect(indexAt(o.x, size.width.toFloat())) },
                    onDragEnd = { onSelect(null) },
                    onDragCancel = { onSelect(null) },
                ) { change, _ -> onSelect(indexAt(change.position.x, size.width.toFloat())) }
            }
            .pointerInput(values.size) { detectTapGestures { o -> onSelect(indexAt(o.x, size.width.toFloat())) } }
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier),
    ) {
        if (values.size < 2) return@Canvas
        val pad = Size.dot.toPx()
        val mn = values.min(); val mx = values.max(); val span = (mx - mn).takeIf { it > 0f } ?: 1f
        val pts = values.mapIndexed { i, v ->
            Offset(i * size.width / (values.size - 1), size.height - pad - (v - mn) / span * (size.height - 2 * pad))
        }
        val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
        val area = Path().apply { addPath(path); lineTo(pts.last().x, size.height); lineTo(pts[0].x, size.height); close() }
        val w = Size.hairline.toPx() * 2.5f
        clipRect(right = size.width * draw.value) {
            drawPath(area, Brush.verticalGradient(listOf(primary.copy(alpha = 0.22f), primary.copy(alpha = 0f))))
            drawPath(path, line, style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        val focus = selected ?: if (draw.value >= 1f) values.lastIndex else null
        if (focus != null) {
            val p = pts[focus]
            if (selected != null) drawLine(guide, Offset(p.x, 0f), Offset(p.x, size.height), Size.hairline.toPx())
            drawCircle(dotRing, radius = w * 2.4f, center = p)
            drawCircle(line, radius = w * 1.6f, center = p)
        }
    }
}

/**
 * Barre a pillola del volume, una per giorno. Il giorno [highlight] ha la sfumatura del brand.
 * Crescono dal basso alla prima apparizione (500 ms, decelerate).
 */
@Composable
/**
 * Barre del volume. Con [onSelect] si possono toccare o scorrere col dito: la barra [selected] è piena, le altre
 * tenui; [descriptions] dà a ogni barra il testo per TalkBack.
 */
fun VolumeBars(
    values: List<Float>,
    highlight: Int,
    modifier: Modifier = Modifier,
    labels: List<String> = DayLabels,
    selected: Int = highlight,
    onSelect: ((Int) -> Unit)? = null,
    descriptions: List<String> = emptyList(),
) {
    val primary = MaterialTheme.colorScheme.primary
    val glow1 = PlateauTheme.extras.glow1
    val reduced = rememberReducedMotion()
    val grow = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduced) grow.animateTo(1f, tween(Motion.Duration.extraLong, easing = Motion.Easing.decelerate)) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        val pick = Modifier.then(
            if (onSelect == null) Modifier
            else Modifier.pointerInput(values.size) {
                fun indexAt(x: Float) = ((x / size.width) * values.size).toInt().coerceIn(0, values.lastIndex)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    onSelect(indexAt(down.position.x))
                    do {
                        val event = awaitPointerEvent()
                        event.changes.firstOrNull()?.let { if (it.pressed) onSelect(indexAt(it.position.x)) }
                    } while (event.changes.any { it.pressed })
                }
            }
        )
        Box(pick) {
        Canvas(Modifier.fillMaxWidth().height(Size.chartHeight)) {
            val gap = Spacing.sm.toPx()
            val slot = (size.width - gap * (values.size - 1)) / values.size
            val bw = slot * 0.62f // barre più snelle dello slot: si leggono come colonne, non come pillole
            values.forEachIndexed { i, raw ->
                val v = raw.coerceIn(0f, 1f)
                val h = max(v, 0.06f) * size.height * grow.value
                val left = i * (slot + gap) + (slot - bw) / 2
                val top = size.height - h
                val brush = if (i == selected) Brush.verticalGradient(listOf(glow1, primary), startY = top, endY = size.height)
                else Brush.verticalGradient(listOf(primary.copy(alpha = if (v == 0f) 0.1f else 0.22f), primary.copy(alpha = if (v == 0f) 0.1f else 0.22f)))
                // raggio fisso (non metà larghezza): i valori bassi restano barre basse invece di diventare macchie tonde
                val r = minOf(bw / 2, Spacing.sm.toPx(), h / 2)
                drawRoundRect(brush, Offset(left, top), GeoSize(bw, h), CornerRadius(r))
            }
        }
        // ogni barra è un elemento per TalkBack, selezionabile
        if (onSelect != null) Row(Modifier.matchParentSize()) {
            values.indices.forEach { i ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().semantics {
                        descriptions.getOrNull(i)?.let { contentDescription = it }
                        this.selected = i == selected
                        onClick { onSelect(i); true }
                    },
                )
            }
        }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            labels.forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
        }
    }
}

/**
 * Anelli della settimana: uno per giorno, pieno quanto il volume fatto (0..1).
 * Si disegnano da zero uno dopo l'altro (500 ms, +40 ms) solo la prima volta che la schermata appare.
 */
@Composable
fun WeekRings(
    values: List<Float>,
    todayIndex: Int,
    modifier: Modifier = Modifier,
    selectedIndex: Int = todayIndex,
    onSelect: ((Int) -> Unit)? = null,
) {
    val extras = PlateauTheme.extras
    val primary = MaterialTheme.colorScheme.primary
    val primaryText = extras.accentText
    val reduced = rememberReducedMotion()
    var played by rememberSaveable { mutableStateOf(false) }
    val anims = remember { values.map { Animatable(if (reduced || played) 1f else 0f) } }
    LaunchedEffect(Unit) {
        if (reduced || played) return@LaunchedEffect
        anims.forEachIndexed { i, a -> launch { delay(i * 40L); a.animateTo(1f, tween(Motion.Duration.extraLong, easing = Motion.Easing.decelerate)) } }
        played = true
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        values.forEachIndexed { i, v ->
            val label = DayLabels.getOrElse(i) { "" }
            val selected = i == selectedIndex
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                modifier = Modifier
                    .then(if (onSelect != null) Modifier.clip(PillShape).clickable(role = Role.Tab) { onSelect(i) } else Modifier)
                    .padding(Spacing.xxs)
                    .semantics {
                        contentDescription = "$label: ${(v * 100).toInt()}% del volume"
                        this.selected = selected
                    },
            ) {
                Canvas(Modifier.size(Size.weekRing)) {
                    val sw = Size.weekRingStroke.toPx()
                    val inset = sw / 2
                    val arcSize = GeoSize(size.width - sw, size.height - sw)
                    drawArc(extras.glassChip, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(sw))
                    val sweep = 360f * v.coerceIn(0f, 1f) * anims[i].value
                    if (sweep > 0f) drawArc(
                        Brush.linearGradient(listOf(extras.glow1, primary, extras.glow2)),
                        -90f, sweep, false, Offset(inset, inset), arcSize, style = Stroke(sw, cap = StrokeCap.Round),
                    )
                }
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (i == todayIndex || selected) FontWeight.Bold else FontWeight.Normal),
                    color = if (selected) primaryText else if (i == todayIndex) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // pallino sotto il giorno selezionato
                Canvas(Modifier.size(Spacing.xs)) { if (selected) drawCircle(primary) }
            }
        }
    }
}

/**
 * Anello del timer di recupero: si svuota a velocità costante, negli ultimi 3 secondi pulsa una volta al secondo
 * (scala 1.06), a zero diventa verde.
 */
@Composable
fun RestTimerRing(remainingSec: Int, totalSec: Int, modifier: Modifier = Modifier) {
    val extras = PlateauTheme.extras
    val primary = MaterialTheme.colorScheme.primary
    val reduced = rememberReducedMotion()
    val fraction by animateFloatAsState(
        if (totalSec <= 0) 0f else remainingSec / totalSec.toFloat(),
        tween(if (reduced) 0 else 1000, easing = LinearEasing), label = "timer",
    )
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(remainingSec) {
        if (!reduced && remainingSec in 1..3) { pulse.animateTo(1.06f, tween(Motion.Duration.short)); pulse.animateTo(1f, Motion.settle()) }
    }
    val finished = totalSec > 0 && remainingSec <= 0
    Canvas(modifier.size(Size.timerRing).graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }) {
        val sw = Size.timerRingStroke.toPx()
        val inset = sw / 2
        val arcSize = GeoSize(size.width - sw, size.height - sw)
        drawArc(if (finished) extras.progress else extras.glassChip, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(sw))
        if (!finished && totalSec > 0) drawArc(
            Brush.linearGradient(listOf(extras.glow1, primary, extras.glow2)),
            -90f, 360f * fraction, false, Offset(inset, inset), arcSize, style = Stroke(sw, cap = StrokeCap.Round),
        )
    }
}
