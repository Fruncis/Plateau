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
import com.plateau.app.data.repository.ReminderSettingsRepository
import com.plateau.app.testDataStore
import org.junit.Assert.assertFalse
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
    private val reminders = ReminderSettingsRepository(testDataStore())
    private val engine by lazy { com.plateau.app.domain.usecase.SessionEngine(com.plateau.app.data.repository.ActiveSessionStore(testDataStore()), PlanRepository(db).also { it.clock = clock }, SessionRepository(db), com.plateau.app.data.repository.ExerciseRepository(db), clock) }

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
        clock,
        reminders,
        engine,
    )

    @Test fun today_isWorkoutOnScheduledWeekday() = runBlocking {
        val s = vm().uiState.awaitValue { !it.isLoading }
        assertEquals("thu", (s.today as TodayState.Workout).day.day.id)
    }

    @Test fun weekStrip_marksTrainedDaysFromSessions() = runBlocking {
        db.workoutSessionDao().insert(Fx.session("s1", at(23).toEpochMilli()))
        db.workoutSessionDao().insert(Fx.session("old", at(16).toEpochMilli()))
        db.setLogDao().insertAll(listOf(Fx.log("x1", "s1", "bench", 0, 60.0, 8, at(23).toEpochMilli()), Fx.log("x2", "old", "bench", 0, 60.0, 8, at(16).toEpochMilli())))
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

    @Test fun selectPastDay_showsWorkoutsDoneThatDay() = runBlocking {
        db.workoutSessionDao().insert(Fx.session("s1", at(23).toEpochMilli(), "mon"))
        db.setLogDao().insertAll(listOf(
            Fx.log("a", "s1", "bench", 0, 60.0, 8, at(23).toEpochMilli()),
            Fx.log("b", "s1", "bench", 1, 62.5, 7, at(23).toEpochMilli() + 1000)
        ))
        val v = vm()
        v.uiState.awaitValue { !it.isLoading }
        v.selectDay(java.time.LocalDate.of(2026, 11, 23))
        val s = v.uiState.awaitValue { it.history.isNotEmpty() }
        assertEquals("mon", s.history.single().label)
        assertEquals(listOf(60.0, 62.5), s.history.single().exercises.single().sets.map { it.weight })
        assertTrue(s.weekStrip.first().isSelected)
    }

    @Test fun moveWeek_showsPreviousWeek_andNeverGoesPastCurrent() = runBlocking {
        db.workoutSessionDao().insert(Fx.session("old", at(17).toEpochMilli()))
        db.setLogDao().insertAll(listOf(Fx.log("o", "old", "bench", 0, 50.0, 10, at(17).toEpochMilli())))
        val v = vm()
        v.uiState.awaitValue { !it.isLoading }
        v.moveWeek(1)
        assertEquals(0, v.uiState.awaitValue { !it.isLoading }.weekOffset)
        v.moveWeek(-1)
        val prev = v.uiState.awaitValue { it.weekOffset == -1 }
        assertEquals(16, prev.weekStrip.first().dayOfMonth)
        assertEquals(listOf(false, true, false, false, false, false, false), prev.weekStrip.map { it.isTrained })
        v.selectDay(java.time.LocalDate.of(2026, 11, 17))
        assertEquals(1, v.uiState.awaitValue { it.history.isNotEmpty() }.history.size)
        v.selectDay(java.time.LocalDate.of(2026, 11, 30)) // futuro: ignorato
        assertEquals(java.time.LocalDate.of(2026, 11, 17), v.uiState.value.selectedDate)
    }

    @Test fun askPermission_trueWithScheduledPlanAndNotAsked() = runBlocking {
        assertTrue(vm().askNotificationPermission.awaitValue { it })
    }

    @Test fun askPermission_falseWhenAlreadyAsked() = runBlocking {
        reminders.markPermissionAsked()
        val v = vm()
        v.uiState.awaitValue { !it.isLoading }
        kotlinx.coroutines.delay(200)
        assertFalse(v.askNotificationPermission.value)
    }

    @Test fun askPermission_falseWhenPlanHasNoWeekdays() = runBlocking {
        db.planDayDao().insertAll(listOf(Fx.day("mon", weekday = null), Fx.day("thu", weekday = null, order = 1)))
        val v = vm()
        v.uiState.awaitValue { !it.isLoading }
        kotlinx.coroutines.delay(200)
        assertFalse(v.askNotificationPermission.value)
    }

    @Test fun start_otherDayOpen_asksConfirmation() = runBlocking {
        db.planExerciseDao().insertAll(listOf(Fx.pe("m1", "mon", "bench"), Fx.pe("t1", "thu", "bench")))
        engine.open("mon"); engine.completeSet()
        val v = vm()
        var opened = false
        v.startOrAsk("thu") { opened = true }
        val ask = v.askOtherOpen.awaitValue { it != null }
        assertEquals(com.plateau.app.domain.usecase.OpenResult.OtherOpen("mon", "thu"), ask)
        assertFalse(opened)
        v.confirmFinishAndOpen { opened = true }
        kotlinx.coroutines.withTimeout(5_000) { while (!opened) kotlinx.coroutines.delay(20) }
        assertTrue(opened)
        assertEquals("thu", engine.active.value!!.planDayId)
    }
}
