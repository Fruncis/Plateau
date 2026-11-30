package com.plateau.app.work

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.plateau.app.Fx
import com.plateau.app.data.repository.ReminderSettingsRepository
import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.domain.model.PlanExerciseWithDetails
import com.plateau.app.testDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReminderSyncTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private class CountingScheduler(context: Context) : ReminderScheduler(context, mock(), mock(), mock(), java.time.Clock.systemDefaultZone()) {
        @Volatile var calls = 0
        override suspend fun reschedule() { calls++ }
    }

    private fun plan(weekday: Int, exercises: Int) = PlanDetail(
        Fx.plan(),
        listOf(PlanDayWithExercises(Fx.day("d1", weekday = weekday),
            (0 until exercises).map { PlanExerciseWithDetails(Fx.pe("pe$it", "d1", "e$it"), Fx.exercise("e$it"), emptyList()) })),
    )

    private suspend fun awaitCalls(s: CountingScheduler, n: Int) = withTimeout(5_000) { while (s.calls < n) delay(10) }

    @Test fun sync_reschedulesOnWeekdayChange_notOnUnrelatedChange() = runBlocking {
        val scheduler = CountingScheduler(context)
        val settings = ReminderSettingsRepository(testDataStore())
        val active = MutableStateFlow<PlanDetail?>(plan(1, 1))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        ReminderSync(scheduler, settings, active).start(scope)
        awaitCalls(scheduler, 1)
        active.value = plan(1, 3)
        delay(200)
        assertEquals(1, scheduler.calls)
        active.value = plan(3, 3)
        awaitCalls(scheduler, 2)
        settings.setMorningMinute(420)
        awaitCalls(scheduler, 3)
        assertEquals(3, scheduler.calls)
        scope.cancel()
    }
}
