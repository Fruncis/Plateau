package com.plateau.app.ui.home

import com.plateau.app.ui.components.GlowBackdrop
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plateau.app.data.local.entity.PlanDay
import com.plateau.app.data.local.entity.PlanExercise
import com.plateau.app.domain.model.PR
import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.domain.model.PlanExerciseWithDetails
import com.plateau.app.domain.service.TodayState
import com.plateau.app.ui.components.MuscleChip
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.PlateauMark
import com.plateau.app.ui.session.formatWeight
import com.plateau.app.ui.theme.NumberLarge
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(viewModel: HomeViewModel, onStartWorkout: (String) -> Unit, onOpenPlans: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeContent(state, onStartWorkout, onOpenPlans, HomeHistoryActions(viewModel::selectDay, viewModel::moveWeek, viewModel::backToToday))
}

/** Navigazione nello storico: giorno della striscia, settimana precedente/successiva, ritorno a oggi. */
internal data class HomeHistoryActions(
    val onSelectDay: (LocalDate) -> Unit = {},
    val onMoveWeek: (Int) -> Unit = {},
    val onBackToToday: () -> Unit = {}
)

@Composable
internal fun HomeContent(
    state: HomeUiState,
    onStartWorkout: (String) -> Unit,
    onOpenPlans: () -> Unit,
    history: HomeHistoryActions = HomeHistoryActions()
) {
    GlowBackdrop {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(start = Spacing.xl, top = Spacing.xl, end = Spacing.xl, bottom = Spacing.xl + Size.tabBarHeight),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                PlateauMark()
                Column {
                    Text("Oggi", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                    state.date?.let {
                        Text(formatDate(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (state.weekStrip.isNotEmpty()) {
                WeekHeader(state, history)
                WeekStrip(state.weekStrip, history.onSelectDay)
            }
            if (!state.isLoading && !state.isTodaySelected) {
                state.selectedDate?.let { PastDay(it, state.history) }
            }
            if (!state.isLoading && state.isTodaySelected) {
                if (state.history.isNotEmpty()) {
                    Text("Fatto oggi", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                    state.history.forEach { SessionCard(it) }
                }
                when (val today = state.today) {
                    is TodayState.Workout -> {
                        WorkoutCard(today.day)
                        PlateauButton("Inizia allenamento", onClick = { onStartWorkout(today.day.day.id) }, modifier = Modifier.fillMaxWidth())
                    }
                    is TodayState.RestDay -> RestDayCard(today)
                    TodayState.NoPlan -> {
                        InfoCard("Nessuna scheda attiva", "Crea una scheda o importane una per vedere qui l'allenamento del giorno.")
                        PlateauButton("Vai alle schede", onClick = onOpenPlans, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            state.lastPr?.let { LastPrCard(it) }
        }
    }
}

@Composable
private fun WeekHeader(state: HomeUiState, actions: HomeHistoryActions) {
    val monday = state.weekStrip.firstOrNull()?.date
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { actions.onMoveWeek(-1) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Settimana precedente")
        }
        Text(
            when {
                state.weekOffset == 0 -> "Questa settimana"
                monday != null -> "Settimana del ${monday.format(ShortDate)}"
                else -> ""
            },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )
        if (!state.isTodaySelected) {
            IconButton(onClick = actions.onBackToToday) { Icon(Icons.Filled.Today, contentDescription = "Torna a oggi") }
        }
        IconButton(onClick = { actions.onMoveWeek(1) }, enabled = state.weekOffset < 0) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Settimana successiva")
        }
    }
}

@Composable
private fun PastDay(date: LocalDate, sessions: List<com.plateau.app.domain.service.SessionSummary>) {
    Text(formatDate(date), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
    if (sessions.isEmpty()) {
        InfoCard("Nessun allenamento", "In questo giorno non hai registrato serie.")
    } else {
        sessions.forEach { SessionCard(it) }
    }
}

/** Allenamento svolto: esercizi con le serie fatte (peso × ripetizioni). */
@Composable
private fun SessionCard(session: com.plateau.app.domain.service.SessionSummary) {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(session.label, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Text(
                    "${session.totalSets} serie" + if (session.durationSec > 0) " · ${session.durationSec / 60} min" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            session.exercises.forEach { ex ->
                Column {
                    Text(ex.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        ex.sets.joinToString(" · ") { "${formatWeight(it.weight)} kg × ${it.reps}" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private val ShortDate = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)

private fun muscleName(id: String) =
    com.plateau.app.data.local.seed.CatalogSeed.muscleGroups.firstOrNull { it.id == id }?.name ?: id

private val ItalianDate = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN)

private fun formatDate(date: LocalDate) = date.format(ItalianDate).replaceFirstChar { it.uppercase() }

@Composable
private fun WeekStrip(days: List<WeekDayStatus>, onSelect: (LocalDate) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        days.forEach { day ->
            val status = when {
                day.isTrained -> "allenamento fatto"
                day.isScheduled -> "allenamento previsto"
                else -> "riposo"
            }
            Surface(
                modifier = Modifier.weight(1f).heightIn(min = Size.minTouch)
                    .semantics { contentDescription = "${day.label} ${day.dayOfMonth}, $status${if (day.isToday) ", oggi" else ""}" },
                color = if (day.isSelected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.background,
                border = when {
                    day.isSelected -> BorderStroke(Size.chartLine, MaterialTheme.colorScheme.primary)
                    day.isToday -> BorderStroke(Size.chartGrid, MaterialTheme.colorScheme.primary)
                    else -> null
                },
                shape = MaterialTheme.shapes.small,
                enabled = !day.isFuture,
                onClick = { day.date?.let(onSelect) }
            ) {
                Column(
                    modifier = Modifier.padding(vertical = Spacing.sm),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Text(day.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${day.dayOfMonth}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    // Simbolo oltre al colore: ✓ fatto, • previsto.
                    Text(
                        when {
                            day.isTrained -> "✓"
                            day.isScheduled -> "•"
                            else -> " "
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (day.isTrained) PlateauTheme.extras.progressText else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkoutCard(workout: PlanDayWithExercises) {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(workout.day.label, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            if (workout.exercises.isEmpty()) {
                Text("Nessun esercizio in questo giorno", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            workout.exercises.forEach { item ->
                val pe = item.planExercise
                val last = item.lastSets.firstOrNull()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Column(Modifier.weight(1f)) {
                        Text(item.exercise.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            "${pe.sets} × ${pe.repsMin}–${pe.repsMax}" + (last?.let { " · ultima ${formatWeight(it.weight)} kg × ${it.reps}" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    MuscleChip(muscleName(item.exercise.primaryMuscleId))
                }
            }
        }
    }
}

@Composable
private fun RestDayCard(rest: TodayState.RestDay) {
    val next = rest.next
    val days = rest.daysUntilNext
    InfoCard(
        "Giorno di riposo",
        if (next != null && days != null) {
            "Prossimo allenamento: ${next.day.label} " + if (days == 1) "domani" else "tra $days giorni"
        } else {
            "Nessun giorno della scheda ha un giorno della settimana assegnato."
        }
    )
}

@Composable
private fun InfoCard(title: String, body: String) {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LastPrCard(pr: PR) {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
        Row(modifier = Modifier.padding(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text("Ultimo record", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(pr.exerciseName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "${formatWeight(pr.weight)} kg × ${pr.reps} (e1RM ${formatWeight(pr.e1rm)} kg)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (pr.isNew) Text("Nuovo", style = NumberLarge, color = PlateauTheme.extras.progressText)
        }
    }
}

private val PreviewDay = PlanDayWithExercises(
    PlanDay("d1", "p1", 4, "Push", 0),
    listOf(
        PlanExerciseWithDetails(
            PlanExercise("x", "d1", "ex", 0, 4, 8, 10, null, 120, null),
            com.plateau.app.data.local.seed.CatalogSeed.exercises.first(),
            emptyList()
        )
    )
)

private val PreviewState = HomeUiState(
    today = TodayState.Workout(PreviewDay),
    weekStrip = listOf("Lun", "Mar", "Mer", "Gio", "Ven", "Sab", "Dom").mapIndexed { i, l ->
        WeekDayStatus(i + 1, l, 23 + i, i == 3, i % 2 == 0, i == 0)
    },
    lastPr = PR("ex", "Panca piana", 100.0, 8, 126.7, 0, true),
    date = LocalDate.of(2026, 11, 26),
    isLoading = false
)

@Preview(name = "Home scuro")
@Composable
private fun HomeDarkPreview() = PlateauTheme(darkTheme = true) { HomeContent(PreviewState, {}, {}) }

@Preview(name = "Home chiaro")
@Composable
private fun HomeLightPreview() = PlateauTheme(darkTheme = false) { HomeContent(PreviewState, {}, {}) }
