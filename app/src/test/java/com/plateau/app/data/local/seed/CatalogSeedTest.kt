package com.plateau.app.data.local.seed

import com.plateau.app.domain.model.GoalType
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSeedTest {

    private val muscleIds = CatalogSeed.muscleGroups.map { it.id }.toSet()

    @Test fun exerciseIds_areUnique() {
        assertEquals(CatalogSeed.muscleGroups.size, muscleIds.size)
        assertEquals(CatalogSeed.exercises.size, CatalogSeed.exercises.map { it.id }.toSet().size)
    }

    @Test fun everyExercise_referencesExistingMuscleGroup() {
        val bad = CatalogSeed.exercises.filter {
            it.primaryMuscleId !in muscleIds || (it.secondaryMuscleId != null && it.secondaryMuscleId !in muscleIds)
        }.map { it.id }
        assertTrue("Unknown muscle in: $bad", bad.isEmpty())
    }

    @Test fun aliases_areValidJsonStringArrays() {
        CatalogSeed.exercises.forEach { Json.decodeFromString(ListSerializer(String.serializer()), it.aliases) }
    }

    @Test fun namesAreNotBlank() {
        assertTrue(CatalogSeed.muscleGroups.all { it.name.isNotBlank() && it.nameEn.isNotBlank() })
        assertTrue(CatalogSeed.exercises.all { it.name.isNotBlank() })
    }

    @Test fun mainGroups_haveEnoughExercises() {
        val groups = listOf("chest", "back", "quads", "hamstrings", "glutes", "shoulders", "biceps", "triceps", "calves", "abs")
        val problems = groups.mapNotNull { g ->
            val all = CatalogSeed.exercises.filter { it.primaryMuscleId == g }
            val easy = all.count { it.difficulty == 1 }
            if (all.size < 4 || easy < 2) "$g: ${all.size} esercizi, $easy beginner" else null
        }
        assertTrue(problems.joinToString(), problems.isEmpty())
    }

    @Test fun fundamentalIds_allExistInCatalog() {
        val ids = CatalogSeed.exercises.map { it.id }.toSet()
        assertEquals(5, CatalogSeed.fundamentalIds.size)
        assertTrue(CatalogSeed.fundamentalIds.all { it in ids })
    }

    @Test fun goalTypeFrom_unknownOrNull_isMaintenance() {
        assertEquals(GoalType.MAINTENANCE, GoalType.from(null))
        assertEquals(GoalType.MAINTENANCE, GoalType.from("boh"))
        assertEquals(GoalType.BULK, GoalType.from("BULK"))
        assertEquals(GoalType.CUT, GoalType.from("cut"))
    }
}
