package com.plateau.app.domain.usecase

import com.plateau.app.Fx
import com.plateau.app.MutableClock
import com.plateau.app.TestDb
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.entity.UserProfile
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.RotationSettingsRepository
import com.plateau.app.data.repository.SeedRepository
import com.plateau.app.data.repository.UserProfileRepository
import com.plateau.app.domain.model.ManualDayDraft
import com.plateau.app.domain.model.ManualItemDraft
import com.plateau.app.domain.model.ManualPlanDraft
import com.plateau.app.domain.model.RotationResult
import com.plateau.app.testDataStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class RotatePlanUseCaseTest {
    private val rome = ZoneId.of("Europe/Rome")
    private val start = LocalDate.of(2026, 10, 1)
    private val clock = MutableClock(start.atStartOfDay(rome).toInstant(), rome)
    private lateinit var db: PlateauDatabase
    private lateinit var plans: PlanRepository
    private lateinit var settings: RotationSettingsRepository
    private lateinit var useCase: RotatePlanUseCase
    private lateinit var activeId: String

    private val draft = ManualPlanDraft(
        "Forza", 2,
        listOf(
            ManualDayDraft(1, "A", listOf(
                ManualItemDraft("ex_squat", 5, 5, 5, 180, 100.0),
                ManualItemDraft("ex_db_press_piano", 4, 8, 10, 120, 30.0),
                ManualItemDraft("ex_curl_manubri", 3, 10, 12, 75, 12.0)
            ))
        )
    )

    @Before fun setUp() = runBlocking {
        db = TestDb.create()
        SeedRepository(db).seedIfEmpty()
        plans = PlanRepository(db).also { it.clock = clock }
        settings = RotationSettingsRepository(testDataStore())
        db.userProfileDao().insert(UserProfile(sex = "M", birthYear = 1990, heightCm = 180.0, level = 2, equipment = "[\"barbell\",\"dumbbell\",\"cable\",\"machine\"]"))
        useCase = RotatePlanUseCase(plans, ExerciseRepository(db), UserProfileRepository(db), settings, db, clock)
        activeId = plans.createManualPlan(draft, activate = true) // startDate = 1 ottobre 2026, inizio giorno
    }

    @After fun tearDown() = db.close()

    @Test fun notDue_at55Days_returnsNotDue() = runBlocking {
        assertEquals(RotationResult.NotDue(1), useCase(start.plusDays(55)))
    }

    @Test fun due_at56Days_createsDraft() = runBlocking {
        assertTrue(useCase(start.plusDays(56)) is RotationResult.Created)
    }

    @Test fun dstBoundary_doesNotShiftDueDate() = runBlocking {
        // 1 ottobre → 26 novembre 2026: 56 giorni con il cambio dell'ora del 25 ottobre in mezzo.
        assertTrue(useCase(LocalDate.of(2026, 11, 26)) is RotationResult.Created)
        assertEquals(RotationResult.AlreadyPending((useCase(LocalDate.of(2026, 11, 26)) as RotationResult.AlreadyPending).planId), useCase(LocalDate.of(2026, 11, 26)))
    }

    @Test fun secondCall_returnsAlreadyPending_andCreatesNoSecondDraft() = runBlocking {
        val created = useCase(start.plusDays(56)) as RotationResult.Created
        assertEquals(RotationResult.AlreadyPending(created.planId), useCase(start.plusDays(57)))
        assertEquals(1, plans.getDraftsOnce().size)
    }

    @Test fun userDraftExists_neverCreatesRotation() = runBlocking {
        val userDraft = plans.createManualPlan(draft.copy(name = "Mia bozza"), activate = false, statusIfInactive = PlanRepository.STATUS_DRAFT)
        assertEquals(RotationResult.AlreadyPending(userDraft), useCase(start.plusDays(60)))
        assertEquals(listOf(userDraft), plans.getDraftsOnce().map { it.id })
    }

    private suspend fun rotatedDetail() = plans.getDetailOnce((useCase(start.plusDays(56)) as RotationResult.Created).planId)!!

    @Test fun volumePerMuscleUnchanged() = runBlocking {
        val old = plans.getDetailOnce(activeId)!!
        fun sets(d: com.plateau.app.domain.model.PlanDetail) = d.days.flatMap { it.exercises }.groupBy { it.exercise.primaryMuscleId }.mapValues { (_, v) -> v.sumOf { it.planExercise.sets } }
        assertEquals(sets(old), sets(rotatedDetail()))
    }

    @Test fun fundamentalsKept_whenSettingEnabled() = runBlocking {
        val ids = rotatedDetail().days[0].exercises.map { it.exercise.id }
        assertEquals("ex_squat", ids[0])
        assertNotEquals("ex_db_press_piano", ids[1])
    }

    @Test fun fundamentalsRotated_whenSettingDisabled() = runBlocking {
        settings.setKeepFundamentals(false)
        assertNotEquals("ex_squat", rotatedDetail().days[0].exercises[0].exercise.id)
    }

    @Test fun noHistory_keepsOriginalTargetWeight() = runBlocking {
        assertEquals(100.0, rotatedDetail().days[0].exercises[0].planExercise.targetWeight!!, 0.0)
    }

    @Test fun keptExercise_usesLastWorkingWeightFromLogs() = runBlocking {
        db.workoutSessionDao().insert(Fx.session("s"))
        db.setLogDao().insertAll(listOf(Fx.log("l", "s", "ex_squat", 0, 110.0, 5, 1000)))
        assertEquals(110.0, rotatedDetail().days[0].exercises[0].planExercise.targetWeight!!, 0.0)
    }

    @Test fun substitutedExercise_hasNullTargetWeight() = runBlocking {
        val item = rotatedDetail().days[0].exercises[1]
        assertNotEquals("ex_db_press_piano", item.exercise.id)
        assertNull(item.planExercise.targetWeight)
    }

    @Test fun substitutes_areNotRepeatedWithinADay_andSpreadAcrossDays() = runBlocking {
        db.planDao().updateStatus(activeId, "archived", 0)
        val two = ManualPlanDraft("Due", 2, listOf(
            ManualDayDraft(1, "A", listOf(ManualItemDraft("ex_curl_manubri", 3, 10, 12, 75), ManualItemDraft("ex_hammer_curl", 3, 10, 12, 75))),
            ManualDayDraft(3, "B", listOf(ManualItemDraft("ex_curl_manubri", 3, 10, 12, 75)))
        ))
        plans.createManualPlan(two, activate = true)
        val d = plans.getDetailOnce((useCase(start.plusDays(56)) as RotationResult.Created).planId)!!
        val dayA = d.days[0].exercises.map { it.exercise.id }
        assertEquals(dayA.distinct(), dayA)
        assertNotEquals(dayA[0], d.days[1].exercises[0].exercise.id)
    }

    @Test fun noActivePlan_returnsNoActivePlan() = runBlocking {
        db.planDao().updateStatus(activeId, "archived", 0)
        assertEquals(RotationResult.NoActivePlan, useCase(start.plusDays(60)))
    }

    @Test fun disabled_returnsDisabled() = runBlocking {
        settings.setEnabled(false)
        assertEquals(RotationResult.Disabled, useCase(start.plusDays(60)))
    }

    @Test fun draft_hasOriginRotated_status_draft_andParentPlanIdOfActive() = runBlocking {
        val detail = rotatedDetail()
        val p = detail.plan
        assertEquals("rotated", p.origin)
        assertEquals("draft", p.status)
        assertEquals(activeId, p.parentPlanId)
        assertEquals("Forza (rotazione)", p.name)
        val row = detail.days[0].exercises[0].planExercise
        assertEquals(listOf(5, 5, 5, 180), listOf(row.sets, row.repsMin, row.repsMax, row.restSec))
    }
}
