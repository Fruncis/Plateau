package com.plateau.app.ui.profile

import com.plateau.app.Fx
import com.plateau.app.MainThreadRule
import com.plateau.app.TestDb
import com.plateau.app.awaitValue
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.ReminderSettingsRepository
import com.plateau.app.domain.model.ReminderSettings
import com.plateau.app.testDataStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReminderSettingsViewModelTest {
    @get:Rule val main = MainThreadRule()
    private lateinit var db: PlateauDatabase
    private val repo = ReminderSettingsRepository(testDataStore())

    @Before fun setUp() = runBlocking {
        db = TestDb.create()
        db.planDao().insert(Fx.plan())
        db.planDayDao().insertAll(listOf(Fx.day("mon", weekday = 1)))
    }

    @After fun tearDown() = db.close()

    private fun vm() = ReminderSettingsViewModel(repo, PlanRepository(db))

    @Test fun setters_persistToRepository() = runBlocking {
        val v = vm()
        v.reminders.awaitValue { it == ReminderSettings() }
        v.setMorningMinute(420)
        v.setEveningMinute(1200)
        v.setEveningEnabled(false)
        v.setRemindersEnabled(false)
        assertEquals(ReminderSettings(false, 420, false, 1200), v.reminders.awaitValue { !it.enabled && !it.eveningEnabled && it.eveningMinute == 1200 })
    }

    @Test fun setEveningMinute_notAfterMorning_isRejected() = runBlocking {
        val v = vm()
        v.reminders.awaitValue { it == ReminderSettings() }
        assertFalse(v.setEveningMinute(480))
        assertFalse(v.setMorningMinute(1080))
        assertTrue(v.setEveningMinute(481))
        assertEquals(ReminderSettings(eveningMinute = 481), v.reminders.awaitValue { it.eveningMinute == 481 })
    }

    @Test fun planHasWeekdays_followsActivePlan() = runBlocking {
        val v = vm()
        assertTrue(v.planHasWeekdays.awaitValue { it })
        db.planDayDao().insertAll(listOf(Fx.day("mon", weekday = null)))
        assertFalse(v.planHasWeekdays.awaitValue { !it })
    }
}
