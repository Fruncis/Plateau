package com.plateau.app.ui.theme

import android.provider.Settings
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavBackStackEntry

/**
 * Movimento di Plateau. Regola generale: le cose entrano decelerando (arrivano e si posano, come il masso sul plateau)
 * ed escono accelerando. Usa sempre questi valori, mai durate o curve scritte a mano. Vedi DESIGN.md, sezione "Movimento".
 */
object Motion {
    object Duration {
        const val instant = 100   // cambi di colore minimi, ripple
        const val short = 150     // chip, toggle, numeri che cambiano
        const val medium = 250    // stato delle righe serie, tab attiva, dialog
        const val long = 350      // cambio schermata, bottom sheet
        const val extraLong = 500 // momenti di brand: anelli, splash
        const val count = 600     // numeri che contano fino al valore (record, volume)
        const val stagger = 30    // ritardo tra elementi di una lista che entra
    }

    object Easing {
        val standard: androidx.compose.animation.core.Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
        val decelerate: androidx.compose.animation.core.Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f) // entrate
        val accelerate: androidx.compose.animation.core.Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f) // uscite
        val linear: androidx.compose.animation.core.Easing = LinearEasing // solo timer e progressi continui
    }

    /** Pressione: rapida e quasi senza rimbalzo. */
    fun <T> press() = spring<T>(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium)

    /** "Pop" di conferma (check della serie, record): un piccolo rimbalzo, uno solo. */
    fun <T> pop() = spring<T>(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)

    /** Assestamento senza rimbalzo (indicatori, bordi, posizioni). */
    fun <T> settle() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    fun <T> enter(duration: Int = Duration.medium, delay: Int = 0): FiniteAnimationSpec<T> = tween(duration, delay, Easing.decelerate)
    fun <T> exit(duration: Int = Duration.short): FiniteAnimationSpec<T> = tween(duration, 0, Easing.accelerate)
    fun <T> standard(duration: Int = Duration.medium): FiniteAnimationSpec<T> = tween(duration, 0, Easing.standard)

    // --- Navigazione ---------------------------------------------------------------------------

    /**
     * Tab -> tab: la nuova tab arriva e si posa come il masso (sale di poco, cresce da 0.97, dissolve) mentre la vecchia
     * svanisce. Le due si sovrappongono senza pausa: un vuoto tra uscita ed entrata faceva lampeggiare il fondo.
     */
    val tabEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        fadeIn(tween(Duration.medium, 0, Easing.decelerate)) +
            scaleIn(tween(Duration.long, 0, Easing.decelerate), initialScale = 0.97f) +
            slideInVertically(tween(Duration.long, 0, Easing.decelerate)) { it / 40 }
    }
    val tabExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        fadeOut(tween(Duration.short, 0, Easing.accelerate))
    }

    /** Schermata figlia (dettaglio, import): asse orizzontale, avanti da destra, indietro verso destra. */
    private val axisShift = { full: Int -> (full * 0.12f).toInt() }
    val pushEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        slideInHorizontally(tween(Duration.long, 0, Easing.decelerate), axisShift) + fadeIn(tween(Duration.medium, 50, Easing.decelerate))
    }
    val pushExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        slideOutHorizontally(tween(Duration.long, 0, Easing.accelerate)) { -axisShift(it) } + fadeOut(tween(Duration.short))
    }
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        slideInHorizontally(tween(Duration.long, 0, Easing.decelerate)) { -axisShift(it) } + fadeIn(tween(Duration.medium, 50))
    }
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        slideOutHorizontally(tween(Duration.medium, 0, Easing.accelerate), axisShift) + fadeOut(tween(Duration.short))
    }

    /** Elemento che sale dal basso (bottom sheet, bottone fisso, snackbar). */
    val riseIn: EnterTransition =
        slideInVertically(tween(Duration.long, 0, Easing.decelerate)) { it / 3 } + fadeIn(tween(Duration.medium))
    val sinkOut: ExitTransition =
        slideOutVertically(tween(Duration.medium, 0, Easing.accelerate)) { it / 3 } + fadeOut(tween(Duration.short))

    /** Spostamento verticale di un numero che cambia: sale se aumenta, scende se diminuisce. */
    fun numberShift(increasing: Boolean): (Int) -> Int = { h -> if (increasing) h / 2 else -h / 2 }
}

