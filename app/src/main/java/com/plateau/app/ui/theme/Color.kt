package com.plateau.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Palette grezza del brand ("Alba in quota"). Non usarla nelle schermate: usa MaterialTheme.colorScheme e PlateauTheme.extras. */
internal object Brand {
    // Alone e azione
    val Peach = Color(0xFFFFB36B)   // glow1
    val Rose = Color(0xFFFF5FA2)    // glow2
    val Lilac = Color(0xFFA98BFF)   // glow3
    val Ember = Color(0xFFFF6A2B)   // primary
    val EmberInk = Color(0xFF9E421B) // primary usato come testo su chiaro
    val Mint = Color(0xFF2DBE8C)    // progress
    val MintInk = Color(0xFF17744D)

    // Neutri chiari
    val Dawn = Color(0xFFFBF7F3)
    val White = Color(0xFFFFFFFF)
    val Blush = Color(0xFFEFE6DF)
    val Clay = Color(0xFF6E6460)
    val Cocoa = Color(0xFF1B1613)

    // Neutri scuri
    val Night = Color(0xFF121216)
    val Graphite = Color(0xFF1D1D25)
    val Slate = Color(0xFF2A2A34)
    val Haze = Color(0xFFA9A3AE)
    val Bone = Color(0xFFF6F2EE)
    val Ink = Color(0xFF1A1210)     // contenuto sopra Ember
}

val PlateauDarkColors = darkColorScheme(
    primary = Brand.Ember, onPrimary = Brand.Ink,
    secondary = Brand.Mint, onSecondary = Brand.Ink,
    background = Brand.Night, onBackground = Brand.Bone,
    surface = Brand.Graphite, onSurface = Brand.Bone,
    surfaceVariant = Brand.Slate, onSurfaceVariant = Brand.Haze,
    outline = Brand.Slate, outlineVariant = Brand.Slate,
)

val PlateauLightColors = lightColorScheme(
    primary = Brand.Ember, onPrimary = Brand.Ink,
    secondary = Brand.Mint, onSecondary = Brand.Ink,
    background = Brand.Dawn, onBackground = Brand.Cocoa,
    surface = Brand.White, onSurface = Brand.Cocoa,
    surfaceVariant = Brand.Blush, onSurfaceVariant = Brand.Clay,
    outline = Brand.Blush, outlineVariant = Brand.Blush,
)

/** Colori semantici e materiali che Material non prevede. */
@Immutable
data class PlateauExtras(
    val progress: Color,     // riempimenti: serie completate, indicatori positivi
    val onProgress: Color,   // contenuto sopra "progress"
    val progressText: Color, // testo/numeri positivi (record, +kg), leggibile nel tema
    val accentText: Color,   // arancione usato COME TESTO (serie in corso, parole chiave)
    val glow1: Color,        // aloni sfumati dello sfondo (GlowBackdrop) e dell'orb
    val glow2: Color,
    val glow3: Color,
    val glowAlpha: Float,    // opacità degli aloni: più bassa al buio
    val glass: Color,        // superficie di vetro (tab bar, card sopra gli aloni)
    val glassBorder: Color,  // bordo da 1 dp del vetro
    val glassChip: Color,    // cerchi inattivi dentro il vetro
    val chartProgress: Color, // segni grafici dei dati (arco, linea, barre): contrasto >= 3:1 sulla superficie
)

internal val DarkExtras = PlateauExtras(
    progress = Brand.Mint, onProgress = Brand.Ink, progressText = Brand.Mint, accentText = Brand.Ember,
    glow1 = Brand.Peach, glow2 = Brand.Rose, glow3 = Brand.Lilac, glowAlpha = 0.34f,
    glass = Color(0xB81E1E26), glassBorder = Color(0x17FFFFFF), glassChip = Color(0x14FFFFFF),
    chartProgress = Brand.Mint,
)
internal val LightExtras = PlateauExtras(
    progress = Brand.Mint, onProgress = Brand.Ink, progressText = Brand.MintInk, accentText = Brand.EmberInk,
    glow1 = Brand.Peach, glow2 = Brand.Rose, glow3 = Brand.Lilac, glowAlpha = 0.6f,
    glass = Color(0xB8FFFFFF), glassBorder = Color(0xD9FFFFFF), glassChip = Color(0x0F1B1613),
    chartProgress = Brand.MintInk,
)
