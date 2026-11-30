package com.plateau.app.data.repository

import com.plateau.app.Fx
import com.plateau.app.MutableClock
import com.plateau.app.TestDb
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.domain.model.ManualDayDraft
import com.plateau.app.domain.model.ManualItemDraft
import com.plateau.app.domain.model.ManualPlanDraft
import com.plateau.app.domain.service.PlanDraftError
import com.plateau.app.domain.service.PlanDraftValidator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class PlanRepositoryManualTest {
    private val rome = ZoneId.of("Europe/Rome")
    private val clock = MutableClock(LocalDateTime.of(2026, 11, 26, 18, 30).atZone(rome).toInstant(), rome)
    private lateinit var db: PlateauDatabase
    private lateinit var repo: PlanRepository

    private fun item(id: String) = ManualItemDraft(id, 3, 8, 10, 90)
    private val draft = ManualPlanDraft(
        "Forza", 2,
        listOf(
            ManualDayDraft(1, "Push", listOf(item("a"), item("b"))),
            ManualDayDraft(null, "Extra", listOf(item("c")))
        )
    )

    @Before fun setUp() = runBlocking {
        db = TestDb.create()
        repo = PlanRepository(db).also { it.clock = clock }
        db.muscleGroupDao().insertAll(Fx.muscles)
        db.exerciseDao().insertAll(listOf(Fx.exercise("a"), Fx.exercise("b"), Fx.exercise("c")))
    }

    @After fun tearDown() = db.close()

    @Test fun createManualPlan_persistsDaysAndExercisesInOrder() = runBlocking {
        val id = repo.createManualPlan(draft, activate = false)
        val detail = repo.getDetailOnce(id)!!
        assertEquals(listOf("Push", "Extra"), detail.days.map { it.day.label })
        assertEquals(listOf(1, null), detail.days.map { it.day.weekday })
        assertEquals(listOf("a", "b"), detail.days[0].exercises.map { it.exercise.id })
        assertEquals("manual", detail.plan.origin)
    }

    @Test fun createManualPlan_activateTrue_archivesPreviousActive() = runBlocking {
        val first = repo.createManualPlan(draft, activate = true)
        val second = repo.createManualPlan(draft.copy(name = "Due"), activate = true)
        assertEquals("archived", db.planDao().getById(first)!!.status)
        assertEquals("active", db.planDao().getById(second)!!.status)
    }

    @Test fun activate_leavesExactlyOneActive() = runBlocking {
        val a = repo.createManualPlan(draft, activate = true)
        val b = repo.createManualPlan(draft, activate = false)
        repo.activate(b)
        repo.activate(a)
        assertEquals(listOf(a), db.planDao().getByStatusOnce("active").map { it.id })
    }

    @Test fun activate_setsStartDateToStartOfToday() = runBlocking {
        val id = repo.createManualPlan(draft, activate = false)
        repo.activate(id)
        val expected = LocalDate.of(2026, 11, 26).atStartOfDay(rome).toInstant().toEpochMilli()
        assertEquals(expected, db.planDao().getById(id)!!.startDate)
    }

    @Test fun addExercise_appendsAtEndOfDay() = runBlocking {
        val id = repo.createManualPlan(draft, activate = true)
        val dayId = repo.getDetailOnce(id)!!.days[0].day.id
        repo.addExercise(dayId, "c", 3, 8, 12, 60)
        val items = repo.getDetailOnce(id)!!.days[0].exercises
        assertEquals(listOf("a", "b", "c"), items.map { it.exercise.id })
        assertEquals(listOf(0, 1, 2), items.map { it.planExercise.order })
    }

    @Test fun removeExercise_keepsOtherOrderContiguous() = runBlocking {
        val id = repo.createManualPlan(draft, activate = true)
        val dayId = repo.getDetailOnce(id)!!.days[0].day.id
        repo.addExercise(dayId, "c", 3, 8, 12, 60)
        val first = repo.getDetailOnce(id)!!.days[0].exercises[0].planExercise.id
        repo.removeExercise(first)
        val items = repo.getDetailOnce(id)!!.days[0].exercises
        assertEquals(listOf("b", "c"), items.map { it.exercise.id })
        assertEquals(listOf(0, 1), items.map { it.planExercise.order })
    }

    @Test fun updatePrescription_changesValues() = runBlocking {
        val id = repo.createManualPlan(draft, activate = true)
        val pe = repo.getDetailOnce(id)!!.days[0].exercises[0].planExercise
        repo.updatePrescription(pe.id, 5, 5, 5, 180)
        val updated = repo.getDetailOnce(id)!!.days[0].exercises[0].planExercise
        assertEquals(listOf(5, 5, 5, 180), listOf(updated.sets, updated.repsMin, updated.repsMax, updated.restSec))
    }

    @Test fun updateExercise_changesRepsRestAndWeight() = runBlocking {
        val id = repo.createManualPlan(draft, activate = true)
        val pe = repo.getDetailOnce(id)!!.days[0].exercises[0].planExercise
        repo.updateExercise(pe.id, 4, 6, 8, 150, 62.5)
        val u = repo.getDetailOnce(id)!!.days[0].exercises[0].planExercise
        assertEquals(listOf(4, 6, 8, 150), listOf(u.sets, u.repsMin, u.repsMax, u.restSec))
        assertEquals(62.5, u.targetWeight!!, 0.0)
        repo.updateExercise(pe.id, 4, 6, 8, 150, null)
        assertNull(repo.getDetailOnce(id)!!.days[0].exercises[0].planExercise.targetWeight)
    }

    @Test fun deletePlan_cascadesDaysAndExercises() = runBlocking {
        val id = repo.createManualPlan(draft, activate = false)
        assertTrue(repo.deletePlan(id))
        assertNull(db.planDao().getById(id))
        assertTrue(db.planDayDao().getByPlanIdOnce(id).isEmpty())
        assertTrue(db.planExerciseDao().getByPlanIdOnce(id).isEmpty())
    }

    @Test fun deletePlan_activePlan_isRejected() = runBlocking {
        val id = repo.createManualPlan(draft, activate = true)
        assertFalse(repo.deletePlan(id))
        assertNotNull(db.planDao().getById(id))
        assertNotNull(repo.getActivePlanDetail().first())
    }
}

