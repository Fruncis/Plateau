package com.plateau.app.ui.plans

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.ui.components.BigStepper
import com.plateau.app.ui.components.ChoiceTile
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.MiniChoices
import com.plateau.app.ui.components.OrbIcon
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.SearchPill
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.ValueStepper
import com.plateau.app.ui.components.muscleIcon
import com.plateau.app.ui.components.muscleName
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.ui.theme.NumberDisplay
import com.plateau.app.ui.theme.NumberMedium
import com.plateau.app.ui.theme.NumberSmall
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

/*
 * Esercizi di una scheda in costruzione. La lista si legge, il foglio si modifica: ogni riga ha sempre la stessa forma
 * (orb del muscolo · nome su tutta la riga · "muscolo · attrezzo" e la prescrizione in cifre a larghezza fissa) e
 * toccandola sale [PrescriptionSheet] con i comandi grandi.
 */

fun equipmentLabel(id: String): String = when (id) {
    "barbell" -> "Bilanciere"; "dumbbell" -> "Manubri"; "machine" -> "Macchina"; "cable" -> "Cavi"
    "bodyweight" -> "Corpo libero"; "band" -> "Elastico"; "" -> ""; else -> id.replaceFirstChar { it.uppercase() }
}

fun repsLabel(min: Int, max: Int): String = if (min == max) "$min" else "$min–$max"

/** 120 → "2:00", 75 → "1:15". */
fun restLabel(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)

/** Durata stimata: 40 s per serie più il recupero (come in Oggi). */
fun estimatedMinutes(sets: Int, restSec: Int): Int = (sets * (restSec + 40) / 60).coerceAtLeast(1)

/**
 * Riga di un esercizio, alta almeno 48 dp. [role]: null = nessuna etichetta; true = "Principale" (multiarticolare,
 * arancio), false = "Complementare" (grigia).
 */
