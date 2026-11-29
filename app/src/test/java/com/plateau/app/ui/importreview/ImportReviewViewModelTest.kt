package com.plateau.app.ui.importreview

import androidx.test.core.app.ApplicationProvider
import com.plateau.app.Fx
import com.plateau.app.MainThreadRule
import com.plateau.app.TestDb
import com.plateau.app.awaitValue
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.seed.CatalogSeed
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.ImportDraftStore
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.SeedRepository
import com.plateau.app.data.repository.UserProfileRepository
import com.plateau.app.domain.model.CustomExerciseDraft
import com.plateau.app.domain.model.MatchStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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

@RunWith(RobolectricTestRunner::class)
class ImportReviewViewModelTest {
    @get:Rule val main = MainThreadRule()
    private lateinit var db: PlateauDatabase
    private val store = ImportDraftStore(ApplicationProvider.getApplicationContext())
    private lateinit var planRepo: PlanRepository

    @Before fun setUp() = runBlocking {
        db = TestDb.create()
        SeedRepository(db).seedIfEmpty()
        planRepo = PlanRepository(db)
    }

    @After fun tearDown() = db.close()

    private suspend fun vm(text: String): Pair<ImportReviewViewModel, String> {
        val seed = SeedRepository(db).also { it.seedIfEmpty() }
        val id = store.put(text)
        val v = ImportReviewViewModel(store, ExerciseRepository(db), planRepo, seed, UserProfileRepository(db))
        v.load(id)
        v.uiState.awaitValue { !it.isLoading }
        return v to id
    }

    private val sample = "# Mia scheda\n## Lun/Gio - Upper\nPanca piana 4x8\nEsercizio misterioso 3x10\n## Mercoledì\nSquat 5x5"

    @Test fun load_unknownImportId_exposesError() = runBlocking {
        val v = ImportReviewViewModel(store, ExerciseRepository(db), planRepo, SeedRepository(db).also { it.seedIfEmpty() }, UserProfileRepository(db))
        v.load("00000000-0000-0000-0000-000000000000")
        val s = v.uiState.awaitValue { !it.isLoading }
        assertTrue(ReviewError.UnknownImport in s.errors)
        assertFalse(s.canImport)
    }

    @Test fun load_parsesAndExpandsMultiWeekdayDay() = runBlocking {
        val s = vm(sample).first.uiState.value
        assertEquals(listOf(1, 4, 3), s.days.map { it.weekday })
        assertEquals(s.days[0].items.map { it.rawName }, s.days[1].items.map { it.rawName })
        assertEquals("Mia scheda", s.name)
    }

    @Test fun resolve_appliesToEveryDayExpandedFromTheSameHeading() = runBlocking {
        val v = vm(sample).first
        v.onResolve(0, 1, "ex_croci_cavi")
        v.onItemEdit(0, 0, 5, 5, 5, 180, null)
        val s = v.uiState.value
        assertEquals("ex_croci_cavi", s.days[1].items[1].exercise?.id)
        assertEquals(5, s.days[1].items[0].sets)
        assertNull(s.days[2].items.getOrNull(1))
    }

    @Test fun weekdayChange_toDuplicate_isRejected_withError() = runBlocking {
        val v = vm(sample).first
        v.onWeekdayChange(2, 1)
        val s = v.uiState.value
        assertEquals(3, s.days[2].weekday)
        assertTrue(s.errors.any { it is ReviewError.DuplicateWeekday })
    }

    @Test fun daysWithoutWeekday_arePersistedWithNull() = runBlocking {
        val v = vm("Giorno A\nSquat 5x5\nGiorno B\nPanca piana 3x8").first
        v.onConfirm(activate = true)
        val id = v.uiState.awaitValue { it.importedPlanId != null }.importedPlanId!!
        assertEquals(listOf<Int?>(null, null), planRepo.getDetailOnce(id)!!.days.map { it.day.weekday })
    }

