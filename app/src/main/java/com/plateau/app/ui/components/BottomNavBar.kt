package com.plateau.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.navigation.Destination
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.PillShape
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import com.plateau.app.ui.theme.pressScale
import com.plateau.app.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/** Voci della tab bar. La Sessione non c'è: si apre a tutto schermo da "Inizia allenamento". */
val TabDestinations = listOf(
    Destination.Home, Destination.Plans, Destination.Progress,
    Destination.Photo, Destination.Profile,
)

/**
 * Velo dietro la tab bar: lo sfondo della schermata sale da trasparente a pieno, così le liste che scorrono
 * sfumano prima di arrivare alle icone invece di passarci sotto. Mettilo sotto [BottomNavBar], della stessa altezza.
 */
@Composable
fun TabBarScrim(modifier: Modifier = Modifier) {
    val bg = MaterialTheme.colorScheme.background
    Box(
        modifier.background(
            Brush.verticalGradient(0f to bg.copy(alpha = 0f), 0.4f to bg.copy(alpha = 0.88f), 0.7f to bg),
        ),
    )
}

/**
 * Tab bar flottante: pillola di vetro traslucido con un cerchio velato per voce.
 * La voce attiva è indicata dall'orb del brand, una sola pallina che rotola da una voce all'altra:
 * durante lo spostamento si allunga nella direzione del moto e si schiaccia un poco, poi si posa con una molla.
 * Ogni icona ha una micro-animazione propria quando diventa attiva (vedi [tabIconMotion]).
 *
 * Va messa UNA volta sola sopra il NavHost (non dentro le schermate), così l'orb ricorda da dove parte.
 */
@Composable
fun BottomNavBar(
    currentDestination: Destination,
    onDestinationClick: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = PlateauTheme.extras
    val reduced = rememberReducedMotion()
    val selectedIndex = TabDestinations.indexOf(currentDestination).coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .padding(horizontal = Spacing.lg, vertical = Spacing.md)
            .fillMaxWidth()
            .height(Size.tabBarPill)
            .shadow(
                elevation = Size.glowLarge,
                shape = PillShape,
                ambientColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f),
                spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
            )
            .clip(PillShape)
            .background(extras.glass)
            .border(Size.hairline, extras.glassBorder, PillShape)
            .padding(horizontal = Spacing.sm),
    ) {
        // Centri delle voci con Arrangement.SpaceEvenly
        val n = TabDestinations.size
        val item = Size.tabBarItem
        val gap = (maxWidth - item * n) / (n + 1)
        fun leftOf(i: Int): Dp = gap * (i + 1) + item * i

        // Orb che rotola: posizione con molla, allungamento dalla velocità
        val x = remember { Animatable(leftOf(selectedIndex), Dp.VectorConverter) }
        LaunchedEffect(selectedIndex, maxWidth) {
            val target = leftOf(selectedIndex)
            if (reduced) x.snapTo(target)
            else x.animateTo(target, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
        }
        val speed = abs(x.velocity.value)                // dp/s
        val stretch = min(speed / 900f, 0.45f)           // 0 fermo .. 0.45 alla massima velocità
        val direction = if (x.velocity.value >= 0f) 1f else -1f
        TabOrb(
            modifier = Modifier
                .offset(x = x.value)
                .size(item)
                .align(Alignment.CenterStart)
                .graphicsLayer {
                    scaleX = 1f + stretch
                    scaleY = 1f - stretch * 0.35f
                    // si allunga "dietro" al moto, come una scia
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (direction > 0) 0.75f else 0.25f, 0.5f)
                },
            highlightShift = direction * stretch,
        )

        Row(
            modifier = Modifier.fillMaxSize().selectableGroup(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TabDestinations.forEach { destination ->
                NavItem(
                    destination = destination,
                    selected = currentDestination == destination,
                    reduced = reduced,
                    onClick = { onDestinationClick(destination) },
                )
            }
        }
    }
}

/** L'orb del brand (come nel logo): luce in alto a sinistra che scivola un poco con il movimento. */
@Composable
private fun TabOrb(modifier: Modifier, highlightShift: Float) {
    val extras = PlateauTheme.extras
    val primary = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val r = size.minDimension / 2f
        drawCircle(
            brush = Brush.radialGradient(
                0f to lerp(extras.glow1, Color.White, 0.9f), 0.25f to extras.glow1, 0.7f to primary, 1f to extras.glow2,
                center = Offset(size.width * (0.36f - highlightShift * 0.3f), size.height * 0.32f),
                radius = r * 1.5f,
            ),
            radius = r,
        )
    }
}

