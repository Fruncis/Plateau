package com.plateau.app.data.repository

import com.plateau.app.domain.model.ReminderSettings
import com.plateau.app.testDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderSettingsRepositoryTest {
    private val repo = ReminderSettingsRepository(testDataStore())

    @Test fun defaults_whenEmpty() = runBlocking {
        assertEquals(ReminderSettings(true, 480, true, 1080), repo.get())
        assertNull(repo.lastSentKey())
        assertFalse(repo.permissionAsked.first())
    }

    @Test fun setters_persist() = runBlocking {
        repo.setMorningMinute(420)
        repo.setEveningMinute(1200)
        repo.setEveningEnabled(false)
        repo.setEnabled(false)
        assertEquals(ReminderSettings(false, 420, false, 1200), repo.get())
    }

    @Test fun markSent_andPermissionAsked_persist() = runBlocking {
        repo.markSent("2026-11-30:MORNING")
        assertEquals("2026-11-30:MORNING", repo.lastSentKey())
        repo.markPermissionAsked()
        assertTrue(repo.permissionAsked.first())
    }
}
