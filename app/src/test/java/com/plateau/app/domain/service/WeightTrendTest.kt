package com.plateau.app.domain.service

import com.plateau.app.data.local.entity.BodyMetric
import com.plateau.app.data.repository.KcalAdjustmentStore
import com.plateau.app.domain.model.GoalType
import com.plateau.app.testDataStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.ZoneOffset

class WeightTrendTest {
    private val today = LocalDate.of(2026, 11, 26)
    private val z = ZoneOffset.UTC
    private fun m(daysAgo: Long, w: Double) = BodyMetric(today.minusDays(daysAgo).atStartOfDay(z).toInstant().toEpochMilli(), w)

    @Test fun movingAverage7_averagesLast7Days() =
        assertEquals(81.0, WeightTrend.movingAverage7(listOf(m(0, 80.0), m(3, 81.0), m(6, 82.0), m(7, 99.0)), today, z)!!, 1e-9)

    @Test fun movingAverage7_lessThan3Points_isNull() = assertNull(WeightTrend.movingAverage7(listOf(m(0, 80.0), m(1, 81.0)), today, z))

    @Test fun weeklyChangePercent_comparesLast7WithPrevious7() {
        val data = listOf(m(0, 81.0), m(2, 81.0), m(4, 81.0), m(7, 80.0), m(9, 80.0), m(12, 80.0))
        assertEquals(1.25, WeightTrend.weeklyChangePercent(data, today, z)!!, 1e-9)
    }

    @Test fun weeklyChangePercent_missingWindow_isNull() =
        assertNull(WeightTrend.weeklyChangePercent(listOf(m(0, 81.0), m(2, 81.0), m(4, 81.0), m(8, 80.0)), today, z))
}

class AdaptiveKcalTest {
    private fun next(goal: GoalType, pct: Double?, cur: Int = 0) = AdaptiveKcal.nextAdjustment(goal, pct, cur)

    @Test fun bulk() {
        assertEquals(100, next(GoalType.BULK, 0.1)); assertEquals(-100, next(GoalType.BULK, 0.6)); assertEquals(0, next(GoalType.BULK, 0.35))
    }

    @Test fun cut() {
        assertEquals(-100, next(GoalType.CUT, -0.2)); assertEquals(100, next(GoalType.CUT, -1.4)); assertEquals(0, next(GoalType.CUT, -0.7))
    }

    @Test fun maintenanceAndNull_unchanged() {
        assertEquals(50, next(GoalType.MAINTENANCE, 2.0, 50)); assertEquals(100, next(GoalType.BULK, null, 100))
    }

    @Test fun totalStaysWithin300() {
        assertEquals(300, next(GoalType.BULK, 0.0, 300)); assertEquals(-300, next(GoalType.CUT, 0.0, -300))
    }
}

@RunWith(RobolectricTestRunner::class)
class KcalAdjustmentStoreTest {
    @Test fun applyIfDue_secondCallWithin7Days_isNoOp() = runBlocking {
        val store = KcalAdjustmentStore(testDataStore())
        val day = LocalDate.of(2026, 11, 26)
        assertEquals(100, store.applyIfDue(GoalType.BULK, 0.1, day))
        assertEquals(100, store.applyIfDue(GoalType.BULK, 0.1, day.plusDays(6)))
        assertEquals(200, store.applyIfDue(GoalType.BULK, 0.1, day.plusDays(7)))
        assertEquals(200, store.get())
    }
}
