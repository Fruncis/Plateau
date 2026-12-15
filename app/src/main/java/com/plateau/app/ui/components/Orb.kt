package com.plateau.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size

/** Le tre miscele dell'orb. Ember per azioni e record, Dusk per braccia e consigli, Fresh per progresso e recupero. */
enum class OrbTone { Ember, Dusk, Fresh }

@Composable
@ReadOnlyComposable
fun OrbTone.colors(): List<Color> {
    val x = PlateauTheme.extras
    val p = MaterialTheme.colorScheme.primary
    return when (this) {
        // punto luce pieno (non trasparente): sul tema scuro un bianco trasparente lasciava passare il nero e sembrava bruciato
        OrbTone.Ember -> listOf(lerp(x.glow1, Color.White, 0.6f), x.glow1, p, x.glow2)
        OrbTone.Dusk -> listOf(lerp(x.glow3, Color.White, 0.55f), x.glow3, x.glow2, x.glow2)
        OrbTone.Fresh -> listOf(lerp(x.progress, Color.White, 0.55f), x.progress, x.glow3, x.glow3)
    }
}

/** Disegna l'orb sfumato (luce in alto a sinistra) dietro il contenuto. */
@Composable
fun Modifier.orb(tone: OrbTone = OrbTone.Ember): Modifier {
    val c = tone.colors()
    return drawBehind {
        drawCircle(
            brush = Brush.radialGradient(
                0f to c[0], 0.3f to c[1], 0.75f to c[2], 1f to c[3],
                center = Offset(size.width * 0.35f, size.height * 0.3f),
                radius = size.minDimension * 0.85f,
            ),
        )
    }
}

/** Icona bianca dentro un'orb: muscoli, metriche, archivio. */
@Composable
fun OrbIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tone: OrbTone = OrbTone.Ember,
    size: Dp = Size.orb,
    contentDescription: String? = null,
) {
    Box(modifier.size(size).orb(tone), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(size * 0.5f))
    }
}

/** Orb con un numero o una sigla al posto dell'icona (es. i giorni di una scheda archiviata). */
@Composable
fun OrbLabel(text: String, modifier: Modifier = Modifier, tone: OrbTone = OrbTone.Ember, size: Dp = Size.orb) {
    Box(modifier.size(size).orb(tone), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = Color.White)
    }
}

/** Avatar del profilo: orb Ember con l'iniziale, oppure la sagoma se il nome non c'è. */
@Composable
fun ProfileAvatar(initial: String?, modifier: Modifier = Modifier) {
    Box(modifier.size(Size.avatar).orb(OrbTone.Ember), contentAlignment = Alignment.Center) {
        if (initial.isNullOrBlank()) {
            Icon(PlateauIcons.User, contentDescription = "Profilo", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(Size.icon))
        } else {
            Text(initial.take(1).uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

/** Icona e tono dell'orb per un gruppo muscolare del catalogo (id di CatalogSeed). */
fun muscleIcon(muscleId: String): Pair<ImageVector, OrbTone> = when (muscleId) {
    "chest" -> PlateauIcons.Chest to OrbTone.Ember
    "shoulders" -> PlateauIcons.Shoulder to OrbTone.Dusk
    "triceps" -> PlateauIcons.Arm to OrbTone.Fresh
    "back", "rear_delts", "traps", "lower_back" -> PlateauIcons.BackMuscle to OrbTone.Fresh
    "biceps", "forearms" -> PlateauIcons.Arm to OrbTone.Dusk
    "quads" -> PlateauIcons.Leg to OrbTone.Fresh
    "hamstrings", "glutes" -> PlateauIcons.Leg to OrbTone.Dusk
    "calves" -> PlateauIcons.Calf to OrbTone.Ember
    "abs" -> PlateauIcons.Core to OrbTone.Dusk
    else -> PlateauIcons.Lift to OrbTone.Ember
}

/** Nome italiano del gruppo muscolare (stessi nomi di CatalogSeed). */
fun muscleName(muscleId: String): String = when (muscleId) {
    "chest" -> "Petto"; "back" -> "Dorso"; "quads" -> "Quadricipiti"; "hamstrings" -> "Femorali"
    "glutes" -> "Glutei"; "shoulders" -> "Spalle"; "biceps" -> "Bicipiti"; "triceps" -> "Tricipiti"
    "forearms" -> "Avambracci"; "calves" -> "Polpacci"; "abs" -> "Addominali"; "rear_delts" -> "Deltoidi posteriori"
    "traps" -> "Trapezi"; "lower_back" -> "Lombari"
    else -> muscleId.replaceFirstChar { it.uppercase() }
}
