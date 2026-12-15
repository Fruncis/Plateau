package com.plateau.app.work

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.plateau.app.MutableClock
import com.plateau.app.TestDb
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.ReminderSettingsRepository
import com.plateau.app.data.repository.SessionRepository
import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.domain.service.ReminderKind
import com.plateau.app.notification.WorkoutReminderNotifier
import com.plateau.app.testDataStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import kotlinx.coroutines.CancellationException
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class ReminderWorkerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val zone = ZoneId.of("Europe/Rome")
    private val clock = MutableClock(LocalDateTime.of(2026, 11, 30, 8, 5).atZone(zone).toInstant(), zone) // lunedì
    private lateinit var db: PlateauDatabase
    private lateinit var plans: PlanRepository
    private lateinit var scheduler: ReminderScheduler
    private val settings = ReminderSettingsRepository(testDataStore())

    private class CountingNotifier(context: Context) : WorkoutReminderNotifier(context) {
        val sent = mutableListOf<ReminderKind>()
        override fun notify(kind: ReminderKind, day: PlanDayWithExercises) { sent += kind }
    }
    private val notifier = CountingNotifier(context)

    @Before fun setUp() = runBlocking {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        db = TestDb.create()
        plans = PlanRepository(db)
        scheduler = ReminderScheduler(context, settings, plans, SessionRepository(db), clock)
        plans.createPlan("Scheda", "MAINTENANCE", listOf("Petto e spalle" to 1), activate = true)
        Unit
    }

    @After fun tearDown() = db.close()

    private fun worker(
        kind: ReminderKind,
        at: LocalDateTime,
        scheduler: ReminderScheduler = this.scheduler,
        notifier: WorkoutReminderNotifier = this.notifier,
        attempt: Int = 0,
    ) =
        TestListenableWorkerBuilder.from(context, ReminderWorker::class.java)
            .setRunAttemptCount(attempt)
            .setInputData(ReminderWorker.input(kind, at))
            .setWorkerFactory(object : WorkerFactory() {
                override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker =
                    ReminderWorker(appContext, workerParameters, scheduler, settings, plans, notifier, clock)
            })
            .build()

    private fun enqueued() = WorkManager.getInstance(context).getWorkInfosForUniqueWork(ReminderWorker.UNIQUE_NAME).get()
        .filter { it.state == WorkInfo.State.ENQUEUED }

    @Test fun delayMillis_acrossDstChange() {
        val now = LocalDateTime.of(2026, 10, 24, 20, 0).atZone(zone).toInstant()
        assertEquals(13L * 3600_000, delayMillis(now, LocalDateTime.of(2026, 10, 25, 8, 0), zone))
    }

    @Test fun worker_onTime_notifiesAndSchedulesEvening() = runBlocking {
        assertEquals(ListenableWorker.Result.success(), worker(ReminderKind.MORNING, LocalDateTime.of(2026, 11, 30, 8, 0)).doWork())
        assertEquals(listOf(ReminderKind.MORNING), notifier.sent)
        assertEquals(1, enqueued().size)
    }

    @Test fun worker_sameKeyTwice_notifiesOnce() = runBlocking {
        val at = LocalDateTime.of(2026, 11, 30, 8, 0)
        worker(ReminderKind.MORNING, at).doWork()
        worker(ReminderKind.MORNING, at).doWork()
        assertEquals(1, notifier.sent.size)
    }

    @Test fun reschedule_disabled_cancelsWork() = runBlocking {
        clock.now = LocalDateTime.of(2026, 11, 30, 7, 0).atZone(zone).toInstant()
        scheduler.reschedule()
        assertEquals(1, enqueued().size)
        settings.setEnabled(false)
        scheduler.reschedule()
        assertEquals(0, enqueued().size)
    }

    private inner class BrokenScheduler(private val error: Exception) :
        ReminderScheduler(context, settings, plans, SessionRepository(db), clock) {
        var reschedules = 0
        override suspend fun hasSessionToday(): Boolean = throw error
        override suspend fun reschedule() { reschedules++ }
    }

    private val at8 = LocalDateTime.of(2026, 11, 30, 8, 0)

    @Test fun worker_lastAttemptFails_stillReschedules() = runBlocking {
        val broken = BrokenScheduler(IllegalStateException("db"))
        assertEquals(ListenableWorker.Result.failure(), worker(ReminderKind.MORNING, at8, scheduler = broken, attempt = 2).doWork())
        assertEquals(1, broken.reschedules)
    }

    @Test fun worker_cancellation_isRethrown() {
        val broken = BrokenScheduler(CancellationException("replaced"))
        assertThrows(CancellationException::class.java) { runBlocking { worker(ReminderKind.MORNING, at8, scheduler = broken).doWork() } }
    }

    @Test fun worker_crashAfterNotify_doesNotNotifyTwice() = runBlocking {
        var attempts = 0
        val crashing = object : WorkoutReminderNotifier(context) {
            override fun notify(kind: ReminderKind, day: PlanDayWithExercises) { attempts++; throw IllegalStateException("process died") }
        }
        worker(ReminderKind.MORNING, at8, notifier = crashing).doWork()
        worker(ReminderKind.MORNING, at8, notifier = crashing, attempt = 1).doWork()
        assertEquals(1, attempts)
    }
}
