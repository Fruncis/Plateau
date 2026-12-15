package com.plateau.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.withStyle
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.NumberLarge
import com.plateau.app.ui.theme.NumberMedium
import com.plateau.app.ui.theme.PillShape
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import com.plateau.app.ui.theme.rememberReducedMotion
import com.plateau.app.ui.theme.rememberShake
import com.plateau.app.ui.theme.shake
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

enum class SetState { Done, Current, Upcoming }

/**
 * Riga di una serie: numero, kg, reps, check. Completata = attenuata con il check verde (pop all'arrivo),
 * corrente = bordo e bagliore d'accento con numeri grandi, prossima = grigia.
 */
@Composable
fun SetRow(index: Int, weightKg: Double, reps: Int, state: SetState, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val primary = MaterialTheme.colorScheme.primary
    val extras = PlateauTheme.extras
    val current = state == SetState.Current
    val rowAlpha by animateFloatAsState(if (state == SetState.Done) 0.6f else 1f, Motion.standard(), label = "setAlpha")
    val border by animateColorAsState(if (current) primary else extras.glassBorder, Motion.standard(), label = "setBorder")
    val textColor = if (state == SetState.Upcoming) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    val numberStyle = if (current) NumberLarge else NumberMedium
    val shape = MaterialTheme.shapes.small

    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = Size.setRowMin)
            .alpha(rowAlpha)
            .then(if (current) Modifier.shadow(Size.glow, shape, ambientColor = primary.copy(alpha = 0.2f), spotColor = primary.copy(alpha = 0.5f)) else Modifier)
            .clip(shape)
            .background(extras.glass)
            .border(Size.hairline, border, shape)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            .semantics(mergeDescendants = true) {
                contentDescription = "Serie $index, ${weightKg.it()} chili per $reps ripetizioni, " +
                    when (state) { SetState.Done -> "completata"; SetState.Current -> "in corso"; SetState.Upcoming -> "da fare" }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            "$index",
            style = MaterialTheme.typography.titleSmall,
            color = if (current) extras.accentText else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(Size.check),
        )
        Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            RollingNumber(weightKg, weightKg.it(), numberStyle, textColor)
            Text("kg", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            RollingNumber(reps.toDouble(), "$reps", numberStyle, textColor)
            Text("reps", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        CheckMark(done = state == SetState.Done, reduced = reduced)
    }
}

/** Il check si riempie con un pop (una volta sola, alla conferma). */
@Composable
private fun CheckMark(done: Boolean, reduced: Boolean) {
    val extras = PlateauTheme.extras
    val scale = remember { Animatable(if (done) 1f else 0f) }
    LaunchedEffect(done) {
        if (!done) scale.snapTo(0f)
        else if (reduced) scale.snapTo(1f)
        else if (scale.value < 1f) { scale.snapTo(0f); scale.animateTo(1f, Motion.pop()) }
    }
    Box(Modifier.size(Size.check), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(Size.check)
                .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
                .background(extras.progress, PillShape),
            contentAlignment = Alignment.Center,
        ) { Icon(PlateauIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(Size.iconSmall)) }
    }
}

/**
 * Correzione rapida di un valore della serie corrente: − valore unità +.
 * Con [canMinus] o [canPlus] = false il valore è al limite: premere il tasto fa oscillare lo stepper e vibra (errore di inserimento).
 */
@Composable
fun ValueStepper(
    value: Double,
    text: String,
    unit: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusLabel: String,
    plusLabel: String,
    modifier: Modifier = Modifier,
    canMinus: Boolean = true,
    canPlus: Boolean = true,
) {
    val shake = rememberShake()
    val scope = rememberCoroutineScope()
    Row(
        modifier.shake(shake).glass(PillShape).padding(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        CircleIconButton(PlateauIcons.Minus, minusLabel, onClick = { if (canMinus) onMinus() else scope.launch { shake.shake() } })
        // Valore sopra, unità sotto: entra anche quando lo stepper è stretto (es. "8–10" reps)
        androidx.compose.foundation.layout.Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            RollingNumber(value, text, NumberMedium, MaterialTheme.colorScheme.onSurface)
            Text(unit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        CircleIconButton(PlateauIcons.Plus, plusLabel, onClick = { if (canPlus) onPlus() else scope.launch { shake.shake() } })
    }
}

/**
 * Pannello filtri che sale dal basso (Scopri, Progressi). Sfondo scurito, raggio 32 dp.
 * [fullHeight]: si apre già alla sua altezza piena, così un trascinamento verso l'alto va al contenuto
 * (le rotelle) invece di allargare il pannello.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(title: String, onDismiss: () -> Unit, fullHeight: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = fullHeight),
        shape = MaterialTheme.shapes.extraLarge,
        // Fondo dello sfondo (non bianco pieno): il vetro dei campi e dei bottoni resta visibile
        containerColor = MaterialTheme.colorScheme.background,
        scrimColor = Color.Black.copy(alpha = 0.32f),
    ) {
        androidx.compose.foundation.layout.Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.xxxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            content()
        }
    }
}