    @Test fun resolve_withCatalogExercise_updatesItemToExact() = runBlocking {
        val v = vm(sample).first
        v.onResolve(0, 1, "ex_croci_cavi")
        val item = v.uiState.value.days[0].items[1]
        assertEquals("ex_croci_cavi", item.exercise?.id)
        assertEquals(MatchStatus.EXACT, item.match)
    }

    @Test fun createCustom_persistsWithSourceImported_andLinksItem() = runBlocking {
        val v = vm(sample).first
        v.onCreateCustom(0, 1, CustomExerciseDraft("Esercizio misterioso", "chest"))
        val item = v.uiState.awaitValue { it.days[0].items[1].exercise != null }.days[0].items[1]
        val stored = db.exerciseDao().getById(item.exercise!!.id)!!
        assertEquals("imported", stored.source)
        assertEquals("push", stored.movementPattern)
    }

    @Test fun ignore_removesItemFromResult() = runBlocking {
        val v = vm(sample).first
        v.onIgnore(0, 0)
        v.onConfirm(true)
        val id = v.uiState.awaitValue { it.importedPlanId != null }.importedPlanId!!
        val names = planRepo.getDetailOnce(id)!!.days.flatMap { d -> d.exercises.map { it.exercise.id } }
        assertEquals(listOf("ex_squat"), names) // Lun e Gio (stessa intestazione) restano vuoti e vengono saltati
    }

    @Test fun confirm_withNoResolvedItems_isDisabled() = runBlocking {
        val v = vm("## Lunedì\nEsercizio misterioso 3x10").first
        assertFalse(v.uiState.value.canImport)
        v.onConfirm(true)
        assertTrue(db.planDao().getAll().first().isEmpty())
    }

    @Test fun confirm_withUnresolvedItems_importsOnlyResolved() = runBlocking {
        val v = vm(sample).first
        v.onConfirm(true)
        val id = v.uiState.awaitValue { it.importedPlanId != null }.importedPlanId!!
        val day0 = planRepo.getDetailOnce(id)!!.days[0]
        assertEquals(listOf("ex_panca_piana"), day0.exercises.map { it.exercise.id })
    }

    @Test fun confirm_createsPlanWithOriginImported_andDaysInOrder() = runBlocking {
        val v = vm(sample).first
        v.onConfirm(true)
        val id = v.uiState.awaitValue { it.importedPlanId != null }.importedPlanId!!
        val detail = planRepo.getDetailOnce(id)!!
        assertEquals("imported", detail.plan.origin)
        assertEquals("active", detail.plan.status)
        assertEquals(listOf(1, 4, 3), detail.days.map { it.day.weekday })
    }

    @Test fun confirm_activateDefaultsTrue_whenNoActivePlan() = runBlocking {
        assertTrue(vm(sample).first.uiState.value.activateByDefault)
        db.planDao().insert(Fx.plan("other", status = "active"))
        assertFalse(vm(sample).first.uiState.value.activateByDefault)
    }

    @Test fun confirm_twice_createsSinglePlan() = runBlocking {
        val v = vm(sample).first
        v.onConfirm(true); v.onConfirm(true)
        v.uiState.awaitValue { it.importedPlanId != null }
        v.onConfirm(true)
        withTimeout(1_000) { kotlinx.coroutines.delay(200) }
        assertEquals(1, db.planDao().getAll().first().size)
    }

    @Test fun confirm_clearsDraftFile() = runBlocking {
        val (v, id) = vm(sample)
        v.onConfirm(true)
        v.uiState.awaitValue { it.importedPlanId != null }
        assertNull(store.get(id))
    }

    @Test fun cancel_clearsDraftFile() = runBlocking {
        val (v, id) = vm(sample)
        v.onCancel()
        withTimeout(2_000) { while (store.get(id) != null) kotlinx.coroutines.delay(20) }
        assertNull(store.get(id))
    }

    @Test fun catalogIsTheSeed() = runBlocking {
        assertEquals(CatalogSeed.exercises.size, vm(sample).first.uiState.value.catalog.size)
    }
}
