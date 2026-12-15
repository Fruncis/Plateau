package com.plateau.app.ui.plans

import com.plateau.app.Fx
import com.plateau.app.MainThreadRule
import com.plateau.app.TestDb
import com.plateau.app.awaitValue
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.entity.UserProfile
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.GoalRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.SeedRepository
import com.plateau.app.data.repository.UserProfileRepository
import com.plateau.app.domain.model.GoalType
import com.plateau.app.domain.model.ManualDayDraft
import com.plateau.app.domain.model.ManualItemDraft
import com.plateau.app.domain.model.ManualPlanDraft
import com.plateau.app.domain.service.PlanGenerator
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GeneratorAndDraftTest {
    @get:Rule val main = MainThreadRule()
    private lateinit var db: PlateauDatabase
    private lateinit var plans: PlanRepository
    private val draft = ManualPlanDraft("A", 1, listOf(ManualDayDraft(1, "G", listOf(ManualItemDraft("ex_squat", 3, 5, 5, 120)))))

    @Before fun setUp() = runBlocking {
        db = TestDb.create()
        SeedRepository(db).seedIfEmpty()
        plans = PlanRepository(db)
    }

    @After fun tearDown() = db.close()

    private fun vm() = GeneratorViewModel(PlanGenerator(ExerciseRepository(db)), plans, ExerciseRepository(db), UserProfileRepository(db), GoalRepository(db))

    @Test fun activateDraft_leavesExactlyOneActive() = runBlocking {
        val active = plans.createManualPlan(draft, activate = true)
        val d = plans.createManualPlan(draft, activate = false, statusIfInactive = PlanRepository.STATUS_DRAFT)
        plans.activateDraft(d)
        assertEquals(listOf(d), db.planDao().getByStatusOnce("active").map { it.id })
        assertEquals("archived", db.planDao().getById(active)!!.status)
    }

    @Test fun discardDraft_deletesDraftOnly() = runBlocking {
        val active = plans.createManualPlan(draft, activate = true)
        val archived = plans.createManualPlan(draft, activate = false)
        val d = plans.createManualPlan(draft, activate = false, statusIfInactive = PlanRepository.STATUS_DRAFT)
        assertFalse(plans.discardDraft(active))
        assertFalse(plans.discardDraft(archived))
        assertTrue(plans.discardDraft(d))
        assertNotNull(db.planDao().getById(active)); assertNotNull(db.planDao().getById(archived)); assertNull(db.planDao().getById(d))
    }

    @Test fun viewModel_generate_emitsInsufficientState_withMuscleNames() = runBlocking {
        // Solo peso corporeo e livello 1: nessun esercizio di polpacci disponibile.
        db.userProfileDao().insert(UserProfile(sex = "M", birthYear = 1990, heightCm = 180.0, level = 1, equipment = "[\"bodyweight\"]"))
        val v = vm()
        v.uiState.awaitValue { it.muscleNames.isNotEmpty() }
        v.uiState.value.muscleIds.forEach { v.toggleMuscle(it) }
        v.toggleMuscle("calves")
        v.generate()
        assertEquals(listOf("Polpacci"), v.uiState.awaitValue { it.insufficientMuscles.isNotEmpty() }.insufficientMuscles)
    }

    @Test fun viewModel_defaultsFromProfile() = runBlocking {
        db.userProfileDao().insert(UserProfile(sex = "F", birthYear = 1990, heightCm = 165.0, level = 3, equipment = "[\"dumbbell\",\"bodyweight\"]"))
        GoalRepository(db).set(GoalType.CUT)
        val s = vm().uiState.awaitValue { it.level == 3 }
        assertEquals(setOf("dumbbell", "bodyweight"), s.equipment)
        assertEquals(GoalType.CUT, s.goal)
    }

    @Test fun viewModel_wizardStepsValidate() = runBlocking {
        val v = vm()
        v.setDays(7); v.next()
        assertEquals(WizardStep.DAYS, v.uiState.value.step); assertNotNull(v.uiState.value.error)
        v.setDays(3); v.next()
        assertEquals(WizardStep.MINUTES, v.uiState.value.step)
        v.setMinutes(10); v.next()
        assertEquals(WizardStep.MINUTES, v.uiState.value.step)
        v.setMinutes(45); v.next()
        assertEquals(WizardStep.MUSCLES, v.uiState.value.step)
    }

    @Test fun viewModel_saveAsDraft_createsGeneratedDraft() = runBlocking {
        db.userProfileDao().insert(UserProfile(sex = "M", birthYear = 1990, heightCm = 180.0, level = 2, equipment = "[\"barbell\",\"dumbbell\",\"machine\",\"cable\",\"bodyweight\"]"))
        val v = vm()
        v.uiState.awaitValue { it.muscleNames.isNotEmpty() }
        v.generate()
        v.uiState.awaitValue { it.preview != null }
        v.save(activate = false)
        val id = v.uiState.awaitValue { it.savedPlanId != null }.savedPlanId!!
        val p = db.planDao().getById(id)!!
        assertEquals("draft", p.status); assertEquals("generated", p.origin)
    }

    @Test fun plansViewModel_rotationDraft_listsChangedExercises() = runBlocking {
        val parent = plans.createManualPlan(draft, activate = true)
        plans.createManualPlan(
            draft.copy(days = listOf(ManualDayDraft(1, "G", listOf(ManualItemDraft("ex_front_squat", 3, 5, 5, 120))))),
            activate = false, origin = PlanRepository.ORIGIN_ROTATED, parentPlanId = parent, statusIfInactive = PlanRepository.STATUS_DRAFT
        )
        val s = PlansViewModel(plans, com.plateau.app.domain.usecase.RecommendationsUseCase(plans, com.plateau.app.data.repository.UserProfileRepository(db), com.plateau.app.data.repository.ExerciseRepository(db))).uiState.awaitValue { it.draftReviews.isNotEmpty() }
        assertEquals(listOf("Squat" to "Front squat"), s.draftReviews.single().changes)
        assertEquals(Fx.muscles.size, Fx.muscles.size)
    }

    @Test fun insufficient_marksMusclesAndEquipmentSteps_andGoToJumpsBack() = runBlocking {
        db.userProfileDao().insert(UserProfile(sex = "M", birthYear = 1990, heightCm = 180.0, level = 1, equipment = "[\"bodyweight\"]"))
        val v = vm()
        v.uiState.awaitValue { it.muscleNames.isNotEmpty() }
        v.uiState.value.muscleIds.forEach { v.toggleMuscle(it) }
        v.toggleMuscle("calves")
        repeat(5) { v.next() }
        val s = v.uiState.awaitValue { it.insufficientMuscles.isNotEmpty() }
        assertEquals(WizardStep.PREVIEW, s.step)
        assertEquals(setOf(WizardStep.MUSCLES, WizardStep.EQUIPMENT), s.errorSteps)
        v.goTo(WizardStep.MUSCLES)
        assertEquals(WizardStep.MUSCLES, v.uiState.value.step)
        v.toggleMuscle("calves"); v.toggleMuscle("chest")
        v.goTo(WizardStep.PREVIEW)
        assertTrue(v.uiState.awaitValue { it.preview != null }.errorSteps.isEmpty())
    }

    private suspend fun insufficientCalves(): GeneratorViewModel {
        db.userProfileDao().insert(UserProfile(sex = "M", birthYear = 1990, heightCm = 180.0, level = 1, equipment = "[\"bodyweight\"]"))
        val v = vm()
        v.uiState.awaitValue { it.muscleNames.isNotEmpty() }
        v.uiState.value.muscleIds.forEach { v.toggleMuscle(it) }
        v.toggleMuscle("calves"); v.toggleMuscle("chest")
        v.generate()
        v.uiState.awaitValue { it.insufficient.isNotEmpty() }
        return v
    }

    @Test fun insufficient_suggestsEquipment() = runBlocking {
        val m = insufficientCalves().uiState.value.insufficient.single()
        assertEquals("calves", m.muscleId)
        assertEquals("machine", m.suggestedEquipment)
        assertEquals("Macchine", m.equipmentLabel)
    }

    @Test fun insufficient_addEquipment_regenerates() = runBlocking {
        val v = insufficientCalves()
        v.addEquipmentAndRegenerate("machine")
        val s = v.uiState.awaitValue { it.preview != null }
        assertTrue("machine" in s.equipment)
        assertTrue(s.insufficient.isEmpty())
    }

    @Test fun insufficient_removeMuscle_regenerates() = runBlocking {
        val v = insufficientCalves()
        v.removeMuscleAndRegenerate("calves")
        val s = v.uiState.awaitValue { it.preview != null }
        assertFalse("calves" in s.muscleIds)
    }

    @Test fun insufficient_removeLastMuscle_goesBackToMuscles_withoutCrash() = runBlocking {
        db.userProfileDao().insert(UserProfile(sex = "M", birthYear = 1990, heightCm = 180.0, level = 1, equipment = "[\"bodyweight\"]"))
        val v = vm()
        v.uiState.awaitValue { it.muscleNames.isNotEmpty() }
        v.uiState.value.muscleIds.forEach { v.toggleMuscle(it) }
        v.toggleMuscle("calves")
        repeat(5) { v.next() }
        v.uiState.awaitValue { it.insufficient.isNotEmpty() }
        v.removeMuscleAndRegenerate("calves")
        val s = v.uiState.awaitValue { it.step == WizardStep.MUSCLES }
        assertTrue(s.muscleIds.isEmpty())
        assertEquals("Scegli almeno un gruppo", s.error)
        assertFalse(s.isWorking)
    }

    @Test fun goTo_cannotSkipAheadOfReachedStep() = runBlocking {
        val v = vm()
        v.goTo(WizardStep.PREVIEW)
        assertEquals(WizardStep.DAYS, v.uiState.value.step)
    }
}
