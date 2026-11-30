package com.plateau.app.data.repository

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.plateau.app.Fx
import com.plateau.app.domain.model.ActiveSession
import com.plateau.app.domain.model.PlanExerciseWithDetails
import com.plateau.app.domain.model.SetRowSnapshot
import com.plateau.app.testDataStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActiveSessionStoreTest {
    private val dataStore = testDataStore()
    private val store = ActiveSessionStore(dataStore)

    private val session = ActiveSession(
        planDayId = "d1",
        dayLabel = "Push A",
        items = listOf(
            PlanExerciseWithDetails(Fx.pe("x1", "d1", "bench", 0), Fx.exercise("bench"), emptyList()),
            PlanExerciseWithDetails(Fx.pe("x2", "d1", "row", 1), Fx.exercise("row", "back"), emptyList()),
        ),
        exerciseIndex = 1,
        sets = listOf(SetRowSnapshot(0, 60.0, 8, true), SetRowSnapshot(1, null, null, false)),
        weightInput = "60",
        repsInput = "8",
        sessionId = "s1",
        firstSetAtMs = 1_000L,
        lastSetAtMs = 2_000L,
        restEndsAtMs = 3_000L,
    )

    @Test fun saveThenLoad_roundTrips() = runBlocking {
        store.save(session)
        assertEquals(session, store.load())
    }

    @Test fun clear_removesSession() = runBlocking {
        store.save(session)
        store.clear()
        assertNull(store.load())
    }

    @Test fun corruptJson_loadsNull() = runBlocking {
        dataStore.edit { it[stringPreferencesKey("active_session_json")] = "{" }
        assertNull(store.load())
    }
}
