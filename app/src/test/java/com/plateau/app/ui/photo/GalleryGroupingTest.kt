package com.plateau.app.ui.photo

import com.plateau.app.data.local.entity.BodyPhoto
import com.plateau.app.ui.photo.gallery.groupByMonth
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class GalleryGroupingTest {
    private val zone = ZoneId.of("Europe/Rome")
    private fun photo(id: String, y: Int, m: Int, d: Int) =
        BodyPhoto(id, LocalDate.of(y, m, d).atTime(10, 0).atZone(zone).toInstant().toEpochMilli(), "front", "/$id.jpg", 0.9, "BULK")

    @Test
    fun groupsByMonthNewestFirst() {
        val groups = groupByMonth(listOf(photo("d3", 2026, 12, 3), photo("d14", 2026, 12, 14), photo("n20", 2026, 11, 20)), zone)
        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 11)), groups.map { it.first })
        assertEquals(listOf("d14", "d3"), groups[0].second.map { it.id })
        assertEquals(listOf("n20"), groups[1].second.map { it.id })
    }
}
