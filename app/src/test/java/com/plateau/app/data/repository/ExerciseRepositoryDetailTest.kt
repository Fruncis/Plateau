package com.plateau.app.data.repository

import com.plateau.app.Fx
import com.plateau.app.TestDb
import com.plateau.app.data.local.PlateauDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExerciseRepositoryDetailTest {
    private lateinit var db: PlateauDatabase
    private lateinit var repo: ExerciseRepository

    @Before fun setUp() = runBlocking {
        db = TestDb.create(); repo = ExerciseRepository(db)
        db.muscleGroupDao().insertAll(Fx.muscles)
        db.exerciseDao().insertAll(listOf(Fx.exercise("a", muscle = "chest", secondary = "triceps")))
    }

    @After fun tearDown() = db.close()

    @Test fun getExerciseDetail_includesPrimaryAndSecondaryMuscle() = runBlocking {
        val d = repo.getExerciseDetail("a").first()!!
        assertEquals("chest", d.primaryMuscle.id)
        assertEquals("triceps", d.secondaryMuscle!!.id)
    }

    @Test fun getExerciseDetail_unknownId_emitsNull() = runBlocking {
        assertNull(repo.getExerciseDetail("zzz").first())
    }
}
