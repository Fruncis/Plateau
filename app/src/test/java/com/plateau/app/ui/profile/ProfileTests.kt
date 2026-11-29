package com.plateau.app.ui.profile

import com.plateau.app.MainThreadRule
import com.plateau.app.MutableClock
import com.plateau.app.TestDb
import com.plateau.app.awaitValue
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.entity.UserProfile
import com.plateau.app.data.repository.UserProfileRepository
import com.plateau.app.domain.service.ProfileError
import com.plateau.app.domain.service.ProfileInput
import com.plateau.app.domain.service.ProfileValidator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ProfileValidatorTest {
    private val ok = ProfileInput("M", 1990, 180.0, 2, setOf("bodyweight"), null)
    private fun errors(i: ProfileInput) = ProfileValidator.validate(i, 2026)

    @Test fun valid_hasNoErrors() = assertTrue(errors(ok).isEmpty())

    @Test fun birthYear_boundaries() {
        assertTrue(errors(ok.copy(birthYear = 1926)).isEmpty())
        assertTrue(errors(ok.copy(birthYear = 2016)).isEmpty())
        assertEquals(listOf(ProfileError.BIRTH_YEAR_OUT_OF_RANGE), errors(ok.copy(birthYear = 1925)))
        assertEquals(listOf(ProfileError.BIRTH_YEAR_OUT_OF_RANGE), errors(ok.copy(birthYear = 2017)))
    }

    @Test fun height_boundaries() {
        assertTrue(errors(ok.copy(heightCm = 120.0)).isEmpty())
        assertTrue(errors(ok.copy(heightCm = 230.0)).isEmpty())
        assertEquals(listOf(ProfileError.HEIGHT_OUT_OF_RANGE), errors(ok.copy(heightCm = 119.9)))
    }

    @Test fun weight_isOptional_butRangeChecked() {
        assertTrue(errors(ok.copy(weightKg = null)).isEmpty())
        assertTrue(errors(ok.copy(weightKg = 30.0)).isEmpty())
        assertEquals(listOf(ProfileError.WEIGHT_OUT_OF_RANGE), errors(ok.copy(weightKg = 301.0)))
    }

    @Test fun level_mustBe1To3() = assertEquals(listOf(ProfileError.LEVEL_MISSING), errors(ok.copy(level = 4)))

    @Test fun equipment_cannotBeEmpty() = assertEquals(listOf(ProfileError.EQUIPMENT_EMPTY), errors(ok.copy(equipment = emptySet())))

    @Test fun sex_mustBeMOrF() = assertEquals(listOf(ProfileError.SEX_MISSING), errors(ok.copy(sex = "X")))
}

@RunWith(RobolectricTestRunner::class)
class ProfileRepositoryAndViewModelTest {
    @get:Rule val main = MainThreadRule()
    private val rome = ZoneId.of("Europe/Rome")
    private val clock = MutableClock(LocalDateTime.of(2026, 11, 26, 10, 0).atZone(rome).toInstant(), rome)
    private lateinit var db: PlateauDatabase
    private lateinit var repo: UserProfileRepository

    @Before fun setUp() { db = TestDb.create(); repo = UserProfileRepository(db) }
    @After fun tearDown() = db.close()

    private val profile = UserProfile(sex = "F", birthYear = 1995, heightCm = 165.0, level = 1, equipment = "[\"bodyweight\",\"dumbbell\"]")

    @Test fun saveProfileWithWeight_persistsProfileAndBodyMetricForToday() = runBlocking {
        repo.saveProfileWithWeight(profile, 60.5, LocalDate.of(2026, 11, 26), rome)
        assertEquals(profile, repo.getProfileOnce())
        val metric = db.bodyMetricDao().getRecentOnce(1).single()
        assertEquals(LocalDate.of(2026, 11, 26).atStartOfDay(rome).toInstant().toEpochMilli(), metric.date)
        assertEquals(60.5, metric.weightKg, 0.0)
    }

    @Test fun saveProfileWithWeight_withoutWeight_createsNoMetric() = runBlocking {
        repo.saveProfileWithWeight(profile, null, LocalDate.of(2026, 11, 26), rome)
        assertTrue(db.bodyMetricDao().getRecentOnce(5).isEmpty())
    }

    @Test fun saveProfile_equipmentStoredAsJsonArray() = runBlocking {
        val v = ProfileSetupViewModel(repo, clock)
        v.onSex("M"); v.onBirthYear("1990"); v.onHeight("180"); v.onLevel(2); v.onToggleEquipment("barbell")
        v.save()
        v.uiState.awaitValue { it.saved }
        assertEquals("[\"bodyweight\",\"barbell\"]", repo.getProfileOnce()!!.equipment)
        assertEquals(setOf("bodyweight", "barbell"), repo.equipmentOf(repo.getProfileOnce()))
    }

    @Test fun viewModel_prefillsExistingProfile() = runBlocking {
        repo.saveProfileWithWeight(profile, 60.5, LocalDate.of(2026, 11, 26), rome)
        val s = ProfileSetupViewModel(repo, clock).uiState.awaitValue { it.isEditing }
        assertEquals("F", s.sex); assertEquals("1995", s.birthYear); assertEquals(1, s.level)
        assertEquals(setOf("bodyweight", "dumbbell"), s.equipment)
        assertEquals("60,5", s.weightKg)
    }

    @Test fun viewModel_save_withErrors_doesNotPersist() = runBlocking {
        val v = ProfileSetupViewModel(repo, clock)
        v.onBirthYear("1990")
        v.save()
        assertTrue(v.uiState.value.errors.isNotEmpty())
        assertFalse(v.uiState.value.saved)
        assertNull(repo.getProfileOnce())
    }

    @Test fun firstLaunch_withoutProfile_routesToSetup() = runBlocking {
        val gate = ProfileGateViewModel(repo)
        assertEquals(false, gate.hasProfile.awaitValue { it != null })
        repo.saveProfile(profile)
        assertEquals(true, gate.hasProfile.awaitValue { it == true })
        assertEquals(1, db.userProfileDao().getProfile().first().let { if (it != null) 1 else 0 })
    }
}