@Composable
fun ExerciseSummaryRow(
    name: String,
    muscleId: String,
    equipment: String,
    sets: Int,
    repsMin: Int,
    repsMax: Int,
    restSec: Int?,
    modifier: Modifier = Modifier,
    role: Boolean? = null,
    isError: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val (icon, tone) = muscleIcon(muscleId)
    val meta = listOf(muscleName(muscleId), equipmentLabel(equipment)).filter { it.isNotBlank() }.joinToString(" · ")
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = Size.setRowMin)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "Modifica $name", onClick = onClick) else Modifier)
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        OrbIcon(icon, tone = tone, size = Size.orbSmall)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            // Il nome ha tutta la larghezza e va a capo: mai tagliato
            Text(name, style = MaterialTheme.typography.titleSmall, color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            // Il ruolo sta accanto al nome; sotto "muscolo · attrezzo" ha tutta la riga, mai tagliato
            if (role != null) RoleTag(role)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text(
                    "$sets × ${repsLabel(repsMin, repsMax)}" + (restSec?.let { " · ${restLabel(it)}" } ?: ""),
                    style = NumberSmall,
                    // la prescrizione da correggere è in rosso
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** "Principale" (multiarticolare, va fatto per primo) o "Complementare". */
@Composable
fun RoleTag(compound: Boolean) {
    val bg = if (compound) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else PlateauTheme.extras.glassChip
    val fg = if (compound) PlateauTheme.extras.accentText else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        (if (compound) "Principale" else "Complementare").uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = fg,
        modifier = Modifier.clip(MaterialTheme.shapes.extraSmall).background(bg).padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
    )
}

/** Intervalli di ripetizioni pronti, con lo scopo. */
private val RepPresets = listOf(Triple(3, 5, "Forza"), Triple(6, 10, "Ipertrofia"), Triple(8, 12, "Ipertrofia"), Triple(12, 15, "Resistenza"))
private val RestOptions = listOf(60, 90, 120, 180)

/**
 * Foglio di modifica a quattro livelli: il risultato in grande ("4 × 6–10"), le due scelte che lo formano (serie,
 * intervallo di ripetizioni), i dettagli più piccoli (recupero), le azioni.
 */
@Composable
fun PrescriptionSheet(
    name: String,
    muscleId: String,
    equipment: String,
    context: String,
    sets: Int,
    repsMin: Int,
    repsMax: Int,
    restSec: Int,
    onChange: (sets: Int, repsMin: Int, repsMax: Int, restSec: Int) -> Unit,
    onReplace: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val presetIndex = RepPresets.indexOfFirst { it.first == repsMin && it.second == repsMax }
    var custom by rememberSaveable(name) { mutableStateOf(presetIndex == -1) }
    val rests = (RestOptions + restSec).distinct().sorted()
    val (icon, tone) = muscleIcon(muscleId)
    FilterSheet(title = name, onDismiss = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            OrbIcon(icon, tone = tone, size = Size.orbSmall)
            Text(
                listOf(muscleName(muscleId), equipmentLabel(equipment), context).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // 1. Il risultato: cambia mentre modifichi
        val accent = MaterialTheme.colorScheme.primary
        Column(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .background(accent.copy(alpha = 0.10f))
                .border(Size.hairline, accent.copy(alpha = 0.3f), MaterialTheme.shapes.small)
                .padding(vertical = Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("$sets × ${repsLabel(repsMin, repsMax)}", style = NumberDisplay, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "${sets * repsMin}–${sets * repsMax} ripetizioni · ≈ ${estimatedMinutes(sets, restSec)} min con il recupero",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        // 2. Le due scelte che lo formano
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text("Serie", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            BigStepper(
                "$sets",
                onMinus = { onChange((sets - 1).coerceAtLeast(1), repsMin, repsMax, restSec) },
                onPlus = { onChange((sets + 1).coerceAtMost(10), repsMin, repsMax, restSec) },
                minusLabel = "Una serie in meno", plusLabel = "Una serie in più",
                canMinus = sets > 1, canPlus = sets < 10,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Ripetizioni", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                TextButton(onClick = { custom = !custom }, modifier = Modifier.heightIn(min = Size.minTouch)) {
                    Text(if (custom) "Intervalli pronti" else "Personalizza", style = MaterialTheme.typography.labelLarge, color = PlateauTheme.extras.accentText)
                }
            }
            if (!custom) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    RepPresets.forEachIndexed { i, (min, max, goal) ->
                        ChoiceTile("$min–$max", i == presetIndex, { onChange(sets, min, max, restSec) }, Modifier.weight(1f), caption = goal, centered = true)
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    ValueStepper(
                        value = repsMin.toDouble(), text = "$repsMin", unit = "da",
                        onMinus = { onChange(sets, (repsMin - 1).coerceAtLeast(1), repsMax, restSec) },
                        onPlus = { onChange(sets, repsMin + 1, maxOf(repsMax, repsMin + 1), restSec) },
                        minusLabel = "Minimo più basso", plusLabel = "Minimo più alto",
                        canMinus = repsMin > 1, modifier = Modifier.weight(1f),
                    )
                    ValueStepper(
                        value = repsMax.toDouble(), text = "$repsMax", unit = "a",
                        onMinus = { onChange(sets, minOf(repsMin, repsMax - 1).coerceAtLeast(1), (repsMax - 1).coerceAtLeast(1), restSec) },
                        onPlus = { onChange(sets, repsMin, (repsMax + 1).coerceAtMost(50), restSec) },
                        minusLabel = "Massimo più basso", plusLabel = "Massimo più alto",
                        canMinus = repsMax > 1, modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        // 3. I dettagli, più piccoli
        HorizontalDivider(thickness = Size.hairline, color = PlateauTheme.extras.glassChip)
        SectionLabel("Dettagli")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Recupero", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            MiniChoices(rests.map(::restLabel), rests.indexOf(restSec), { i -> onChange(sets, repsMin, repsMax, rests[i]) })
        }
        // 4. Azioni
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onReplace, modifier = Modifier.heightIn(min = Size.minTouch)) {
                Text("Sostituisci esercizio", style = MaterialTheme.typography.labelLarge, color = PlateauTheme.extras.accentText)
            }
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            TextButton(onClick = onRemove, modifier = Modifier.heightIn(min = Size.minTouch)) {
                Text("Togli", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
            }
        }
        PlateauButton("Fatto", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

/** Catalogo da cui scegliere, con la ricerca del ViewModel (nome, alias). */
@Composable
fun CatalogPickerSheet(query: String, onQuery: (String) -> Unit, results: List<Exercise>, onPick: (Exercise) -> Unit, onDismiss: () -> Unit, title: String = "Aggiungi esercizio") {
    FilterSheet(title = title, onDismiss = onDismiss) {
        SearchPill(value = query, onValueChange = onQuery, placeholder = "Cerca nel catalogo")
        GlassCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.lg, vertical = Spacing.xs), verticalArrangement = Arrangement.Top) {
            if (results.isEmpty()) Text("Nessun esercizio con questo nome.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = Spacing.md))
            results.forEachIndexed { i, ex ->
                if (i > 0) HorizontalDivider(thickness = Size.hairline, color = PlateauTheme.extras.glassChip)
                val (icon, tone) = muscleIcon(ex.primaryMuscleId)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Size.setRowMin).clickable(role = Role.Button, onClickLabel = "Scegli ${ex.name}") { onPick(ex) }.padding(vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    OrbIcon(icon, tone = tone, size = Size.orbSmall)
                    Column(Modifier.weight(1f)) {
                        Text(ex.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Text("${muscleName(ex.primaryMuscleId)} · ${equipmentLabel(ex.equipment)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Preview(name = "Riga esercizio · chiaro", widthDp = 380)
@Composable
private fun RowLightPreview() = PlateauTheme(darkTheme = false) {
    Column(Modifier.background(MaterialTheme.colorScheme.background).padding(Spacing.lg)) {
        ExerciseSummaryRow("Panca piana", "chest", "barbell", 4, 6, 10, 120, role = true)
        ExerciseSummaryRow("Alzate laterali con manubri", "shoulders", "dumbbell", 3, 12, 15, 60, role = false)
    }
}

@Preview(name = "Riga esercizio · scuro", widthDp = 380)
@Composable
private fun RowDarkPreview() = PlateauTheme(darkTheme = true) {
    Column(Modifier.background(MaterialTheme.colorScheme.background).padding(Spacing.lg)) {
        ExerciseSummaryRow("Trazioni alla sbarra", "back", "bodyweight", 3, 8, 12, 90)
    }
}
