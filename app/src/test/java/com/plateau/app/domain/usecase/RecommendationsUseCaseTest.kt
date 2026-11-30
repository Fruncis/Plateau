package com.plateau.app.domain.usecase

import com.plateau.app.Fx
import com.plateau.app.TestDb
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.UserProfileRepository
import com.plateau.app.domain.service.RecommendationEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecommendationsUseCaseTest {
    private lateinit var db: PlateauDatabase

    @Before fun setUp() = runBlocking {
        db = TestDb.create()
        db.muscleGroupDao().insertAll(Fx.muscles)
        db.exerciseDao().insertAll(listOf(
            Fx.exercise("bench", "chest", equipment = "barbell"),
            Fx.exercise("pushup", "chest", equipment = "bodyweight"),
            Fx.exercise("pullup", "back", equipment = "bodyweight"),
            Fx.exercise("squat", "quads", equipment = "bodyweight"),
        ))
    }

    @After fun tearDown() = db.close()

    @Test fun recommend_matchesDiscover() = runBlocking {
        val useCase = RecommendationsUseCase(PlanRepository(db), UserProfileRepository(db), ExerciseRepository(db))
        val catalog = ExerciseRepository(db).getAllExercises().first()
        val expected = RecommendationEngine.recommend(catalog, RecommendationEngine.context(null, 1, setOf(RecommendationEngine.BODYWEIGHT)), limit = RecommendationsUseCase.MAX_RECOMMENDATIONS)
        assertEquals(expected.map { it.exercise.id }, useCase.recommend(null, null, catalog).map { it.exercise.id })
        val summary = useCase.summary().first()
        assertEquals(4, summary.catalogCount)
        assertEquals(expected.size, summary.recommended)
    }
}
