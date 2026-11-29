package com.plateau.app.data.repository

import com.plateau.app.Fx
import com.plateau.app.TestDb
import com.plateau.app.data.local.PlateauDatabase
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class PlanRepositoryDetailTest {
    private lateinit var db: PlateauDatabase
    private lateinit var repo: PlanRepository
    private val day = PlanRepository.DAY_MS

    @Before fun setUp() = runBlocking {
        db = TestDb.create()
        repo = PlanRepository(db).also { it.clock = Clock.fixed(Instant.ofEpochMilli(10 * day), ZoneOffset.UTC) }
        db.muscleGroupDao().insertAll(Fx.muscles)
        db.exerciseDao().insertAll(listOf(Fx.exercise("a"), Fx.exercise("b")))
    }

    @After fun tearDown() = db.close()

    @Test fun getActivePlanDetail_emitsNull_whenNoActivePlan() = runBlocking {
        db.planDao().insert(Fx.plan(status = "archived"))
        assertNull(repo.getActivePlanDetail().first())
    }

    @Test fun getActivePlanDetail_reEmits_whenExerciseAddedToDay() = runBlocking {
        db.planDao().insert(Fx.plan())
        db.planDayDao().insertAll(listOf(Fx.day("d1")))
        assertEquals(0, repo.getActivePlanDetail().first()!!.days[0].exercises.size)
        db.planExerciseDao().insertAll(listOf(Fx.pe("x", "d1", "a")))
        val updated = withTimeout(5_000) {
            repo.getActivePlanDetail().filter { it!!.days[0].exercises.size == 1 }.first()
        }
        assertEquals("a", updated!!.days[0].exercises[0].exercise.id)
    }

    @Test fun getActivePlanDetail_reEmits_whenSetLogged() = runBlocking {
        db.planDao().insert(Fx.plan())
        db.planDayDao().insertAll(listOf(Fx.day("d1")))
        db.planExerciseDao().insertAll(listOf(Fx.pe("x", "d1", "a")))
        assertEquals(0, repo.getActivePlanDetail().first()!!.days[0].exercises[0].lastSets.size)
        db.workoutSessionDao().insert(Fx.session("s1", 9 * day))
        db.setLogDao().insertAll(listOf(Fx.log("l1", "s1", "a", 0, 60.0, 8, 9 * day)))
        val updated = withTimeout(5_000) {
            repo.getActivePlanDetail().filter { it!!.days[0].exercises[0].lastSets.isNotEmpty() }.first()
        }
        assertEquals(60.0, updated!!.days[0].exercises[0].lastSets[0].weight, 0.0)
    }
}
