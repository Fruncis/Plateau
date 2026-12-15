package com.plateau.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.plateau.app.ui.theme.NumberDisplay
import com.plateau.app.ui.theme.NumberLarge
import com.plateau.app.ui.theme.NumberWheel
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val VISIBLE = 5
private const val SIDE = VISIBLE / 2

/** Indice del valore più vicino a [value]; fuori intervallo resta sul primo o sull'ultimo. */
fun nearestIndex(values: List<Int>, value: Int): Int =
    values.indices.minByOrNull { abs(values[it] - value) } ?: 0

/**
 * Rotella tipo sveglia: 5 righe, quella al centro è il valore scelto. Si scorre e si ferma su una riga.
 * [cyclic]: dopo l'ultimo valore ricomincia dal primo (ore e minuti), come la sveglia del telefono.
 * Con TalkBack è un cursore: scorri su e giù con i gesti di regolazione.
 */
@Composable
fun WheelPicker(
    values: List<Int>,
    selected: Int,
    onSelected: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    format: (Int) -> String = { it.toString() },
    cyclic: Boolean = false,
    width: Dp = Size.wheelRow * 2,
) {
    val size = values.size
    // ciclica: tante copie e si parte da quella in mezzo, così si scorre a lungo in tutte e due le direzioni
    val count = if (cyclic) size * 1_000 else size
    val base = if (cyclic) size * 500 else 0
    val selectedIndex = nearestIndex(values, selected)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = base + selectedIndex)
    val fling = rememberSnapFlingBehavior(state, SnapPosition.Center)
    val rowPx = with(LocalDensity.current) { Size.wheelRow.toPx() }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val pick by rememberUpdatedState(onSelected)
    val current by rememberUpdatedState(values[selectedIndex])

    // con il margine di 2 righe sopra, la riga al centro è la prima visibile (o la successiva, oltre metà riga)
    val centered by remember {
        derivedStateOf { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > rowPx / 2) 1 else 0 }
    }
    LaunchedEffect(state) {
        snapshotFlow { centered }.distinctUntilChanged().collect { i ->
            val v = values[i.mod(size)]
            if (v != current) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                pick(v)
            }
        }
    }
    // valore cambiato da fuori (o da TalkBack): la rotella lo raggiunge
    LaunchedEffect(selectedIndex) {
        if (centered.mod(size) != selectedIndex && !state.isScrollInProgress) {
            state.scrollToItem(centered - centered.mod(size) + selectedIndex)
        }
    }

    Box(
        modifier
            .width(width)
            .height(Size.wheelRow * VISIBLE)
            .semantics {
                contentDescription = label
                stateDescription = format(values[selectedIndex])
                progressBarRangeInfo = ProgressBarRangeInfo(selectedIndex.toFloat(), 0f..(size - 1).toFloat(), steps = (size - 2).coerceAtLeast(0))
                setProgress { target ->
                    val i = target.roundToInt().coerceIn(0, size - 1)
                    pick(values[i])
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // fascia dietro il valore scelto
        Box(Modifier.fillMaxWidth().height(Size.wheelRow).background(PlateauTheme.extras.glassChip, MaterialTheme.shapes.medium))
        LazyColumn(
            state = state,
            flingBehavior = fling,
            contentPadding = PaddingValues(vertical = Size.wheelRow * SIDE),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(count) { i ->
                val d = abs(i - centered)
                val style = when (d) { 0 -> NumberWheel; 1 -> NumberDisplay; else -> NumberLarge }
                val alpha = when (d) { 0 -> 1f; 1 -> 0.45f; else -> 0.2f }
                Box(
                    Modifier.fillMaxWidth().height(Size.wheelRow).clickable(enabled = d in 1..SIDE) {
                        scope.launch { state.animateScrollBy((i - centered) * rowPx) }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        format(values[i.mod(size)]), style = style, textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.alpha(alpha),
                    )
                }
            }
        }
    }
}

/** Ore e minuti (minuti a passi di 5) per i promemoria: [minuteOfDay] da 0 a 1439. */
@Composable
fun TimeWheels(minuteOfDay: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val hours = remember { (0..23).toList() }
    val minutes = remember { (0..55 step 5).toList() }
    val two: (Int) -> String = { "%02d".format(it) }
    val h = minuteOfDay / 60
    val m = minutes[nearestIndex(minutes, minuteOfDay % 60)]
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        WheelPicker(hours, h, { onChange(it * 60 + m) }, label = "Ore", format = two, cyclic = true)
        Text(":", style = NumberWheel, color = MaterialTheme.colorScheme.onSurface)
        WheelPicker(minutes, m, { onChange(h * 60 + it) }, label = "Minuti", format = two, cyclic = true)
    }
}

/** Anno di nascita sulla rotella: parte dall'anno salvato o, se manca, da [currentYear] − 30. */
@Composable
fun BirthYearWheel(year: Int?, range: IntRange, currentYear: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val years = remember(range) { range.toList() }
    val shown = years[nearestIndex(years, year ?: (currentYear - 30))]
    val report by rememberUpdatedState(onChange)
    // un anno mancante o fuori intervallo diventa quello mostrato: niente valore nascosto diverso da quello visto
    LaunchedEffect(year, shown) { if (year != shown) report(shown) }
    WheelPicker(years, shown, onChange, label = "Anno di nascita", modifier = modifier, width = Size.wheelRow * 3)
}

@Composable
private fun WheelSamples() = Column(
    Modifier.background(MaterialTheme.colorScheme.background).padding(Spacing.lg),
    verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    var minute by rememberSaveable { mutableIntStateOf(8 * 60) }
    TimeWheels(minute, { minute = it })
    BirthYearWheel(1995, 1930..2012, 2026, {})
}

@Preview(name = "Rotelle chiaro")
@Composable
private fun WheelLightPreview() = PlateauTheme(darkTheme = false) { WheelSamples() }

@Preview(name = "Rotelle scuro")
@Composable
private fun WheelDarkPreview() = PlateauTheme(darkTheme = true) { WheelSamples() }
