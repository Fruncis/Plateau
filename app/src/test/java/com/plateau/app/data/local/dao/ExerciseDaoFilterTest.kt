package com.plateau.app.data.local.dao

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
class ExerciseDaoFilterTest {
    private lateinit var db: PlateauDatabase

    @Before fun setUp() = runBlocking {
        db = TestDb.create()
        db.muscleGroupDao().insertAll(Fx.muscles)
        db.exerciseDao().insertAll(
            listOf(
                Fx.exercise("e1", "chest", difficulty = 1, name = "Panca piana", aliases = "[\"Bench press\"]"),
                Fx.exercise("e2", "chest", difficulty = 2, name = "Panca inclinata"),
                Fx.exercise("e3", "chest", difficulty = 3, name = "Panca avanzata"),
                Fx.exercise("e4", "triceps", difficulty = 1, name = "Dip", secondary = "chest"),
                Fx.exercise("e5", "quads", difficulty = 2, name = "Squat")
            )
        )
    }

    @After fun tearDown() = db.close()

    private suspend fun ids(muscle: String? = null, difficulty: Int? = null, search: String? = null) =
        db.exerciseDao().getFiltered(muscle, null, difficulty, null, search).first().map { it.id }.toSet()

    @Test fun filterByDifficulty2_returnsLevels1And2() = runBlocking { assertEquals(setOf("e1", "e2", "e4", "e5"), ids(difficulty = 2)) }

    @Test fun filterByMuscle_includesPrimaryAndSecondary() = runBlocking { assertEquals(setOf("e1", "e2", "e3", "e4"), ids(muscle = "chest")) }

    @Test fun filterByMuscleAndDifficulty_combine() = runBlocking { assertEquals(setOf("e1", "e4"), ids(muscle = "chest", difficulty = 1)) }

    @Test fun searchMatchesNameAndAliases() = runBlocking {
        assertEquals(setOf("e1"), ids(search = "bench"))
        assertEquals(setOf("e1", "e2", "e3"), ids(search = "panca"))
    }
}
