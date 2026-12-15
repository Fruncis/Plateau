package com.plateau.app.domain.usecase

import com.plateau.app.Fx
import com.plateau.app.MutableClock
import com.plateau.app.TestDb
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.repository.ActiveSessionStore
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.SessionRepository
import com.plateau.app.testDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class SessionEngineTest {
    private val rome = ZoneId.of("Europe/Rome")
    private val start = LocalDateTime.of(2026, 11, 26, 10, 0).atZone(rome).toInstant()
    private val clock = MutableClock(start, rome)
    private lateinit var db: PlateauDatabase
    private val store = ActiveSessionStore(testDataStore())

    @Before fun setUp() = runBlocking {
        db = TestDb.create()
        db.muscleGroupDao().insertAll(Fx.muscles)
        db.exerciseDao().insertAll(listOf(Fx.exercise("bench", "chest", name = "Panca"), Fx.exercise("row", "back", name = "Rematore")))
        db.planDao().insert(Fx.plan())
        db.planDayDao().insertAll(listOf(Fx.day("d1", weekday = 4, label = "Push"), Fx.day("d2", weekday = 5, order = 1, label = "Pull")))
        db.planExerciseDao().insertAll(
            listOf(
                Fx.pe("x1", "d1", "bench", 0, sets = 3, rest = 120, target = 50.0),
                Fx.pe("x2", "d1", "row", 1, sets = 2, rest = 90),
                Fx.pe("y1", "d2", "row", 0, sets = 3, rest = 90),
            )
        )
    }

    @After fun tearDown() = db.close()

    private fun engine() = SessionEngine(store, PlanRepository(db).also { it.clock = clock }, SessionRepository(db), ExerciseRepository(db), clock)

    @Test fun open_thenNewEngineRestore_keepsExerciseAndInputs() = runBlocking {
        val e = engine()
        assertEquals(OpenResult.Opened, e.open("d1"))
        e.completeSet()
        e.nextExercise()
        e.onWeightChange("33")
        val restored = engine()
        restored.restore()
        val s = restored.state.value!!
        assertEquals(1, s.exerciseIndex)
        assertEquals("Rematore", s.exerciseName)
        assertEquals("33", s.weightInput)
    }

    @Test fun leave_withoutSets_discards() = runBlocking {
        val e = engine()
        e.open("d1")
        e.leave()
        assertNull(e.state.value)
        assertNull(store.load())
        assertTrue(db.workoutSessionDao().getRecent(10).first().isEmpty())
    }

    @Test fun leave_afterASet_staysOpen() = runBlocking {
        val e = engine()
        e.open("d1"); e.completeSet(); e.leave()
        assertNotNull(e.state.value)
        assertNotNull(store.load())
    }

    @Test fun open_otherDay_returnsOtherOpen() = runBlocking {
        val e = engine()
        e.open("d1"); e.completeSet()
        assertEquals(OpenResult.OtherOpen("Push", "Pull"), e.open("d2"))
        assertEquals("d1", e.active.value!!.planDayId)
    }

    @Test fun finishAndOpen_closesOldAndOpensNew() = runBlocking {
        val e = engine()
        e.open("d1"); e.completeSet()
        assertEquals(OpenResult.Opened, e.finishAndOpen("d2"))
        assertEquals("d2", e.active.value!!.planDayId)
        assertEquals(1, db.workoutSessionDao().getRecent(10).first().size)
    }

    @Test fun open_sameDay_resumes() = runBlocking {
        val e = engine()
        e.open("d1"); e.completeSet()
        assertEquals(OpenResult.Opened, e.open("d1"))
        assertTrue(e.state.value!!.sets[0].completed)
    }

    @Test fun open_unknownDay_isNotFound() = runBlocking {
        assertEquals(OpenResult.NotFound, engine().open("nope"))
    }

    @Test fun frozenDay_ignoresPlanEdits() = runBlocking {
        val e = engine()
        e.open("d1")
        db.planExerciseDao().deleteById("x2")
        e.completeSet()
        assertEquals(2, e.state.value!!.exerciseCount)
    }

    @Test fun finish_afterPlanArchived_stillPersists() = runBlocking {
        val e = engine()
        e.open("d1"); e.completeSet()
        clock.advanceSeconds(600)
        PlanRepository(db).archivePlan("p1")
        e.finish()
        assertNull(e.state.value)
        assertEquals(600, db.workoutSessionDao().getRecent(1).first().single().durationSec)
    }

    @Test fun completeSet_twiceQuickly_logsOnce() = runBlocking {
        val e = engine()
        e.open("d1")
        listOf(launch { e.completeSet() }, launch { e.completeSet() }).joinAll()
        // il secondo tocco entro un secondo dal primo è lo stesso gesto: una sola serie
        assertEquals(1, db.setLogDao().getAllSince(0).first().size)
    }

    @Test fun restore_afterRestEnded_hasNoRest() = runBlocking {
        val e = engine()
        e.open("d1"); e.completeSet()
        assertNotNull(e.state.value!!.restEndsAt)
        clock.advanceSeconds(500)
        val restored = engine()
        restored.restore()
        assertNull(restored.state.value!!.restEndsAt)
    }

    @Test fun staleSession_isClosedOnRestore() = runBlocking {
        val e = engine()
        e.open("d1"); e.completeSet()
        clock.advanceSeconds(300); e.completeSet()
        clock.advanceSeconds(7 * 3600L)
        val restored = engine()
        restored.restore()
        assertNull(restored.state.value)
        assertNull(store.load())
        assertEquals(300, db.workoutSessionDao().getRecent(1).first().single().durationSec)
    }

    @Test fun missingSets_countsRemaining() = runBlocking {
        val e = engine()
        e.open("d1"); e.completeSet()
        assertEquals(4 to 2, e.missingSets())
    }

    @Test fun restore_lastTime_isPreviousSessionNotCurrent() = runBlocking {
        val old = start.minusSeconds(3 * 86_400).toEpochMilli()
        db.workoutSessionDao().insert(Fx.session("old", old, "d1"))
        db.setLogDao().insertAll(listOf(Fx.log("o0", "old", "bench", 0, 40.0, 10, old)))
        val e = engine()
        e.open("d1"); e.onWeightChange("60"); e.completeSet()
        val restored = engine()
        restored.restore()
        val s = restored.state.value!!
        assertEquals(listOf(40.0), s.lastTime.map { it.weight })
    }

    @Test fun closeIfStale_usesLastSetTime() = runBlocking {
        val e = engine()
        e.open("d1"); e.completeSet()
        clock.advanceSeconds(300); e.completeSet()
        clock.advanceSeconds(7 * 3600L)
        e.closeIfStale()
        assertNull(e.state.value)
        assertEquals(300, db.workoutSessionDao().getRecent(1).first().single().durationSec)
    }

    @Test fun closeIfStale_freshSession_staysOpen() = runBlocking {
        val e = engine()
        e.open("d1"); e.completeSet()
        clock.advanceSeconds(3600)
        e.closeIfStale()
        assertNotNull(e.state.value)
    }

    @Test fun open_staleSession_isClosedFirst() = runBlocking {
        val e = engine()
        e.open("d1"); e.completeSet()
        clock.advanceSeconds(7 * 3600L)
        assertEquals(OpenResult.Opened, e.open("d2"))
        assertEquals("d2", e.active.value!!.planDayId)
    }

    @Test fun restore_zeroSetSession_isDiscarded() = runBlocking {
        engine().open("d1")
        val restored = engine()
        restored.restore()
        assertNull(restored.state.value)
        assertNull(store.load())
    }

    @Test fun restored_isTrueAfterRestore_evenWithNothingSaved() = runBlocking {
        val e = engine()
        assertEquals(false, e.restored.value)
        e.restore()
        assertEquals(true, e.restored.value)
    }
}
