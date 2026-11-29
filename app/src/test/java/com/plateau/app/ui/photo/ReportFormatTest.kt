package com.plateau.app.ui.photo

import com.plateau.app.domain.model.RegionMetric
import com.plateau.app.ui.photo.components.blockMessage
import com.plateau.app.ui.photo.components.regionLabel
import com.plateau.app.domain.service.BlockReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportFormatTest {
    @Test fun change_formatsWithItalianDecimalAndMargin() {
        assertEquals("+3,0% ±1,0", ReportFormat.change(3.0, 1.0))
        assertEquals("−2,4% ±1,5", ReportFormat.change(-2.4, 1.5))
    }

    @Test fun overlay_showsTextForEachRegion_notOnlyColor() {
        assertEquals("▲ Spalle +3,0% ±1,5", regionLabel("SHOULDERS", RegionMetric("SHOULDERS", 3.0, 0.9, true, 1.5, 4.5, true)))
        assertEquals("≈ Vita +0,5% ±1,5", regionLabel("WAIST", RegionMetric("WAIST", 0.5, 0.9, true, -1.0, 2.0, false)))
        assertTrue(regionLabel("ARMS", RegionMetric("ARMS", -2.0, 0.9, false, -3.5, -0.5, true)).startsWith("▼ Braccia"))
    }

    @Test fun kcalCard_blocked_showsReason_andNoNumbers() =
        BlockReason.entries.forEach { assertFalse(blockMessage(it).any(Char::isDigit) && blockMessage(it).contains("kcal")) }

    @Test fun disclaimer_isTheRequiredText() = assertEquals("Stima indicativa, non è un consiglio medico", ReportFormat.DISCLAIMER)
}
