package com.plateau.app.notification

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.plateau.app.Fx
import com.plateau.app.MutableClock
import com.plateau.app.TestDb
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.repository.ActiveSessionStore
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.SessionRepository
import com.plateau.app.domain.usecase.SessionEngine
import com.plateau.app.testDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class WorkoutSessionControllerTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val clock = MutableClock(Instant.parse("2026-11-26T09:00:00Z"), ZoneId.of("Europe/Rome"))
    private lateinit var db: PlateauDatabase

    @Before fun setUp() = runBlocking {
        shadowOf(app).grantPermissions(android.Manifest.permission.ACTIVITY_RECOGNITION, android.Manifest.permission.POST_NOTIFICATIONS)
        db = TestDb.create()
        db.muscleGroupDao().insertAll(Fx.muscles)
        db.exerciseDao().insertAll(listOf(Fx.exercise("bench")))
        db.planDao().insert(Fx.plan())
        db.planDayDao().insertAll(listOf(Fx.day("d1", weekday = 4, label = "Push")))
        db.planExerciseDao().insertAll(listOf(Fx.pe("x1", "d1", "bench", 0, sets = 3)))
    }

    @After fun tearDown() = db.close()

    private fun startedServices(): Int {
        var n = 0
        while (shadowOf(app).nextStartedService != null) n++
        return n
    }

    @Test fun startsServiceOnce_notOnEveryEdit() = runBlocking {
        val engine = SessionEngine(ActiveSessionStore(testDataStore()), PlanRepository(db).also { it.clock = clock }, SessionRepository(db), ExerciseRepository(db), clock)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        WorkoutSessionController(app, engine, WorkoutNotifier(app)).start(scope)
        engine.open("d1")
        engine.onWeightChange("5"); engine.onWeightChange("50"); engine.onRepsChange("9")
        delay(300)
        assertEquals(1, startedServices())
        scope.cancel()
    }
}