class PlanDraftValidatorTest {
    private fun item(sets: Int = 3, min: Int = 8, max: Int = 10) = ManualItemDraft("a", sets, min, max, 90)
    private fun day(weekday: Int? = 1, items: List<ManualItemDraft> = listOf(item())) = ManualDayDraft(weekday, "G", items)

    @Test fun blankName() = assertTrue(PlanDraftError.BlankName in PlanDraftValidator.validate(ManualPlanDraft(" ", 1, listOf(day()))))

    @Test fun noDays() = assertTrue(PlanDraftError.NoDays in PlanDraftValidator.validate(ManualPlanDraft("A", 1, emptyList())))

    @Test fun dayWithoutExercises() = assertTrue(
        PlanDraftError.DayWithoutExercises(0) in PlanDraftValidator.validate(ManualPlanDraft("A", 1, listOf(day(items = emptyList()))))
    )

    @Test fun repsMinGreaterThanRepsMax() = assertTrue(
        PlanDraftError.RepsMinGreaterThanMax(0, 0) in PlanDraftValidator.validate(ManualPlanDraft("A", 1, listOf(day(items = listOf(item(min = 12, max = 8))))))
    )

    @Test fun setsLessThanOne() = assertTrue(
        PlanDraftError.SetsLessThanOne(0, 0) in PlanDraftValidator.validate(ManualPlanDraft("A", 1, listOf(day(items = listOf(item(sets = 0))))))
    )

    @Test fun duplicateWeekday() = assertTrue(
        PlanDraftError.DuplicateWeekday(1, listOf(0, 1)) in PlanDraftValidator.validate(ManualPlanDraft("A", 1, listOf(day(1), day(1))))
    )

    @Test fun daysWithoutWeekday_areAllowed() =
        assertTrue(PlanDraftValidator.validate(ManualPlanDraft("A", 1, listOf(day(null), day(null)))).isEmpty())

    @Test fun valid_draft_hasNoErrors() =
        assertTrue(PlanDraftValidator.validate(ManualPlanDraft("A", 1, listOf(day(1), day(3)))).isEmpty())
}
