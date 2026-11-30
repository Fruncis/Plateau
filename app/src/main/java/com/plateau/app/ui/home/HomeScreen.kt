package com.plateau.app.ui.home

import com.plateau.app.ui.components.LocalWorkoutBarInset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.ui.components.Chevron
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.EmptyState
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.OrbIcon
import com.plateau.app.ui.components.muscleIcon
import com.plateau.app.ui.components.MetricCard
import com.plateau.app.ui.components.MuscleCarousel
import com.plateau.app.ui.components.MuscleSlot
import com.plateau.app.ui.components.OrbTone
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.PlateauConfirmDialog
import com.plateau.app.ui.components.PlateauSecondaryButton
import com.plateau.app.ui.components.ProfileAvatar
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.WeekRings
import com.plateau.app.ui.components.muscleName
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.plans.WeekdayNames
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import com.plateau.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch
import java.util.Calendar

/** Allenamento di un giorno già pronto per la UI. */
data class TodayUi(val label: String, val slots: List<MuscleSlot>, val exerciseCount: Int, val minutes: Int, val dayId: String = "")

/**
 * Settimana della scheda attiva: un allenamento (o null = riposo) per ogni giorno ISO, lunedì → domenica.
 * [hasPlan] = false quando non c'è nessuna scheda attiva.
 */
data class WeekUi(val hasPlan: Boolean, val days: List<TodayUi?>)

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onStartSession: (planDayId: String) -> Unit,
    onNewPlan: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val plan = state.plan
    NotificationPermissionAsk(viewModel)
    val week = WeekUi(
        hasPlan = plan != null,
        days = (1..7).map { iso -> plan?.days?.firstOrNull { it.day.weekday == iso }?.toUi() },
    )
    val todayIndex = viewModel.isoWeekday - 1
    HomeContent(
        week = week,
        todayIndex = todayIndex,
        // anello pieno nei giorni in cui hai registrato un allenamento
        weekVolume = (0 until 7).map { i -> if (state.weekStrip.getOrNull(i)?.isTrained == true) 1f else 0f },
        record = state.lastPr?.let { RecordUi("${formatKg(it.weight)} kg × ${it.reps}", "Record ${it.exerciseName.lowercase()}", it.isNew) },
        history = state.history.map { HistoryUi(it.label, it.totalSets, it.durationSec / 60) },
        // i giorni passati mostrano gli allenamenti svolti: il ViewModel li carica quando la pagina cambia
        onPageChange = { page -> state.date?.let { viewModel.selectDay(it.plusDays((page - todayIndex).toLong())) } },
        // riprende la seduta aperta o ne apre una; se è aperta su un altro giorno chiede prima
        onStartSession = { id -> viewModel.startOrAsk(id) { onStartSession(id) } },
        onNewPlan = onNewPlan,
    )
    val other by viewModel.askOtherOpen.collectAsState()
    other?.let { o ->
        PlateauConfirmDialog(
            text = "Hai un allenamento aperto (${o.openDayLabel}). Terminarlo e iniziare ${o.newDayLabel}?",
            confirm = "Torna a ${o.openDayLabel}",
            onConfirm = { viewModel.dismissOtherOpen(onStartSession) },
            dismiss = "Termina e inizia",
            onDismiss = { viewModel.confirmFinishAndOpen { viewModel.activeDayId()?.let(onStartSession) } },
            onDismissRequest = { viewModel.dismissOtherOpen { } },
        )
    }
}

