package com.plateau.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.ProgressRepository
import com.plateau.app.data.repository.SessionRepository
import com.plateau.app.data.repository.ReminderSettingsRepository
import com.plateau.app.domain.model.PR
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.domain.service.SessionSummary
import com.plateau.app.domain.service.TodayResolver
import com.plateau.app.domain.service.TodayState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.plateau.app.domain.usecase.OpenResult
import com.plateau.app.domain.usecase.SessionEngine
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

data class WeekDayStatus(
    val weekday: Int,
    val label: String,
    val dayOfMonth: Int,
    val isToday: Boolean,
    val isScheduled: Boolean,
    val isTrained: Boolean,
    val date: LocalDate? = null,
    val isSelected: Boolean = false,
    val isFuture: Boolean = false
)

data class HomeUiState(
    val today: TodayState = TodayState.NoPlan,
    val weekStrip: List<WeekDayStatus> = emptyList(),
    val lastPr: PR? = null,
    val date: LocalDate? = null,
    val isLoading: Boolean = true,
    /** Giorno scelto nella striscia (oggi di default). */
    val selectedDate: LocalDate? = null,
    /** Allenamenti svolti nel giorno scelto. */
    val history: List<SessionSummary> = emptyList(),
    /** 0 = settimana corrente, −1 = precedente... */
    val weekOffset: Int = 0,
    /** Scheda attiva completa: le pagine dei giorni della settimana. */
    val plan: PlanDetail? = null
) {
    val isTodaySelected: Boolean get() = selectedDate == null || selectedDate == date
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val planRepository: PlanRepository,
    private val progressRepository: ProgressRepository,
    private val sessionRepository: SessionRepository,
    private val clock: Clock,
    private val reminderSettings: ReminderSettingsRepository,
    private val engine: SessionEngine,
) : ViewModel() {

    private val _askOtherOpen = MutableStateFlow<OpenResult.OtherOpen?>(null)
    /** Seduta aperta su un altro giorno: la Home chiede se terminarla prima di iniziare quella nuova. */
    val askOtherOpen: StateFlow<OpenResult.OtherOpen?> = _askOtherOpen
    private var pendingDayId: String? = null

    /** "Inizia allenamento": riprende la seduta di quel giorno o ne apre una; se ce n'è una su un altro giorno chiede. */
    fun startOrAsk(planDayId: String, onOpened: () -> Unit) {
        viewModelScope.launch {
            when (val r = engine.open(planDayId)) {
                is OpenResult.OtherOpen -> { pendingDayId = planDayId; _askOtherOpen.value = r }
                OpenResult.Opened -> onOpened()
                OpenResult.NotFound -> onOpened() // la Sessione mostra "Nessun esercizio per oggi"
            }
        }
    }

    fun confirmFinishAndOpen(onOpened: () -> Unit) {
        val id = pendingDayId ?: return
        viewModelScope.launch {
            engine.finishAndOpen(id)
            _askOtherOpen.value = null
            pendingDayId = null
            onOpened()
        }
    }

    fun activeDayId(): String? = engine.active.value?.planDayId

    /** "Torna a …": niente di nuovo, si riprende la seduta aperta. */
    fun dismissOtherOpen(onResume: (planDayId: String) -> Unit) {
        _askOtherOpen.value = null
        pendingDayId = null
        engine.active.value?.let { onResume(it.planDayId) }
    }

    /** Chiedere il permesso delle notifiche: una volta sola, e solo quando c'è un giorno di allenamento da ricordare. */
    val askNotificationPermission: StateFlow<Boolean> =
        combine(reminderSettings.permissionAsked, planRepository.getActivePlanDetail()) { asked, plan ->
            !asked && plan?.days?.any { it.day.weekday != null } == true
        }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun onNotificationPermissionAsked() {
        viewModelScope.launch { reminderSettings.markPermissionAsked() }
    }

    private val today: LocalDate = LocalDate.now(clock)
    private val selection = MutableStateFlow(Selection(0, today))

    private data class Selection(val weekOffset: Int, val date: LocalDate)

    val uiState: StateFlow<HomeUiState> = selection.flatMapLatest { sel ->
        val monday = today.with(DayOfWeek.MONDAY).plusWeeks(sel.weekOffset.toLong())
        val start = monday.atStartOfDay(clock.zone).toInstant().toEpochMilli()
        val end = monday.plusDays(7).atStartOfDay(clock.zone).toInstant().toEpochMilli() - 1
        combine(
            planRepository.getActivePlanDetail(),
            sessionRepository.observeHistory(start, end),
            progressRepository.getRecentPRs(limit = 1, now = clock.millis())
        ) { plan, history, prs ->
            val byDate = history.groupBy { Instant.ofEpochMilli(it.date).atZone(clock.zone).toLocalDate() }
            HomeUiState(
                today = TodayResolver.resolve(plan, today),
                weekStrip = weekStrip(monday, plan, byDate.keys, sel.date),
                lastPr = prs.firstOrNull(),
                date = today,
                isLoading = false,
                selectedDate = sel.date,
                history = byDate[sel.date].orEmpty(),
                weekOffset = sel.weekOffset,
                plan = plan
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** Seleziona un giorno della striscia: per i giorni passati mostra gli allenamenti svolti. */
    fun selectDay(date: LocalDate) {
        if (date.isAfter(today)) return
        selection.update { it.copy(date = date) }
    }

    /** Settimana precedente (−1) o successiva (+1), mai oltre quella corrente. */
    fun moveWeek(delta: Int) = selection.update { s ->
        val offset = (s.weekOffset + delta).coerceAtMost(0)
        val monday = today.with(DayOfWeek.MONDAY).plusWeeks(offset.toLong())
        // nella nuova settimana si seleziona lo stesso giorno della settimana, senza superare oggi
        val date = monday.plusDays((s.date.dayOfWeek.value - 1).toLong()).let { if (it.isAfter(today)) today else it }
        Selection(offset, date)
    }

    /** Giorno ISO di oggi come in PlanDay.weekday: 1 = lunedì … 7 = domenica. */
    val isoWeekday: Int get() = today.dayOfWeek.value

    fun backToToday() { selection.value = Selection(0, today) }

    private fun weekStrip(monday: LocalDate, plan: PlanDetail?, trained: Set<LocalDate>, selected: LocalDate): List<WeekDayStatus> {
        val scheduled = plan?.days?.mapNotNull { it.day.weekday }?.toSet().orEmpty()
        return (0 until 7).map { offset ->
            val date = monday.plusDays(offset.toLong())
            WeekDayStatus(
                weekday = date.dayOfWeek.value,
                label = SHORT_DAYS[offset],
                dayOfMonth = date.dayOfMonth,
                isToday = date == today,
                isScheduled = date.dayOfWeek.value in scheduled,
                isTrained = date in trained,
                date = date,
                isSelected = date == selected,
                isFuture = date.isAfter(today)
            )
        }
    }

    private companion object {
        val SHORT_DAYS = listOf("Lun", "Mar", "Mer", "Gio", "Ven", "Sab", "Dom")
    }
}
