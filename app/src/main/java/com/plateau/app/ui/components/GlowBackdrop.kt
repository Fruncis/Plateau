package com.plateau.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.plateau.app.ui.theme.PlateauTheme

/**
 * L'ora del giorno di ogni schermata: stessi tre aloni del brand (glow1 albicocca, glow2 rosa, glow3 lilla),
 * ma composti in modo diverso, così ogni tab ha la sua luce senza uscire dalla palette Alba.
 */
enum class GlowMood {
    /** Oggi: alba calda, l'albicocca sale da sinistra. */
    Dawn,
    /** Schede: luce di giorno, aloni più chiari e lontani dal testo. */
    Day,
    /** Scopri: tramonto, il rosa domina in alto a destra. */
    Dusk,
    /** Progressi: sera, il lilla in alto, un filo di rosa in basso. */
    Evening,
    /** Foto: luce da studio, quasi neutra, per giudicare le foto senza dominanti di colore. */
    Studio,
}

/** Un alone: quale colore (0..2), centro e raggio in frazioni della larghezza, peso dell'opacità. */
private data class Glow(val color: Int, val cx: Float, val cy: Float, val r: Float, val weight: Float = 1f)

private fun GlowMood.glows(): List<Glow> = when (this) {
    GlowMood.Dawn -> listOf(Glow(0, 0.05f, 0.18f, 0.75f), Glow(1, 0.95f, 0.30f, 0.70f), Glow(2, 0.50f, 0.55f, 0.60f))
    GlowMood.Day -> listOf(Glow(0, 0.95f, 0.04f, 0.65f, 0.7f), Glow(2, 0.0f, 0.70f, 0.70f, 0.55f), Glow(1, 1.0f, 0.95f, 0.55f, 0.4f))
    GlowMood.Dusk -> listOf(Glow(1, 0.90f, 0.10f, 0.85f), Glow(0, 0.0f, 0.05f, 0.45f, 0.7f), Glow(2, 0.25f, 0.60f, 0.65f, 0.8f))
    GlowMood.Evening -> listOf(Glow(2, 0.55f, 0.02f, 0.85f), Glow(1, 0.95f, 0.85f, 0.60f, 0.7f), Glow(0, 0.0f, 0.40f, 0.40f, 0.45f))
    GlowMood.Studio -> listOf(Glow(0, 0.50f, -0.05f, 0.80f, 0.45f), Glow(2, 0.50f, 1.05f, 0.80f, 0.35f))
}

/**
 * Campo di luce del brand: sfondo della schermata con gli aloni sfumati dietro i contenuti, composti secondo [mood].
 * Usa gradienti radiali già sfumati, non Modifier.blur: costa poco e funziona su tutte le versioni di Android.
 * [breath] (0..1) alza per un momento l'intensità degli aloni: solo per il nuovo record (vedi DESIGN.md, Movimento).
 *
 * Nel tema scuro l'albicocca sul grafite diventa marrone: lì il suo peso scende, e rosa e lilla portano la luce.
 */
@Composable
fun GlowBackdrop(
    modifier: Modifier = Modifier,
    mood: GlowMood = GlowMood.Dawn,
    breath: Float = 0f,
    content: @Composable BoxScope.() -> Unit,
) {
    val extras = PlateauTheme.extras
    val bg = MaterialTheme.colorScheme.background
    val dark = bg.luminance() < 0.5f
    val colors = listOf(extras.glow1, extras.glow2, extras.glow3)
    val glows = mood.glows()
    Box(modifier.fillMaxSize().background(bg)) {
        Canvas(Modifier.matchParentSize()) {
            val boost = 1f + 0.4f * breath.coerceIn(0f, 1f)
            glows.forEach { g ->
                val warmFix = if (dark && g.color == 0) 0.55f else 1f
                val alpha = (extras.glowAlpha * g.weight * warmFix * boost).coerceAtMost(1f)
                val color: Color = colors[g.color]
                val center = Offset(size.width * g.cx, size.height * g.cy)
                val radius = size.width * g.r
                drawCircle(
                    brush = Brush.radialGradient(listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)), center = center, radius = radius),
                    radius = radius,
                    center = center,
                )
            }
        }
        content()
    }
}
