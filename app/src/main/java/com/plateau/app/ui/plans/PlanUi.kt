package com.plateau.app.ui.plans

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.ui.components.Chevron
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.MuscleChip
import com.plateau.app.ui.components.OrbIcon
import com.plateau.app.ui.components.muscleIcon
import com.plateau.app.ui.components.muscleName
import com.plateau.app.ui.components.orb
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import com.plateau.app.ui.theme.staggerIn

/** Muscoli di un giorno, in ordine di serie: "Petto, Spalle, Tricipiti". */
fun PlanDayWithExercises.muscles(): String =
    exercises.groupBy { it.exercise.primaryMuscleId }
        .entries.sortedByDescending { e -> e.value.sumOf { it.planExercise.sets } }
        .joinToString(", ") { muscleName(it.key) }
        .ifBlank { "Nessun esercizio" }

/** Chip di stato della scheda: stato, giorni, obiettivo. */
@Composable
fun PlanChips(plan: PlanDetail) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        val status = when (plan.plan.status) { "active" -> "Attiva"; "archived" -> "Archiviata"; else -> "Bozza" }
        MuscleChip(status, emphasized = plan.plan.status == "active")
        MuscleChip("${plan.days.size} giorni")
        MuscleChip(goalLabel(plan.plan.goal))
    }
}

/**
 * Elenco compatto dei giorni (Schede): orb sul giorno di oggi, freccia per aprire.
 * Un giorno senza esercizi invita ad aggiungerli ([onAddExercises]) invece di dire solo "Nessun esercizio".
 */
@Composable
fun PlanDaysList(
    days: List<PlanDayWithExercises>,
    todayIso: Int,
    onOpenDay: (PlanDayWithExercises) -> Unit,
    onAddExercises: ((PlanDayWithExercises) -> Unit)? = null,
) {
    // Timeline: i giorni sono una sequenza vera, quindi una linea li collega e l'orb segna dove sei oggi
    val line = MaterialTheme.colorScheme.outline
    GlassCard(contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.xs), verticalArrangement = Arrangement.Top) {
        days.forEachIndexed { i, day ->
            val today = day.day.weekday == todayIso
            val empty = day.exercises.isEmpty() && onAddExercises != null
            Row(
                Modifier
                    .staggerIn(i)
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .heightIn(min = Size.setRowMin)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = if (empty) "Aggiungi esercizi a ${day.day.label}" else "Apri ${day.day.label}",
                    ) { if (empty) onAddExercises?.invoke(day) else onOpenDay(day) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Box(
                    Modifier
                        .width(Size.icon)
                        .fillMaxHeight()
                        .drawBehind {
                            val x = size.width / 2
                            val cy = size.height / 2
                            val w = Size.hairline.toPx() * 2
                            // la linea si ferma prima del pallino, così il vetro non la lascia trasparire
                            val gap = (if (today) Size.icon else Size.dot).toPx() / 2 + Spacing.xs.toPx()
                            if (i > 0) drawLine(line, Offset(x, 0f), Offset(x, cy - gap), w)
                            if (i < days.lastIndex) drawLine(line, Offset(x, cy + gap), Offset(x, size.height), w)
                        },
                    contentAlignment = Alignment.Center,
                ) { DayDot(today, large = today) }
                Column(Modifier.weight(1f).padding(vertical = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                    Text(day.day.label, style = MaterialTheme.typography.titleMedium, color = if (today) PlateauTheme.extras.accentText else MaterialTheme.colorScheme.onSurface)
                    Text(
                        listOfNotNull(weekdayName(day.day.weekday), if (empty) null else day.muscles(), if (today) "oggi" else null).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (empty) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Icon(PlateauIcons.Plus, contentDescription = null, tint = PlateauTheme.extras.accentText, modifier = Modifier.size(Size.iconSmall))
                        Text("Aggiungi esercizi", style = MaterialTheme.typography.labelMedium, color = PlateauTheme.extras.accentText)
                    }
                } else Chevron()
            }
        }
    }
}

/** Pallino del giorno: orb pieno per oggi ([large] = più grande, nella timeline), anello vuoto sullo sfondo della card per gli altri. */
@Composable
fun DayDot(active: Boolean, large: Boolean = false) {
    Box(
        Modifier.size(if (large) Size.icon else Size.dot).then(
            if (active) Modifier.orb()
            else Modifier.border(Size.hairline * 2, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), CircleShape),
        ),
    )
}

/** Giorno completo con i suoi esercizi (dettaglio scheda, anche per l'archivio). */
@Composable
fun PlanDayCard(day: PlanDayWithExercises, onOpenExercise: (String) -> Unit) {
    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(day.day.label, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            weekdayName(day.day.weekday)?.let { MuscleChip(it) }
        }
        if (day.exercises.isEmpty()) {
            Text("Nessun esercizio in questo giorno.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        day.exercises.forEachIndexed { i, pe ->
            if (i > 0) HorizontalDivider(thickness = Size.hairline, color = PlateauTheme.extras.glassChip)
            val (icon, tone) = muscleIcon(pe.exercise.primaryMuscleId)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Size.setRowMin)
                    .clickable(role = Role.Button, onClickLabel = "Apri ${pe.exercise.name}") { onOpenExercise(pe.exercise.id) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                OrbIcon(icon, tone = tone, size = Size.orbSmall)
                Column(Modifier.weight(1f).padding(vertical = Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                    Text(pe.exercise.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(pe.summary(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Chevron()
            }
        }
    }
}