/** Una sola richiesta del permesso delle notifiche (Android 13+), quando la scheda ha giorni da ricordare. */
@Composable
private fun NotificationPermissionAsk(viewModel: HomeViewModel) {
    val ask by viewModel.askNotificationPermission.collectAsState()
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(ask) {
        if (!ask) return@LaunchedEffect
        viewModel.onNotificationPermissionAsked()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

/** Ultimo record per la card in fondo. */
data class RecordUi(val value: String, val caption: String, val isNew: Boolean)

/** Allenamento svolto in un giorno passato. */
data class HistoryUi(val label: String, val sets: Int, val minutes: Int)

private fun formatKg(kg: Double): String = if (kg % 1.0 == 0.0) kg.toInt().toString() else "%.1f".format(kg).replace('.', ',')

/** Muscoli del giorno ordinati per numero di serie; durata stimata con 40 s per serie più il recupero. */
private fun PlanDayWithExercises.toUi(): TodayUi {
    val slots = exercises
        .groupBy { it.exercise.primaryMuscleId }
        .map { (id, list) -> MuscleSlot(id, muscleName(id), list.sumOf { it.planExercise.sets }) }
        .sortedByDescending { it.sets }
    val seconds = exercises.sumOf { it.planExercise.sets * (it.planExercise.restSec + 40) }
    return TodayUi(day.label, slots, exercises.size, (seconds / 60).coerceAtLeast(1), day.id)
}

@Composable
private fun HomeContent(
    week: WeekUi,
    todayIndex: Int,
    weekVolume: List<Float>,
    record: RecordUi?,
    history: List<HistoryUi>,
    onPageChange: (Int) -> Unit,
    onStartSession: (String) -> Unit,
    onNewPlan: () -> Unit,
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val pager = rememberPagerState(initialPage = todayIndex) { 7 }
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect(onPageChange) }

    GlowBackdrop {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = top + Spacing.sm, bottom = Size.tabBarHeight + LocalWorkoutBarInset.current + Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // il profilo e' nella tab bar: qui resta lo spazio, cosi' la data rimane al centro
                    Box(Modifier.size(Size.avatar))
                    Text(formatDay(pager.currentPage, todayIndex), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
                    CircleIconButton(PlateauIcons.Plus, contentDescription = "Nuova scheda", onClick = onNewPlan)
                }
            }
            item {
                WeekRings(
                    values = weekVolume,
                    todayIndex = todayIndex,
                    selectedIndex = pager.currentPage,
                    onSelect = { i -> scope.launch { if (reduced) pager.scrollToPage(i) else pager.animateScrollToPage(i, animationSpec = Motion.standard(Motion.Duration.long)) } },
                    modifier = Modifier.padding(horizontal = Spacing.lg),
                )
                Text(
                    "Ogni anello si riempie con il volume fatto quel giorno",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs, start = Spacing.lg, end = Spacing.lg),
                )
            }
            item {
                if (!week.hasPlan) {
                    Column(Modifier.padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        EmptyState("Nessuna scheda attiva", "Crea una scheda dal bottone + per vedere qui la tua settimana.", Modifier.padding(vertical = Spacing.lg))
                        PlateauButton("Crea una scheda", onClick = onNewPlan, modifier = Modifier.fillMaxWidth())
                    }
                } else {
                    // Scorri a destra e a sinistra tra i giorni della settimana
                    HorizontalPager(state = pager, beyondViewportPageCount = 1, verticalAlignment = Alignment.Top) { page ->
                        DayPage(
                            day = week.days[page],
                            dayIndex = page,
                            isToday = page == todayIndex,
                            history = if (page < todayIndex) history else emptyList(),
                            next = week.nextWorkoutAfter(page),
                            onStartSession = onStartSession,
                            onBackToToday = { scope.launch { pager.animateScrollToPage(todayIndex) } },
                            onOpenDay = { i -> scope.launch { if (reduced) pager.scrollToPage(i) else pager.animateScrollToPage(i, animationSpec = Motion.standard(Motion.Duration.long)) } },
                        )
                    }
                }
            }
            if (record != null) item {
                MetricCard(
                    icon = PlateauIcons.Flame,
                    value = record.value,
                    caption = if (record.isNew) "${record.caption} · nuovo" else record.caption,
                    tone = OrbTone.Ember,
                    modifier = Modifier.padding(horizontal = Spacing.lg),
                )
            }
        }
    }
}

/** Prossimo allenamento dopo un giorno di riposo; [nextWeek] = true se cade nella settimana dopo (fuori dalle pagine). */
private data class NextWorkout(val dayIndex: Int, val day: TodayUi, val nextWeek: Boolean)

/** Il primo giorno con un allenamento dopo [dayIndex]; se la settimana è finita, guarda la prossima. */
private fun WeekUi.nextWorkoutAfter(dayIndex: Int): NextWorkout? =
    (1..7).firstNotNullOfOrNull { step ->
        val i = (dayIndex + step) % 7
        days[i]?.takeIf { it.exerciseCount > 0 }?.let { NextWorkout(i, it, nextWeek = dayIndex + step > 6) }
    }

