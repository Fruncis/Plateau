package com.plateau.app.data.repository

import com.plateau.app.Fx
import com.plateau.app.TestDb
import com.plateau.app.data.local.PlateauDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SessionRepositoryTest {
    private lateinit var db: PlateauDatabase
    private lateinit var repo: SessionRepository

    @Before fun setUp() = runBlocking {
        db = TestDb.create(); repo = SessionRepository(db)
        db.muscleGroupDao().insertAll(Fx.muscles)
        db.exerciseDao().insertAll(listOf(Fx.exercise("a")))
    }

    @After fun tearDown() = db.close()

    @Test fun endSession_persistsDuration() = runBlocking {
        val s = repo.startSession(null, 1000L)
        repo.endSession(s.id, 1800)
        val stored = repo.observeSession(s.id).first()!!
        assertEquals(1800, stored.durationSec)
        assertEquals(1000L, stored.date)
    }

    @Test fun logSet_isObservableBySession() = runBlocking {
        val s = repo.startSession(null, 1000L)
        repo.logSet(Fx.log("l1", s.id, "a", 0, 60.0, 8, 1000L))
        assertEquals(1, repo.getSetsForSession(s.id).first().size)
    }

    @Test fun getLastSetForExercise_returnsMostRecent() = runBlocking {
        val s = repo.startSession(null, 1000L)
        repo.logSet(Fx.log("l1", s.id, "a", 0, 60.0, 8, 1000L))
        repo.logSet(Fx.log("l2", s.id, "a", 1, 62.5, 7, 2000L))
        val last = repo.getLastSetForExercise("a")!!
        assertEquals(62.5, last.weight, 0.0)
        assertEquals(7, last.reps)
    }
}
