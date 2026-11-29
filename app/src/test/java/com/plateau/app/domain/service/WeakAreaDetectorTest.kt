package com.plateau.app.domain.service

import com.plateau.app.Fx
import com.plateau.app.MutableClock
import com.plateau.app.TestDb
import com.plateau.app.data.repository.ProgressRepository
import com.plateau.app.domain.model.PhotoComparison
import com.plateau.app.domain.model.RegionMetric
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

class WeakAreaDetectorTest {
    private fun comparison(vararg changes: Pair<Region, Double>) = PhotoComparison(
        "a", "b", 0.0, 0.9,
        changes.associate { (r, c) -> r.name to RegionMetric(r.name, c, 0.9, c > 0) }
    )

    private val lagArms = comparison(Region.SHOULDERS to 3.0, Region.CHEST to 3.0, Region.ARMS to 0.5, Region.THIGHS to 3.0)
    private val catalog = listOf(
        Fx.exercise("curl_a", "biceps", compound = false), Fx.exercise("curl_b", "biceps", compound = false),
        Fx.exercise("chin", "biceps", compound = true), Fx.exercise("curl_c", "biceps", compound = false),
        Fx.exercise("push", "triceps", compound = false)
    )
    private val okVolume = mapOf("shoulders" to 12, "rear_delts" to 12, "chest" to 12, "biceps" to 12, "triceps" to 12, "quads" to 12, "hamstrings" to 12)

    @Test fun laggingAndLowVolume_isFlagged_withMissingSets() {
        val w = WeakAreaDetector.detect(lagArms, okVolume + ("biceps" to 4), 2, emptySet(), catalog).single()
        assertEquals("ARMS", w.regionName)
        assertEquals(4, w.weeklyVolume); assertEquals(12, w.targetWeeklyVolume)
        assertEquals("Aggiungi 8 serie settimanali per bicipiti", w.suggestion)
    }

    @Test fun laggingButVolumeOk_isNotFlagged() = assertTrue(WeakAreaDetector.detect(lagArms, okVolume, 2, emptySet(), catalog).isEmpty())

    @Test fun lowVolumeButGrowingFine_isNotFlagged() {
        val even = comparison(Region.SHOULDERS to 3.0, Region.CHEST to 3.0, Region.ARMS to 3.0)
        assertTrue(WeakAreaDetector.detect(even, okVolume + ("biceps" to 2), 2, emptySet(), catalog).isEmpty())
    }

    @Test fun recommendedExercises_belongToMuscle_andAreNotInPlan() {
        val w = WeakAreaDetector.detect(lagArms, okVolume + ("biceps" to 4), 2, setOf("curl_a"), catalog).single()
        assertEquals(listOf("chin", "curl_b", "curl_c"), w.recommendedExercises)
        assertTrue(w.recommendedExercises.size <= 3)
    }

    @Test fun suggestion_neverMentionsKcal() {
        val w = WeakAreaDetector.detect(lagArms, okVolume + ("biceps" to 0), 1, emptySet(), catalog).single()
        assertFalse(w.suggestion.contains("kcal", ignoreCase = true) || w.suggestion.contains("calor", ignoreCase = true))
    }
}

@RunWith(RobolectricTestRunner::class)
class WeeklySetsAverageTest {
    @Test fun weeklySetsAreAveragedOverLast4Weeks() = runBlocking {
        val db = TestDb.create()
        db.muscleGroupDao().insertAll(Fx.muscles)
        db.exerciseDao().insertAll(listOf(Fx.exercise("curl", "biceps")))
        val now = Instant.parse("2026-11-26T12:00:00Z")
        db.workoutSessionDao().insert(Fx.session("s"))
        val day = 86_400_000L
        db.setLogDao().insertAll((0 until 16).map { Fx.log("l$it", "s", "curl", it, 10.0, 10, now.toEpochMilli() - (it % 4) * 7 * day) } +
            Fx.log("old", "s", "curl", 99, 10.0, 10, now.toEpochMilli() - 40 * day))
        val repo = ProgressRepository(db).also { it.clock = MutableClock(now) }
        assertEquals(mapOf("biceps" to 4), repo.averageWeeklySetsByMuscle())
        db.close()
    }
}
