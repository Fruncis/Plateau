package com.plateau.app.ui.session

import androidx.lifecycle.SavedStateHandle
import com.plateau.app.Fx
import com.plateau.app.MainThreadRule
import com.plateau.app.MutableClock
import com.plateau.app.TestDb
import com.plateau.app.awaitValue
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.SessionRepository
import com.plateau.app.data.repository.ActiveSessionStore
import com.plateau.app.domain.usecase.SessionEngine
import com.plateau.app.testDataStore
import com.plateau.app.domain.service.RestTimer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class SessionViewModelTest {
    @get:Rule val main = MainThreadRule()

    private val rome = ZoneId.of("Europe/Rome")
    private val start = LocalDateTime.of(2026, 11, 26, 18, 0).atZone(rome).toInstant()
    private val clock = MutableClock(start, rome)
    private lateinit var db: PlateauDatabase

    @Before fun setUp() = runBlocking {
        db = TestDb.create()
        db.muscleGroupDao().insertAll(Fx.muscles)
        db.exerciseDao().insertAll(listOf(Fx.exercise("bench", "chest", name = "Panca", secondary = "triceps"), Fx.exercise("row", "back")))
        db.planDao().insert(Fx.plan())
        db.planDayDao().insertAll(listOf(Fx.day("d1", weekday = 4, label = "Push")))
        db.planExerciseDao().insertAll(
            listOf(
                Fx.pe("x1", "d1", "bench", 0, sets = 3, repsMin = 8, repsMax = 10, rest = 120, target = 50.0),
                Fx.pe("x2", "d1", "row", 1, sets = 2, repsMin = 10, repsMax = 12, rest = 90)
            )
        )
    }

    @After fun tearDown() = db.close()

    private fun vm(dayId: String = "d1") = SessionViewModel(
        SavedStateHandle(mapOf(SessionViewModel.ARG_PLAN_DAY_ID to dayId)),
        SessionEngine(ActiveSessionStore(testDataStore()), PlanRepository(db).also { it.clock = clock }, SessionRepository(db), ExerciseRepository(db), clock),
    )

    private suspend fun SessionViewModel.loaded() = uiState.awaitValue { !it.isLoading }

    private suspend fun previousSession(vararg sets: Pair<Double, Int>) {
        val at = start.minusSeconds(3 * 86_400).toEpochMilli()
        db.workoutSessionDao().insert(Fx.session("old", at, "d1"))
        db.setLogDao().insertAll(sets.mapIndexed { i, (w, r) -> Fx.log("o$i", "old", "bench", i, w, r, at + i) })
    }

    @Test fun prefill_usesLastSessionWeightAndReps() = runBlocking {
        previousSession(60.0 to 10, 60.0 to 9)
        val s = vm().loaded()
        assertEquals("60", s.weightInput)
        assertEquals("10", s.repsInput)
        assertEquals(2, s.lastTime.size)
        assertEquals(listOf("chest", "triceps"), s.muscleChips)
    }

    @Test fun prefill_fallsBackToPlanTargetWeight() = runBlocking {
        val s = vm().loaded()
        assertEquals("50", s.weightInput)
        assertEquals("8", s.repsInput)
    }

    @Test fun prefill_noHistoryNoTarget_leavesWeightEmptyAndRepsAtRepsMin() = runBlocking {
        val v = vm()
        v.loaded()
        v.onNextExercise()
        val s = v.uiState.awaitValue { it.exerciseIndex == 1 }
        assertEquals("", s.weightInput)
        assertEquals("10", s.repsInput)
    }

    @Test fun completeSet_persistsSetLog_andStartsRestFromPlanRestSec() = runBlocking {
        val v = vm(); v.loaded()
        v.onCompleteSet()
        val s = v.uiState.awaitValue { it.sets[0].completed }
        assertEquals(start.plusSeconds(120), s.restEndsAt)
        assertEquals(1, s.activeSetIndex)
        assertEquals(1, db.setLogDao().getAllSince(0).first().size)
    }

    @Test fun decimalComma_isAccepted() = runBlocking {
        val v = vm(); v.loaded()
        v.onWeightChange("62,5"); v.onRepsChange("8")
        v.onCompleteSet()
        v.uiState.awaitValue { it.sets[0].completed }
        assertEquals(62.5, db.setLogDao().getAllSince(0).first().single().weight, 0.0)
    }

    @Test fun completeSet_rejectsZeroRepsAndNegativeWeight() = runBlocking {
        val v = vm(); v.loaded()
        v.onRepsChange("0"); v.onCompleteSet()
        assertNotNull(v.uiState.awaitValue { it.inputError != null }.inputError)
        v.onRepsChange("8"); v.onWeightChange("-5"); v.onCompleteSet()
        v.uiState.awaitValue { it.inputError != null }
        v.onWeightChange(""); v.onCompleteSet()
        v.uiState.awaitValue { it.inputError != null }
        assertTrue(db.setLogDao().getAllSince(0).first().isEmpty())
        assertTrue(db.workoutSessionDao().getRecent(10).first().isEmpty())
    }

    @Test fun completeSet_rejectsAbsurdWeight() = runBlocking {
        val v = vm(); v.loaded()
        v.onWeightChange("1000,5"); v.onCompleteSet()
        v.uiState.awaitValue { it.inputError != null }
        assertTrue(db.setLogDao().getAllSince(0).first().isEmpty())
    }

    @Test fun backWithoutSets_createsNoSession() = runBlocking {
        val v = vm(); v.loaded()
        v.onFinish()
        v.uiState.awaitValue { it.isFinished }
        assertTrue(db.workoutSessionDao().getRecent(10).first().isEmpty())
    }

    @Test fun finish_persistsDuration() = runBlocking {
        val v = vm(); v.loaded()
        v.onCompleteSet(); v.uiState.awaitValue { it.sets[0].completed }
        clock.advanceSeconds(1500)
        v.onFinish(); v.uiState.awaitValue { it.isFinished }
        assertEquals(1500, db.workoutSessionDao().getRecent(1).first().single().durationSec)
    }

    @Test fun finishAfterMidnight_keepsStartDate() = runBlocking {
        clock.now = LocalDateTime.of(2026, 11, 26, 23, 50).atZone(rome).toInstant()
        val v = vm(); v.loaded()
        v.onCompleteSet(); v.uiState.awaitValue { it.sets[0].completed }
        val startedAt = clock.now.toEpochMilli()
        clock.advanceSeconds(40 * 60)
        v.onFinish(); v.uiState.awaitValue { it.isFinished }
        assertEquals(startedAt, db.workoutSessionDao().getRecent(1).first().single().date)
    }

    @Test fun e1rm_updatesAfterEachSet_andDeltaComparesWithLastTime() = runBlocking {
        previousSession(60.0 to 8)
        val v = vm(); v.loaded()
        v.onWeightChange("62,5"); v.onRepsChange("8"); v.onCompleteSet()
        val s = v.uiState.awaitValue { it.sets[0].completed }
        assertEquals(79.1667, s.e1rm!!, 1e-3)
        assertEquals(79.1667 - 76.0, s.e1rmDelta!!, 1e-3)
    }

    @Test fun restTimer_isComputedFromTimestamps() {
        val now = Instant.ofEpochSecond(1_000)
        assertEquals(72, RestTimer.remainingSeconds(now, now.plusSeconds(72)))
        assertEquals(0, RestTimer.remainingSeconds(now.plusSeconds(100), now.plusSeconds(72)))
    }

    @Test fun onAddSet_appendsRow() = runBlocking {
        val v = vm(); v.loaded()
        v.onAddSet()
        assertEquals(4, v.uiState.awaitValue { it.sets.size == 4 }.sets.size)
    }

    @Test fun nextExercise_movesIndex_andReloadsPrefill() = runBlocking {
        val v = vm(); v.loaded()
        v.onNextExercise()
        val s = v.uiState.awaitValue { it.exerciseIndex == 1 }
        assertEquals("row", s.exerciseName)
        assertEquals(2, s.sets.size)
        assertNull(s.restEndsAt)
    }

    @Test fun unknownDay_isNotFound() = runBlocking {
        assertTrue(vm("nope").loaded().notFound)
    }

    @Test fun back_leavesSessionOpen() = runBlocking {
        val engine = SessionEngine(ActiveSessionStore(testDataStore()), PlanRepository(db).also { it.clock = clock }, SessionRepository(db), ExerciseRepository(db), clock)
        val v = SessionViewModel(SavedStateHandle(mapOf(SessionViewModel.ARG_PLAN_DAY_ID to "d1")), engine)
        v.loaded()
        v.onCompleteSet(); v.uiState.awaitValue { it.sets[0].completed }
        var left = false
        v.onLeave { left = true }
        kotlinx.coroutines.withTimeout(5_000) { while (!left) kotlinx.coroutines.delay(20) }
        assertTrue("then not called", left)
        assertNotNull("session closed", engine.active.value)
    }
}
