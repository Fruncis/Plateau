package com.plateau.app.work

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.ReminderSettingsRepository
import com.plateau.app.data.repository.SessionRepository
import com.plateau.app.domain.service.ReminderKind
import com.plateau.app.domain.service.ReminderPlanner
import com.plateau.app.domain.service.ScheduledReminder
import com.plateau.app.domain.service.TodayResolver
import com.plateau.app.domain.service.TodayState
import com.plateau.app.notification.WorkoutReminderNotifier
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Millisecondi da [now] all'orario locale [at] nella zona [zone] (corretto anche con il cambio dell'ora). */
internal fun delayMillis(now: Instant, at: LocalDateTime, zone: ZoneId): Long =
    (at.atZone(zone).toInstant().toEpochMilli() - now.toEpochMilli()).coerceAtLeast(0)

/** Un solo lavoro "workout-reminder" in coda: il prossimo promemoria utile, o nessuno. */
@Singleton
open class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: ReminderSettingsRepository,
    private val plans: PlanRepository,
    private val sessions: SessionRepository,
    private val clock: Clock,
) {
    open suspend fun reschedule() {
        val now = LocalDateTime.now(clock)
        enqueue(ReminderPlanner.pending(now, settings.get(), plans.getActivePlanDetail().first(), hasSessionToday(), settings.lastSentKey()))
    }

    open suspend fun hasSessionToday(): Boolean {
        val zone = clock.zone
        val today = LocalDate.now(clock)
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        return sessions.observeSessionsBetween(start, end).first().isNotEmpty()
    }

    internal fun enqueue(next: ScheduledReminder?) {
        val wm = WorkManager.getInstance(context)
        if (next == null) {
            wm.cancelUniqueWork(ReminderWorker.UNIQUE_NAME)
            return
        }
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMillis(clock.instant(), next.at, clock.zone), TimeUnit.MILLISECONDS)
            .setInputData(ReminderWorker.input(next.kind, next.at))
            .build()
        wm.enqueueUniqueWork(ReminderWorker.UNIQUE_NAME, ExistingWorkPolicy.REPLACE, request)
    }
}

/** Avvisa se il promemoria in arrivo è ancora valido, poi programma il successivo. */
@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val scheduler: ReminderScheduler,
    private val settings: ReminderSettingsRepository,
    private val plans: PlanRepository,
    private val notifier: WorkoutReminderNotifier,
    private val clock: Clock,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        val now = LocalDateTime.now(clock)
        val plan = plans.getActivePlanDetail().first()
        val decision = ReminderPlanner.decide(now, due(), settings.get(), plan, scheduler.hasSessionToday(), settings.lastSentKey())
        decision.notify?.let { due ->
            val today = TodayResolver.resolve(plan, due.at.toLocalDate())
            if (today is TodayState.Workout) {
                // prima segna, poi avvisa: meglio perdere un promemoria che mandarne due
                settings.markSent(due.key)
                notifier.notify(due.kind, today.day)
            }
        }
        scheduler.enqueue(decision.next)
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Promemoria non riuscito", e)
        if (runAttemptCount < MAX_ATTEMPTS - 1) Result.retry()
        else {
            // ultimo tentativo: la catena dei promemoria non si deve fermare
            try { scheduler.reschedule() } catch (e2: CancellationException) { throw e2 } catch (_: Exception) { }
            Result.failure()
        }
    }

    private fun due(): ScheduledReminder? {
        val kind = inputData.getString(KEY_KIND)?.let { k -> ReminderKind.entries.firstOrNull { it.name == k } } ?: return null
        val at = inputData.getString(KEY_AT)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() } ?: return null
        return ScheduledReminder(kind, at)
    }

    companion object {
        const val UNIQUE_NAME = "workout-reminder"
        const val KEY_KIND = "kind"
        const val KEY_AT = "at"
        const val MAX_ATTEMPTS = 3
        private const val TAG = "ReminderWorker"

        fun input(kind: ReminderKind, at: LocalDateTime): Data = workDataOf(KEY_KIND to kind.name, KEY_AT to at.toString())
    }
}
