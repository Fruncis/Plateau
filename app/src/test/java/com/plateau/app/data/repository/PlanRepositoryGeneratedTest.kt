package com.plateau.app.data.repository

import com.plateau.app.TestDb
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.domain.model.GeneratedDay
import com.plateau.app.domain.model.GeneratedItem
import com.plateau.app.domain.model.GeneratedPlan
import com.plateau.app.domain.model.GoalType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlanRepositoryGeneratedTest {
    private lateinit var db: PlateauDatabase
    private lateinit var repo: PlanRepository
    private val plan = GeneratedPlan("Full body", 1, GoalType.BULK, listOf(GeneratedDay(1, "A", listOf(GeneratedItem("ex_squat", 3, 6, 10, 120)))))

    @Before fun setUp() = runBlocking {
        db = TestDb.create(); repo = PlanRepository(db)
        SeedRepository(db).seedIfEmpty()
    }

    @After fun tearDown() = db.close()

    @Test fun saveGenerated_activateTrue_archivesPreviousActive_andLeavesExactlyOneActive() = runBlocking {
        val first = repo.saveGenerated(plan, activate = true)
        val second = repo.saveGenerated(plan, activate = true)
        assertEquals(listOf(second), db.planDao().getByStatusOnce("active").map { it.id })
        assertEquals("archived", db.planDao().getById(first)!!.status)
    }

    @Test fun saveGenerated_activateFalse_createsDraft_withOriginGenerated() = runBlocking {
        val id = repo.saveGenerated(plan, activate = false)
        val p = db.planDao().getById(id)!!
        assertEquals("draft", p.status)
        assertEquals("generated", p.origin)
        assertEquals("BULK", p.goal)
        assertEquals(1, repo.getDetailOnce(id)!!.days.single().day.weekday)
    }
}
