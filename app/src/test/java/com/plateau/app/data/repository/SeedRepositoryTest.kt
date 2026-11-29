package com.plateau.app.data.repository

import com.plateau.app.TestDb
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.seed.CatalogSeed
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SeedRepositoryTest {
    private lateinit var db: PlateauDatabase
    private lateinit var repo: SeedRepository

    @Before fun setUp() { db = TestDb.create(); repo = SeedRepository(db) }
    @After fun tearDown() = db.close()

    @Test fun seedIfEmpty_insertsMuscleGroupsAndExercises() = runTest {
        repo.seedIfEmpty()
        assertEquals(CatalogSeed.muscleGroups.size, db.muscleGroupDao().getAllList().size)
        assertEquals(CatalogSeed.exercises.size, db.exerciseDao().getAll().first().size)
    }

    @Test fun seedIfEmpty_calledTwice_insertsNothingTheSecondTime() = runTest {
        repo.seedIfEmpty()
        val first = db.exerciseDao().getAll().first().size
        repo.seedIfEmpty()
        assertEquals(first, db.exerciseDao().getAll().first().size)
        assertEquals(CatalogSeed.muscleGroups.size, db.muscleGroupDao().getAllList().size)
    }

    @Test fun seedIfEmpty_interruptedAfterMuscleGroups_recovers() = runTest {
        db.muscleGroupDao().insertAll(CatalogSeed.muscleGroups)
        repo.seedIfEmpty()
        assertEquals(CatalogSeed.exercises.size, db.exerciseDao().getAll().first().size)
    }

    @Test fun seedIfEmpty_doesNotOverwriteUserExercises() = runTest {
        repo.seedIfEmpty()
        val catalogId = CatalogSeed.exercises.first().id
        val edited = db.exerciseDao().getById(catalogId)!!.copy(name = "Mia panca", source = "user")
        val custom = CatalogSeed.exercises.first().copy(id = "user_1", name = "Custom", source = "user")
        db.exerciseDao().insertAll(listOf(edited, custom))
        repo.seedIfEmpty()
        assertEquals("Mia panca", db.exerciseDao().getById(catalogId)!!.name)
        assertEquals("Custom", db.exerciseDao().getById("user_1")!!.name)
    }
}
