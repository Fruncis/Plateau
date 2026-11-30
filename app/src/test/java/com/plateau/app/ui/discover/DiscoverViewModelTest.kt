package com.plateau.app.ui.discover

import com.plateau.app.Fx
import com.plateau.app.MainThreadRule
import com.plateau.app.TestDb
import com.plateau.app.awaitValue
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.entity.UserProfile
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.UserProfileRepository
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
class DiscoverViewModelTest {
    @get:Rule val main = MainThreadRule()
    private lateinit var db: PlateauDatabase
    private val bench = Fx.exercise("bench", "chest", name = "Panca", secondary = "triceps", equipment = "barbell", difficulty = 1)
    private val db_press = Fx.exercise("dbpress", "chest", name = "Press manubri", equipment = "dumbbell", difficulty = 1)
    private val curl = Fx.exercise("curl", "biceps", name = "Curl", compound = false, equipment = "dumbbell", difficulty = 1, pattern = "pull")
    private val hard = Fx.exercise("hard", "quads", name = "Squat avanzato", difficulty = 3, pattern = "squat")

    @Before fun setUp() = runBlocking {
        db = TestDb.create()
        db.muscleGroupDao().insertAll(listOf(Fx.muscle("chest", "Petto"), Fx.muscle("triceps", "Tricipiti"), Fx.muscle("biceps", "Bicipiti"), Fx.muscle("quads", "Quadricipiti")))
        db.exerciseDao().insertAll(listOf(bench, db_press, curl, hard))
    }

    @After fun tearDown() = db.close()

    private fun vm() = DiscoverViewModel(androidx.lifecycle.SavedStateHandle(), ExerciseRepository(db), PlanRepository(db), UserProfileRepository(db), com.plateau.app.domain.usecase.RecommendationsUseCase(PlanRepository(db), UserProfileRepository(db), ExerciseRepository(db)))

    private suspend fun withPlan() {
        db.planDao().insert(Fx.plan())
        db.planDayDao().insertAll(listOf(Fx.day("d1", label = "Push")))
        db.planExerciseDao().insertAll(listOf(Fx.pe("x", "d1", "bench")))
    }

    private suspend fun profile(level: Int, equipment: String) =
        db.userProfileDao().insert(UserProfile(sex = "M", birthYear = 1990, heightCm = 180.0, level = level, equipment = equipment))

    @Test fun cards_carryMuscleNames() = runBlocking {
        val card = vm().uiState.awaitValue { !it.isLoading && it.filteredExercises.isNotEmpty() }.filteredExercises.first { it.exercise.id == "bench" }
        assertEquals("Petto", card.muscleName)
        assertEquals("Tricipiti", card.secondaryMuscleName)
    }

    @Test fun inPlan_flagTrueForExercisesInActivePlan() = runBlocking {
        withPlan()
        val s = vm().uiState.awaitValue { it.hasActivePlan && it.filteredExercises.isNotEmpty() }
        assertTrue(s.filteredExercises.first { it.exercise.id == "bench" }.inPlan)
        assertFalse(s.filteredExercises.first { it.exercise.id == "curl" }.inPlan)
    }

    @Test fun recommendations_useProfileLevelAndEquipment() = runBlocking {
        profile(level = 1, equipment = "[\"bodyweight\",\"dumbbell\"]")
        val recs = vm().uiState.awaitValue { !it.isLoading && it.recommendations.isNotEmpty() }.recommendations.map { it.card.exercise.id }
        assertTrue("dbpress" in recs && "curl" in recs)
        assertFalse("bench" in recs) // bilanciere non disponibile
        assertFalse("hard" in recs) // sopra il livello
    }

    @Test fun recommendations_excludeExercisesInPlan() = runBlocking {
        withPlan(); profile(3, "[\"barbell\",\"dumbbell\"]")
        val recs = vm().uiState.awaitValue { it.hasActivePlan && it.recommendations.isNotEmpty() }.recommendations.map { it.card.exercise.id }
        assertFalse("bench" in recs)
    }

    @Test fun addToPlan_callsRepository_andMarksInPlan() = runBlocking {
        withPlan()
        val v = vm()
        v.uiState.awaitValue { it.hasActivePlan }
        v.onAddToPlan("curl", "d1", 3, 10, 15, 75)
        val s = v.uiState.awaitValue { st -> st.filteredExercises.any { it.exercise.id == "curl" && it.inPlan } }
        assertTrue(s.filteredExercises.first { it.exercise.id == "curl" }.inPlan)
    }

    @Test fun addToPlan_defaults() {
        assertEquals(AddToPlanDefaults(3, 6, 10, 120), DiscoverViewModel.addToPlanDefaults(bench))
        assertEquals(AddToPlanDefaults(3, 10, 15, 75), DiscoverViewModel.addToPlanDefaults(curl))
    }

    @Test fun addToPlan_noActivePlan_exposesCreatePlanPrompt() = runBlocking {
        val v = vm()
        v.uiState.awaitValue { !it.isLoading }
        assertFalse(v.onAddRequested())
        assertTrue(v.uiState.awaitValue { it.showCreatePlanPrompt }.showCreatePlanPrompt)
    }

    @Test fun clearFilters_resetsAll() = runBlocking {
        val v = vm()
        v.onMuscleSelected("chest"); v.onDifficultySelected(1); v.onSearchChanged("pan")
        v.uiState.awaitValue { it.activeFilters.hasActiveFilters }
        v.clearFilters()
        assertFalse(v.uiState.awaitValue { !it.activeFilters.hasActiveFilters }.activeFilters.hasActiveFilters)
    }

    @Test fun emptyResult_setsEmptyFlag() = runBlocking {
        val v = vm()
        v.onSearchChanged("zzzz")
        assertTrue(v.uiState.awaitValue { it.isEmptyForFilters }.filteredExercises.isEmpty())
    }
}
