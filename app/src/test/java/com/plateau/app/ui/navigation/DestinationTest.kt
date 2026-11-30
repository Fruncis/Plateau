package com.plateau.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DestinationTest {
    @Test fun sessionRoute_embedsPlanDayId() {
        assertEquals("session/abc-123", Destination.sessionRoute("abc-123"))
        val encoded = Destination.sessionRoute("a/b c?d")
        assertFalse(encoded.removePrefix("session/").contains('/'))
        assertFalse(encoded.contains(' '))
        assertFalse(encoded.contains('?'))
    }

    @Test fun tabFor_newTabs() {
        assertEquals(Destination.Home, Destination.tabFor("home"))
        assertEquals(Destination.Plans, Destination.tabFor("plans"))
        assertNull(Destination.tabFor("plans/new"))
        assertNull(Destination.tabFor("plans/generate"))
        assertNull(Destination.tabFor(Destination.DISCOVER_PATTERN))
        assertNull(Destination.tabFor("discover?muscle=x"))
        assertEquals(Destination.Profile, Destination.tabFor("profile"))
        assertNull(Destination.tabFor(Destination.SESSION_PATTERN))
        assertNull(Destination.tabFor(null))
    }

    @Test fun tabs_areFiveInOrder() {
        assertEquals(listOf("home", "plans", "progress", "photo", "profile"), Destination.tabs.map { it.route })
    }
}