/** Una pagina della settimana: allenamento o riposo di quel giorno. */
@Composable
private fun DayPage(
    day: TodayUi?,
    dayIndex: Int,
    isToday: Boolean,
    history: List<HistoryUi>,
    next: NextWorkout?,
    onStartSession: (String) -> Unit,
    onBackToToday: () -> Unit,
    onOpenDay: (Int) -> Unit,
) {
    val accent = PlateauTheme.extras.accentText
    val dayName = WeekdayNames[dayIndex]
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        // Giorno passato con allenamenti registrati: mostra cosa hai fatto
        if (history.isNotEmpty()) {
            SectionLabel("$dayName · fatto")
            history.forEach { h ->
                MetricCard(
                    icon = PlateauIcons.Check,
                    value = h.label,
                    valueStyle = MaterialTheme.typography.titleMedium,
                    caption = "${h.sets} serie · ${h.minutes} min",
                    tone = OrbTone.Fresh,
                )
            }
            if (!isToday) PlateauSecondaryButton("Torna a oggi", onClick = onBackToToday, modifier = Modifier.align(Alignment.CenterHorizontally))
            return@Column
        }
        if (day == null) {
            EmptyState(
                title = if (isToday) "Giorno di riposo" else "$dayName: riposo",
                body = if (isToday) "Il masso resta in cima. Recupera per la prossima seduta." else "Nessun allenamento in programma.",
                modifier = Modifier.padding(top = Spacing.sm),
            )
            // Il riposo guarda avanti: cosa ti aspetta alla prossima seduta
            // Nella settimana corrente apre la pagina di quel giorno; nella prossima non c'è una pagina da aprire
            if (next != null) NextWorkoutCard(next.dayIndex, next.day, next.nextWeek, onClick = if (next.nextWeek) null else { { onOpenDay(next.dayIndex) } })
            if (!isToday) PlateauSecondaryButton("Torna a oggi", onClick = onBackToToday, modifier = Modifier.align(Alignment.CenterHorizontally))
            return@Column
        }
        Text(
            buildAnnotatedString {
                append(if (isToday) "Oggi tocca a ${day.label}.\nIl masso " else "$dayName: ${day.label}.\nIl masso ")
                withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = accent)) { append(if (isToday) "sale." else "aspetta.") }
            },
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        if (day.exerciseCount == 0) {
            Text(
                "Nessun esercizio ancora. Aggiungili da Scopri o da Modifica scheda.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            return@Column
        }
        MuscleCarousel(day.slots)
        Text(
            "${day.label} · ${if (day.exerciseCount == 1) "1 esercizio" else "${day.exerciseCount} esercizi"} · circa ${day.minutes} min",
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        // Una sola azione piena: oggi si inizia, gli altri giorni si può allenare in anticipo
        if (isToday) PlateauButton("Inizia allenamento", onClick = { onStartSession(day.dayId) }, modifier = Modifier.fillMaxWidth())
        else PlateauSecondaryButton("Allena ${day.label} adesso", onClick = { onStartSession(day.dayId) }, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

/** Anteprima del prossimo allenamento nei giorni di riposo: giorno, nome, muscoli in orb, durata. Tocca per aprirlo. */
@Composable
private fun NextWorkoutCard(dayIndex: Int, day: TodayUi, nextWeek: Boolean, onClick: (() -> Unit)?) {
    GlassCard(onClick = onClick, onClickLabel = "Vedi ${day.label}", verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text("Prossimo, ${WeekdayNames[dayIndex].lowercase()}${if (nextWeek) " prossimo" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(day.label, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            }
            if (onClick != null) Chevron()
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            day.slots.take(4).forEach { s ->
                val (icon, tone) = muscleIcon(s.muscleId)
                OrbIcon(icon, tone = tone, size = Size.orbSmall, contentDescription = "${s.name}, ${s.sets} serie")
            }
            Text(
                "${if (day.exerciseCount == 1) "1 esercizio" else "${day.exerciseCount} esercizi"}, circa ${day.minutes} min",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = Spacing.xs),
            )
        }
    }
}

/** "Sabato 28 nov" per oggi, "Lunedì 30 nov" per gli altri giorni della settimana corrente. */
private fun formatDay(pageIndex: Int, todayIndex: Int): String {
    val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, pageIndex - todayIndex) }
    val months = arrayOf("gen", "feb", "mar", "apr", "mag", "giu", "lug", "ago", "set", "ott", "nov", "dic")
    return "${WeekdayNames[pageIndex]} ${cal.get(Calendar.DAY_OF_MONTH)} ${months[cal.get(Calendar.MONTH)]}"
}

private val SampleToday = TodayUi(
    label = "Push A",
    slots = listOf(MuscleSlot("chest", "Petto", 12), MuscleSlot("shoulders", "Spalle", 6), MuscleSlot("triceps", "Tricipiti", 6)),
    exerciseCount = 5,
    minutes = 55,
)
private val SampleRecord = RecordUi("100 kg × 8", "Record panca piana", true)
private val SampleWeek = WeekUi(true, listOf(SampleToday, null, SampleToday.copy(label = "Pull A", slots = listOf(MuscleSlot("back", "Dorso", 12), MuscleSlot("biceps", "Bicipiti", 6))), null, SampleToday, SampleToday, null))

@Preview(name = "Oggi · scuro", widthDp = 380, heightDp = 820)
@Composable
private fun HomeDarkPreview() = PlateauTheme(darkTheme = true) {
    HomeContent(SampleWeek, 5, listOf(0.9f, 1f, 0.6f, 1f, 0.3f, 0.5f, 0f), SampleRecord, emptyList(), {}, {}, {})
}

@Preview(name = "Oggi · chiaro", widthDp = 380, heightDp = 820)
@Composable
private fun HomeLightPreview() = PlateauTheme(darkTheme = false) {
    HomeContent(SampleWeek, 5, listOf(0.9f, 1f, 0.6f, 1f, 0.3f, 0.5f, 0f), SampleRecord, emptyList(), {}, {}, {})
}

@Preview(name = "Oggi · riposo", widthDp = 380, heightDp = 820)
@Composable
private fun HomeRestPreview() = PlateauTheme(darkTheme = false) {
    HomeContent(SampleWeek, 6, listOf(0.9f, 1f, 0.6f, 1f, 0.3f, 0.5f, 0f), SampleRecord, emptyList(), {}, {}, {})
}