@Composable
private fun NavItem(destination: Destination, selected: Boolean, reduced: Boolean, onClick: () -> Unit) {
    val extras = PlateauTheme.extras
    // Il cerchio velato sparisce sotto l'orb quando la voce è attiva
    val chip by animateColorAsState(if (selected) Color.Transparent else extras.glassChip, Motion.standard(), label = "tabChip")
    val fg by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        Motion.standard(), label = "tabFg",
    )

    // t va da 0 a 1 ogni volta che la voce diventa attiva (non alla prima composizione)
    val t = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(selected) {
        if (first) { first = false; return@LaunchedEffect }
        if (selected && !reduced) {
            t.snapTo(0f)
            t.animateTo(1f, tween(durationMillis = 560, easing = Motion.Easing.standard))
        } else {
            // tab lasciata a metà animazione (cambi veloci): l'icona torna dritta invece di restare girata
            t.snapTo(1f)
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val density = LocalDensity.current

    Box(
        modifier = Modifier
            .size(Size.tabBarItem)
            .pressScale(interaction, pressedScale = 0.92f)
            .clip(PillShape)
            .background(chip)
            .selectable(selected = selected, interactionSource = interaction, indication = null, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = destination.icon(),
            contentDescription = destination.label,
            tint = fg,
            modifier = Modifier
                .size(Size.icon)
                .graphicsLayer { tabIconMotion(destination, t.value, with(density) { Size.hairline.toPx() }) },
        )
    }
}

/** Onda smorzata: oscilla `cycles` volte e si spegne a t = 1. */
private fun wave(t: Float, cycles: Float) = sin(2f * PI.toFloat() * cycles * t) * (1f - t)

/**
 * Micro-animazione di ogni icona quando la sua tab diventa attiva. A t = 1 ogni trasformazione è neutra.
 * - Oggi: due saltelli che si spengono
 * - Sessione: il manubrio oscilla come sollevato
 * - Schede: la pagina gira su se stessa
 * - Scopri: la lente fa un giro di ricerca e si ingrandisce
 * - Progressi: la freccia scatta in diagonale verso l'alto
 * - Foto: otturatore (si chiude e si riapre)
 */
private fun androidx.compose.ui.graphics.GraphicsLayerScope.tabIconMotion(d: Destination, t: Float, dp: Float) {
    if (t >= 1f) return
    when (d) {
        Destination.Home -> translationY = -abs(sin(2f * PI.toFloat() * t)) * (1f - t) * 6f * dp
        Destination.Session -> rotationZ = 20f * wave(t, 2f)
        Destination.Plans -> rotationY = 360f * t
        Destination.Discover -> { rotationZ = -40f * (1f - t); val s = 1f + 0.18f * sin(PI.toFloat() * t); scaleX = s; scaleY = s }
        Destination.Progress -> { translationX = 4f * dp * wave(t, 1.5f); translationY = -4f * dp * wave(t, 1.5f) }
        Destination.Photo -> { val s = 1f - 0.28f * wave(t, 1f); scaleX = s; scaleY = s }
        else -> Unit
    }
}

private fun Destination.icon(): ImageVector = when (this) {
    Destination.Home -> PlateauIcons.Home
    Destination.Session -> PlateauIcons.Lift
    Destination.Plans -> PlateauIcons.Plan
    Destination.Discover -> PlateauIcons.Search
    Destination.Progress -> PlateauIcons.Trend
    Destination.Photo -> PlateauIcons.Camera
    Destination.Profile -> PlateauIcons.User
    else -> PlateauIcons.Plan
}

@Composable
private fun NavSample() = GlowBackdrop {
    var current by remember { mutableStateOf<Destination>(Destination.Home) }
    BottomNavBar(current, onDestinationClick = { current = it }, modifier = Modifier.align(Alignment.BottomCenter))
}

@Preview(name = "Scuro", widthDp = 400, heightDp = 200) @Composable private fun NavDarkPreview() = PlateauTheme(darkTheme = true) { NavSample() }
@Preview(name = "Chiaro", widthDp = 400, heightDp = 200) @Composable private fun NavLightPreview() = PlateauTheme(darkTheme = false) { NavSample() }
