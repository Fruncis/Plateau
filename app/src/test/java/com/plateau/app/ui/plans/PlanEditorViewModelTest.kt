package com.plateau.app.ui.plans

import com.plateau.app.Fx
import com.plateau.app.MainThreadRule
import com.plateau.app.TestDb
import com.plateau.app.awaitValue
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.PlanRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlanEditorViewModelTest {
    @get:Rule val main = MainThreadRule()
    private lateinit var db: PlateauDatabase
    private val bench = Fx.exercise("bench", name = "Panca", compound = true)
    private val curl = Fx.exercise("curl", "biceps", compound = false, name = "Curl")

    @Before fun setUp() = runBlocking {
        db = TestDb.create()
        db.muscleGroupDao().insertAll(Fx.muscles)
        db.exerciseDao().insertAll(listOf(bench, curl))
    }

    @After fun tearDown() = db.close()

    private fun vm() = PlanEditorViewModel(PlanRepository(db), ExerciseRepository(db))

    @Test fun addDay_thenPickExercise_updatesDraft() = runBlocking {
        val v = vm()
        v.addDay()
        v.openPicker(0)
        v.pickExercise(bench)
        v.pickExercise(curl) // picker chiuso: ignorato
        val s = v.uiState.value
        assertEquals(1, s.days.size)
        assertEquals(listOf("bench"), s.days[0].items.map { it.exerciseId })
        assertEquals(listOf(3, 6, 10, 120), s.days[0].items[0].let { listOf(it.sets, it.repsMin, it.repsMax, it.restSec) })
        assertEquals(null, s.pickerDayIndex)
    }

    @Test fun save_withErrors_doesNotPersist_andExposesErrors() = runBlocking {
        val v = vm()
        v.addDay()
        v.save()
        val s = v.uiState.value
        assertTrue(s.errors.isNotEmpty())
        assertTrue(com.plateau.app.domain.service.PlanDraftError.BlankName in s.draftErrors)
        assertTrue(com.plateau.app.domain.service.PlanDraftError.DayWithoutExercises(0) in s.draftErrors)
        assertTrue(db.planDao().getAll().first().isEmpty())
    }

    @Test fun save_twiceQuickly_createsSinglePlan() = runBlocking {
        val v = vm()
        v.onNameChange("Forza")
        v.addDay()
        v.onDayWeekdayChange(0, 1)
        v.openPicker(0); v.pickExercise(bench)
        v.save(); v.save()
        v.uiState.awaitValue { it.savedPlanId != null }
        v.save()
        assertEquals(1, db.planDao().getAll().first().size)
        assertEquals("active", db.planDao().getAll().first().single().status)
    }
}
