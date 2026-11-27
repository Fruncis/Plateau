package com.plateau.app.data.repository

import com.plateau.app.Fx
import com.plateau.app.TestDb
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.domain.model.CustomExerciseDraft
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExerciseRepositoryCustomTest {
    private lateinit var db: PlateauDatabase
    private lateinit var repo: ExerciseRepository

    @Before fun setUp() = runBlocking {
        db = TestDb.create(); repo = ExerciseRepository(db)
        db.muscleGroupDao().insertAll(Fx.muscles)
    }

    @After fun tearDown() = db.close()

    @Test fun createCustom_persistsFields() = runBlocking {
        val ex = repo.createCustomExercise(CustomExerciseDraft("Croci strane", "chest"))
        val stored = db.exerciseDao().getById(ex.id)!!
        assertEquals("imported", stored.source)
        assertEquals("[\"Croci strane\"]", stored.aliases)
        assertEquals(2, stored.difficulty)
        assertFalse(stored.isCompound)
        assertEquals("bodyweight", stored.equipment)
    }

    @Test fun createCustom_patternFollowsMuscleMapping() = runBlocking {
        val expected = mapOf(
            "chest" to "push", "shoulders" to "push", "triceps" to "push",
            "back" to "pull", "biceps" to "pull", "rear_delts" to "pull", "traps" to "pull", "forearms" to "pull",
            "lower_back" to "hinge", "hamstrings" to "hinge", "glutes" to "hinge",
            "quads" to "squat", "calves" to "squat", "abs" to "core"
        )
        expected.forEach { (muscle, pattern) ->
            assertEquals(muscle, pattern, repo.createCustomExercise(CustomExerciseDraft("X $muscle", muscle)).movementPattern)
        }
    }
}
