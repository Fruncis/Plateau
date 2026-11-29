package com.plateau.app.data.repository

import com.plateau.app.Fx
import com.plateau.app.TestDb
import com.plateau.app.data.local.PlateauDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class ProgressRepositoryTest {
    private val rome = ZoneId.of("Europe/Rome")
    private val day = ProgressRepository.DAY_MS
    private lateinit var db: PlateauDatabase
    private lateinit var repo: ProgressRepository
    private var n = 0

    private fun millis(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0) =
        LocalDateTime.of(y, m, d, h, min).atZone(rome).toInstant().toEpochMilli()

    private val now = millis(2026, 11, 26, 12) // giovedì

    @Before fun setUp() = runBlocking {
        db = TestDb.create()
        repo = ProgressRepository(db).also { it.clock = Clock.fixed(Instant.ofEpochMilli(now), rome) }
        db.muscleGroupDao().insertAll(Fx.muscles)
        db.exerciseDao().insertAll(
            listOf(Fx.exercise("bench", "chest", name = "Panca"), Fx.exercise("squat", "quads", name = "Squat"))
        )
    }

    @After fun tearDown() = db.close()

    private suspend fun log(ex: String, w: Double, reps: Int, at: Long, session: String = "s${n}", idx: Int = 0) {
        if (db.workoutSessionDao().getById(session) == null) db.workoutSessionDao().insert(Fx.session(session, at))
        db.setLogDao().insertAll(listOf(Fx.log("l${n++}", session, ex, idx, w, reps, at)))
    }

    @Test fun getE1RMTrend_noLogs_isNull() = runBlocking {
        assertNull(repo.getE1RMTrend("bench").first())
    }

    @Test fun getE1RMTrend_usesBestPerDay_andChangeOverWindow() = runBlocking {
        val start = now - 25 * day
        log("bench", 50.0, 8, now - 40 * day) // fuori finestra
        log("bench", 60.0, 8, start)          // 76.0
        log("bench", 55.0, 8, start + 1000)   // stesso giorno, peggiore
        log("bench", 62.5, 8, start + 7 * day)  // 79.17
        log("bench", 65.0, 8, start + 19 * day) // 82.33
        val t = repo.getE1RMTrend("bench").first()!!
        assertEquals(3, t.dataPoints.size)
        assertEquals(82.333, t.currentE1RM, 1e-3)
        assertEquals(6.333, t.change30Days, 1e-3)
    }

    @Test fun getVolumeMetrics_countsOnlyThatMuscle_perWeek() = runBlocking {
        val thisWeek = millis(2026, 11, 23)
        log("bench", 100.0, 5, now - 1000, "a", 0)
        log("bench", 100.0, 5, now - 2000, "a", 1)
        log("bench", 70.0, 10, thisWeek - 1000, "b")
        log("squat", 200.0, 5, now - 1000, "c")
        val m = repo.getVolumeMetrics("chest", weeks = 4, now = now, zone = rome).first()!!
        assertEquals(listOf(0.0, 0.0, 700.0, 1000.0), m.weeklyData.map { it.volume })
        assertEquals(listOf(0, 0, 1, 2), m.weeklyData.map { it.sets })
        assertEquals(2, m.weeklySets)
        assertEquals(1000.0, m.weeklyVolume, 0.0)
        assertEquals(850.0, m.targetVolume, 0.0)
        assertNull(repo.getVolumeMetrics("ghost", weeks = 3, now = now, zone = rome).first())
    }

    @Test fun getRecentPRs_listsOnlyStrictImprovements_mostRecentFirst() = runBlocking {
        log("bench", 60.0, 8, now - 20 * day)
        log("bench", 60.0, 8, now - 15 * day) // uguale: non PR
        log("bench", 62.5, 8, now - 10 * day) // PR
        log("bench", 65.0, 8, now - 2 * day)  // PR
        log("squat", 100.0, 5, now - 3 * day) // prima serie: non PR
        val prs = repo.getRecentPRs(now = now).first()
        assertEquals(listOf(65.0, 62.5), prs.map { it.weight })
    }

    @Test fun getRecentPRs_isNewTrue_onlyWithinLast7Days() = runBlocking {
        log("bench", 60.0, 8, now - 20 * day)
        log("bench", 62.5, 8, now - 10 * day)
        log("bench", 65.0, 8, now - 7 * day)
        val prs = repo.getRecentPRs(now = now).first()
        assertTrue(prs[0].isNew)
        assertFalse(prs[1].isNew)
    }

    @Test fun getDoubleProgressionSuggestions_usesPlanRepRange() = runBlocking {
        log("bench", 60.0, 10, now - 1000, "x", 0)
        log("bench", 60.0, 10, now - 900, "x", 1)
        val atTop = repo.getDoubleProgressionSuggestions(listOf(ProgressionTarget("bench", "Panca", 2, 8, 10))).first()
        assertEquals(62.5, atTop.single().suggestedWeight, 0.0)
        val notTop = repo.getDoubleProgressionSuggestions(listOf(ProgressionTarget("bench", "Panca", 2, 10, 12))).first()
        assertEquals(60.0, notTop.single().suggestedWeight, 0.0)
        assertEquals(11, notTop.single().targetReps)
    }

    @Test fun weeklySetsByMuscle_groupsByPrimaryMuscle() = runBlocking {
        log("bench", 60.0, 8, now - 1000, "a", 0)
        log("bench", 60.0, 8, now - 900, "a", 1)
        log("squat", 100.0, 5, now - 800, "b")
        log("squat", 100.0, 5, now - 30 * day, "c")
        val sets = repo.weeklySetsByMuscle(now - 7 * day).associate { it.muscleId to it.sets }
        assertEquals(mapOf("chest" to 2, "quads" to 1), sets)
    }

    // 2026-11-23 è un lunedì.
    @Test fun startOfWeek_mondayMidnight_andSundayBelongsToPreviousWeek() {
        assertEquals(millis(2026, 11, 23), startOfWeekMillis(millis(2026, 11, 23, 0, 1), zone = rome))
        assertEquals(millis(2026, 11, 23), startOfWeekMillis(millis(2026, 11, 29, 23, 59), zone = rome))
    }

    @Test fun startOfWeek_isLocalMidnightAcrossDst() {
        val monday = millis(2027, 3, 22)
        assertEquals(monday, startOfWeekMillis(millis(2027, 3, 28, 23, 59), zone = rome))
        assertEquals(167L * 3_600_000, millis(2027, 3, 29) - monday)
    }
}
