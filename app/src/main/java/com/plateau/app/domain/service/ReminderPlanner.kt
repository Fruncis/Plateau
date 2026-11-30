package com.plateau.app.domain.service

import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.domain.model.ReminderSettings
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

enum class ReminderKind { MORNING, EVENING }

data class ScheduledReminder(val kind: ReminderKind, val at: LocalDateTime) {
    /** Chiave antiduplicato: un solo avviso per tipo e giorno. */
    val key: String get() = "${at.toLocalDate()}:$kind"
}

/** [notify]: avviso da mandare adesso (null = niente); [next]: prossimo risveglio (null = nessuno). */
data class ReminderDecision(val notify: ScheduledReminder?, val next: ScheduledReminder?)

/** Quando avvisare dei giorni di allenamento: mattino sempre, sera solo se oggi non c'è una seduta. */
object ReminderPlanner {
    const val MAX_LATENESS_MIN = 120L
    private const val HORIZON_DAYS = 7

    fun nextAfter(now: LocalDateTime, settings: ReminderSettings, plan: PlanDetail?, sessionToday: Boolean): ScheduledReminder? {
        if (!settings.enabled) return null
        for (offset in 0..HORIZON_DAYS) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            if (!isWorkout(plan, date)) continue
            if (offset == 0 && sessionToday) continue
            candidates(date, settings).firstOrNull { it.at.isAfter(now) }?.let { return it }
        }
        return null
    }

    /**
     * Il promemoria da tenere in coda adesso: come [nextAfter], ma guardando indietro di [MAX_LATENESS_MIN] così un
     * avviso scaduto da poco e non ancora inviato (es. app aperta mentre il lavoro delle 8 aspetta) resta in coda.
     */
    fun pending(now: LocalDateTime, settings: ReminderSettings, plan: PlanDetail?, sessionToday: Boolean, lastSentKey: String?): ScheduledReminder? {
        var from = now.minusMinutes(MAX_LATENESS_MIN)
        while (true) {
            val next = nextAfter(from, settings, plan, sessionToday && from.toLocalDate() == now.toLocalDate()) ?: return null
            if (next.key != lastSentKey) return next
            from = next.at
        }
    }

    fun decide(
        now: LocalDateTime,
        due: ScheduledReminder?,
        settings: ReminderSettings,
        plan: PlanDetail?,
        sessionToday: Boolean,
        lastSentKey: String?,
    ): ReminderDecision {
        val valid = due != null &&
            settings.enabled &&
            (due.kind == ReminderKind.MORNING || eveningActive(settings)) &&
            isWorkout(plan, due.at.toLocalDate()) &&
            !sessionToday &&
            !now.isBefore(due.at.minusMinutes(MAX_LATENESS_MIN)) &&
            Duration.between(due.at, now).toMinutes() <= MAX_LATENESS_MIN &&
            due.key != lastSentKey
        return ReminderDecision(if (valid) due else null, nextAfter(now, settings, plan, sessionToday))
    }

    private fun eveningActive(s: ReminderSettings) = s.eveningEnabled && s.eveningMinute > s.morningMinute

    private fun isWorkout(plan: PlanDetail?, date: LocalDate) = TodayResolver.resolve(plan, date) is TodayState.Workout

    private fun candidates(date: LocalDate, s: ReminderSettings): List<ScheduledReminder> = buildList {
        add(ScheduledReminder(ReminderKind.MORNING, date.atTime(LocalTime.MIN.plusMinutes(s.morningMinute.toLong()))))
        if (eveningActive(s)) add(ScheduledReminder(ReminderKind.EVENING, date.atTime(LocalTime.MIN.plusMinutes(s.eveningMinute.toLong()))))
    }
}
