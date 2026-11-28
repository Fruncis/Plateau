package com.plateau.app.domain.service

import com.plateau.app.domain.model.GoalType
import com.plateau.app.domain.model.Pose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PhotoComparatorTest {
    private fun photo(id: String, q: Double = 0.9, pose: Pose = Pose.FRONT, vararg m: Pair<Region, Double>) =
        AnalyzedPhoto(id, pose, LocalDate.of(2026, 11, 1), q, m.associate { (r, v) -> r to RegionMeasure(v) })

    private val base = arrayOf(Region.SHOULDERS to 1.0, Region.ARMS to 0.25, Region.WAIST to 0.6, Region.CHEST to 0.8)

    private fun available(cur: AnalyzedPhoto, prev: AnalyzedPhoto, goal: GoalType) =
        (PhotoComparator.compare(cur, prev, goal) as ComparisonResult.Available).comparison

    @Test fun noPrevious_returnsUnavailable_noPrevious() =
        assertEquals(ComparisonResult.Unavailable(UnavailableReason.NO_PREVIOUS), PhotoComparator.compare(photo("a"), null, GoalType.BULK))

    @Test fun differentPose_returnsUnavailable() =
        assertEquals(ComparisonResult.Unavailable(UnavailableReason.DIFFERENT_POSE), PhotoComparator.compare(photo("a"), photo("b", pose = Pose.SIDE), GoalType.BULK))

    @Test fun lowQuality_returnsUnavailable() {
        assertEquals(ComparisonResult.Unavailable(UnavailableReason.LOW_QUALITY), PhotoComparator.compare(photo("a", 0.59), photo("b"), GoalType.BULK))
        assertEquals(ComparisonResult.Unavailable(UnavailableReason.LOW_QUALITY), PhotoComparator.compare(photo("a"), photo("b", 0.5), GoalType.BULK))
    }

    @Test fun bulk_arms_up4Percent_isPositive_withRangeContaining4() {
        val c = available(photo("a", 0.9, Pose.FRONT, Region.ARMS to 0.26), photo("b", 0.9, Pose.FRONT, Region.ARMS to 0.25), GoalType.BULK)
        val arms = c.regionMetrics.getValue("ARMS")
        assertEquals(4.0, arms.changePercent, 1e-9)
        assertTrue(arms.isPositive)
        assertTrue(4.0 in arms.rangeLow..arms.rangeHigh)
    }

    @Test fun cut_waist_down3Percent_isPositive() {
        val c = available(photo("a", 0.9, Pose.FRONT, Region.WAIST to 0.582), photo("b", 0.9, Pose.FRONT, Region.WAIST to 0.6), GoalType.CUT)
        assertEquals(-3.0, c.regionMetrics.getValue("WAIST").changePercent, 1e-9)
        assertTrue(c.regionMetrics.getValue("WAIST").isPositive)
        assertEquals(3.0, c.overallChangePercent, 1e-9)
    }

    @Test fun cut_muscleRegion_down0_5Percent_isStillPositive() {
        val c = available(photo("a", 0.9, Pose.FRONT, Region.CHEST to 0.796), photo("b", 0.9, Pose.FRONT, Region.CHEST to 0.8), GoalType.CUT)
        assertTrue(c.regionMetrics.getValue("CHEST").isPositive)
    }

    @Test fun changeWithinNoise_isNotSignificant() {
        val c = available(photo("a", 0.9, Pose.FRONT, Region.SHOULDERS to 1.01), photo("b", 0.9, Pose.FRONT, Region.SHOULDERS to 1.0), GoalType.BULK)
        assertFalse(c.regionMetrics.getValue("SHOULDERS").significant)
    }

    @Test fun uncertainty_isAtLeast1_5Points_andGrowsAsQualityDrops() {
        assertEquals(1.5, PhotoComparator.uncertainty(0.95), 1e-9)
        assertEquals(4.0, PhotoComparator.uncertainty(0.6), 1e-9)
        val c = available(photo("a", 0.7, Pose.FRONT, *base), photo("b", 0.9, Pose.FRONT, *base), GoalType.BULK)
        val m = c.regionMetrics.getValue("SHOULDERS")
        assertEquals(3.0, m.rangeHigh - m.changePercent, 1e-9)
    }

    @Test fun confidence_isMinOfQualities() =
        assertEquals(0.7, available(photo("a", 0.7, Pose.FRONT, *base), photo("b", 0.9, Pose.FRONT, *base), GoalType.BULK).confidence, 1e-9)

    @Test fun regionMetrics_roundTripJson() {
        val c = available(photo("a", 0.9, Pose.FRONT, *base), photo("b", 0.8, Pose.FRONT, *base), GoalType.BULK)
        assertEquals(c.regionMetrics, PhotoComparator.decode(PhotoComparator.encode(c.regionMetrics)))
        // JSON salvato prima dei nuovi campi: i default mantengono la compatibilità
        val old = PhotoComparator.decode("{\"ARMS\":{\"regionName\":\"ARMS\",\"changePercent\":2.0,\"confidence\":0.8,\"isPositive\":true}}")
        assertEquals(2.0, old.getValue("ARMS").rangeLow, 0.0)
    }
}
