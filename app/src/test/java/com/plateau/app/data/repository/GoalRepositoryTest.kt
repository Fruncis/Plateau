package com.plateau.app.data.repository

import com.plateau.app.TestDb
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.domain.model.GoalType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GoalRepositoryTest {
    private lateinit var db: PlateauDatabase
    private lateinit var repo: GoalRepository

    @Before fun setUp() { db = TestDb.create(); repo = GoalRepository(db) }
    @After fun tearDown() = db.close()

    @Test fun set_closesPreviousAndOpensNew() = runBlocking {
        repo.set(GoalType.BULK, 1000)
        repo.set(GoalType.CUT, 2000)
        val history = repo.history().associateBy { it.type }
        assertEquals(2000L, history.getValue("BULK").toDate)
        assertNull(history.getValue("CUT").toDate)
        assertEquals(GoalType.CUT, repo.observeCurrent().first())
    }

    @Test fun set_sameType_isNoOp() = runBlocking {
        repo.set(GoalType.BULK, 1000)
        repo.set(GoalType.BULK, 2000)
        assertEquals(1, repo.history().size)
    }

    @Test fun observeCurrent_emptyDb_isMaintenance() = runBlocking {
        assertEquals(GoalType.MAINTENANCE, repo.observeCurrent().first())
    }

    @Test fun set_calledTwiceQuickly_leavesSingleOpenGoal() = runBlocking {
        listOf(GoalType.BULK, GoalType.CUT, GoalType.BULK, GoalType.CUT).mapIndexed { i, t ->
            async(Dispatchers.IO) { repo.set(t, 1000L + i) }
        }.awaitAll()
        assertEquals(1, repo.history().count { it.toDate == null })
    }

    @Test fun history_neverDeleted() = runBlocking {
        repo.set(GoalType.BULK, 1); repo.set(GoalType.CUT, 2); repo.set(GoalType.MAINTENANCE, 3); repo.set(GoalType.BULK, 4)
        assertEquals(4, repo.history().size)
    }
}
