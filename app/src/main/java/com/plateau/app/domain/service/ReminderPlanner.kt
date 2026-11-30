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
