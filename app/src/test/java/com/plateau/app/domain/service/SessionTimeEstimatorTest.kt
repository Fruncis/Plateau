package com.plateau.app.domain.service

import com.plateau.app.Fx
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionTimeEstimatorTest {
    private val ex = Fx.exercise("a")

    @Test fun fourSetsRest120_is16Minutes() = assertEquals(16, SessionTimeEstimator.minutes(listOf(PlannedItem(ex, 4, 120))))

    @Test fun partialMinute_roundsUp() {
        // 4 × (45 + 119) + 300 = 956 s; + 1 serie da 5 s di recupero non serve: costruiamo 961 s
        val items = listOf(PlannedItem(ex, 4, 120), PlannedItem(ex, 1, -44)) // 960 + 1 = 961
        assertEquals(961, SessionTimeEstimator.seconds(items))
        assertEquals(17, SessionTimeEstimator.minutes(items))
    }

    @Test fun emptyList_isZero() = assertEquals(0, SessionTimeEstimator.minutes(emptyList()))

    @Test fun defaultRest_compound120_isolation75() {
        assertEquals(120, SessionTimeEstimator.defaultRestSec(true))
        assertEquals(75, SessionTimeEstimator.defaultRestSec(false))
    }
}