/**
 * true se l'utente ha disattivato le animazioni di sistema: usa solo dissolvenze brevi e niente rimbalzi.
 * L'impostazione viene riletta ogni volta che l'app torna in primo piano.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    fun read() = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    var reduced by remember { mutableStateOf(read()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) reduced = read() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return reduced
}

/**
 * Lista che appare: l'elemento [index] sale di 8 dp con dissolvenza, in sequenza (30 ms tra uno e l'altro).
 * Solo i primi 6 elementi e solo la prima volta (lo stato sopravvive al ritorno sulla tab): una lista che si apre ogni
 * giorno non deve rifare lo spettacolo. Con movimento ridotto non fa niente.
 */
fun Modifier.staggerIn(index: Int): Modifier = composed {
    val reduced = rememberReducedMotion()
    if (reduced || index >= 6) return@composed this
    var played by rememberSaveable { mutableStateOf(false) }
    val p = remember { Animatable(if (played) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (played) return@LaunchedEffect
        p.animateTo(1f, Motion.enter(Motion.Duration.medium, index * Motion.Duration.stagger))
        played = true
    }
    val shift = with(LocalDensity.current) { Spacing.sm.toPx() }
    graphicsLayer { alpha = p.value; translationY = (1f - p.value) * shift }
}

/**
 * Errore di inserimento: chiama [shake] e l'elemento oscilla 3 volte di 4 dp in 300 ms, con la vibrazione di rifiuto.
 * Con movimento ridotto resta fermo ma vibra (la vibrazione porta l'informazione).
 */
class Shake internal constructor(
    internal val offset: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    private val reduced: Boolean,
    private val view: android.view.View,
) {
    suspend fun shake() {
        view.performHapticFeedback(if (android.os.Build.VERSION.SDK_INT >= 30) android.view.HapticFeedbackConstants.REJECT else android.view.HapticFeedbackConstants.LONG_PRESS)
        if (reduced) return
        offset.animateTo(0f, keyframes {
            durationMillis = 300
            -1f at 50; 1f at 100; -1f at 150; 1f at 200; -0.5f at 250
        })
    }
}

@Composable
fun rememberShake(): Shake {
    val reduced = rememberReducedMotion()
    val view = LocalView.current
    return remember(reduced) { Shake(Animatable(0f), reduced, view) }
}

/** Applica l'oscillazione di [shake] (4 dp a destra e a sinistra). */
fun Modifier.shake(shake: Shake): Modifier = composed {
    val amp = with(LocalDensity.current) { Spacing.xs.toPx() }
    graphicsLayer { translationX = shake.offset.value * amp }
}

/**
 * Respiro degli aloni per il nuovo record: chiama [breathe] e il valore sale a 1 e torna a 0 in [Motion.Duration.count].
 * Da passare a `GlowBackdrop(breath = ...)`. Con movimento ridotto resta a 0.
 */
class Breath internal constructor(internal val value: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>, private val reduced: Boolean) {
    val current: Float get() = value.value
    suspend fun breathe() {
        if (reduced) return
        value.animateTo(1f, tween(Motion.Duration.count / 2, 0, Motion.Easing.decelerate))
        value.animateTo(0f, tween(Motion.Duration.count, 0, Motion.Easing.standard))
    }
}

@Composable
fun rememberBreath(): Breath {
    val reduced = rememberReducedMotion()
    return remember(reduced) { Breath(Animatable(0f), reduced) }
}

/** Rimpicciolisce leggermente l'elemento mentre è premuto (bottoni 0.97, card e righe 0.985). */
fun Modifier.pressScale(interactionSource: InteractionSource, pressedScale: Float = 0.97f): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) pressedScale else 1f, Motion.press(), label = "pressScale")
    graphicsLayer { scaleX = scale; scaleY = scale }
}
