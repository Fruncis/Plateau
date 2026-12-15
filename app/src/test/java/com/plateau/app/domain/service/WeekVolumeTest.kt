package com.plateau.app.domain.service

import com.plateau.app.domain.model.WeeklyVolumePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeekVolumeTest {
    private fun weeks(vararg v: Double) = v.mapIndexed { i, x -> WeeklyVolumePoint(i.toLong(), x) }

    @Test fun vsAverage_comparesWithOtherWeeks() = assertEquals(100, vsAverage(weeks(100.0, 200.0, 300.0), 2))

    @Test fun vsAverage_singleWeek_isNull() = assertNull(vsAverage(weeks(0.0, 0.0, 500.0), 2))

    @Test fun vsAverage_ignoresEmptyWeeks() = assertEquals(-50, vsAverage(weeks(0.0, 100.0, 200.0), 1))

    @Test fun vsAverage_selectedEmptyWeek_isMinus100() = assertEquals(-100, vsAverage(weeks(0.0, 100.0, 200.0), 0))
}
