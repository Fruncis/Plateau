package com.plateau.app.ui.home

import com.plateau.app.Fx
import com.plateau.app.MainThreadRule
import com.plateau.app.MutableClock
import com.plateau.app.TestDb
import com.plateau.app.awaitValue
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.ProgressRepository
import com.plateau.app.data.repository.SessionRepository
import com.plateau.app.domain.service.TodayState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class HomeViewModelTest {
    @get:Rule val main = MainThreadRule()
    private val rome = ZoneId.of("Europe/Rome")
    private fun at(d: Int, h: Int = 18) = LocalDateTime.of(2026, 11, d, h, 0).atZone(rome).toInstant()
    private val clock = MutableClock(at(26), rome) // giovedì 26
    private lateinit var db: PlateauDatabase

    @Before fun setUp() = runBlocking {
        db = TestDb.create()
        db.muscleGroupDao().insertAll(Fx.muscles)
        db.exerciseDao().insertAll(listOf(Fx.exercise("bench", name = "Panca")))
        db.planDao().insert(Fx.plan())
        db.planDayDao().insertAll(listOf(Fx.day("mon", weekday = 1), Fx.day("thu", weekday = 4, order = 1)))
    }

    @After fun tearDown() = db.close()

    private fun vm() = HomeViewModel(
        PlanRepository(db).also { it.clock = clock },
        ProgressRepository(db).also { it.clock = clock },
        SessionRepository(db),
        clock
    )

    @Test fun today_isWorkoutOnScheduledWeekday() = runBlocking {
        val s = vm().uiState.awaitValue { !it.isLoading }
        assertEquals("thu", (s.today as TodayState.Workout).day.day.id)
    }

    @Test fun weekStrip_marksTrainedDaysFromSessions() = runBlocking {
        db.workoutSessionDao().insert(Fx.session("s1", at(23).toEpochMilli()))
        db.workoutSessionDao().insert(Fx.session("old", at(16).toEpochMilli()))
        val strip = vm().uiState.awaitValue { !it.isLoading }.weekStrip
        assertEquals(listOf(true, false, false, false, false, false, false), strip.map { it.isTrained })
    }

    @Test fun weekStrip_marksTodayAndScheduledDays() = runBlocking {
        val strip = vm().uiState.awaitValue { !it.isLoading }.weekStrip
        assertEquals(7, strip.size)
        assertEquals(listOf(4), strip.filter { it.isToday }.map { it.weekday })
        assertEquals(listOf(1, 4), strip.filter { it.isScheduled }.map { it.weekday })
        assertEquals(23, strip.first().dayOfMonth)
    }

    @Test fun lastPr_comesFromRepository_notHardcoded() = runBlocking {
        assertNull(vm().uiState.awaitValue { !it.isLoading }.lastPr)
        db.workoutSessionDao().insert(Fx.session("a", at(20).toEpochMilli()))
        db.workoutSessionDao().insert(Fx.session("b", at(24).toEpochMilli()))
        db.setLogDao().insertAll(
            listOf(
                Fx.log("l1", "a", "bench", 0, 60.0, 8, at(20).toEpochMilli()),
                Fx.log("l2", "b", "bench", 0, 70.0, 8, at(24).toEpochMilli())
            )
        )
        val pr = vm().uiState.awaitValue { it.lastPr != null }.lastPr!!
        assertEquals("Panca", pr.exerciseName)
        assertEquals(70.0, pr.weight, 0.0)
        assertTrue(pr.isNew)
    }
}
