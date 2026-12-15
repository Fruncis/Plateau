package com.plateau.app.domain.usecase

import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.entity.UserProfile
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.UserProfileRepository
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.domain.service.Recommendation
import com.plateau.app.domain.service.RecommendationEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

/** Quanti esercizi ci sono e quanti ne consigliamo: la card "Scopri esercizi" in Schede. */
data class DiscoverSummary(val catalogCount: Int, val recommended: Int)

/** I consigli di Scopri, condivisi con Schede (stesso numero in entrambe). */
class RecommendationsUseCase @Inject constructor(
    private val plans: PlanRepository,
    private val profiles: UserProfileRepository,
    private val exercises: ExerciseRepository,
) {
    fun recommend(plan: PlanDetail?, profile: UserProfile?, catalog: List<Exercise>): List<Recommendation> {
        val level = profile?.level ?: 1
        val equipment = profiles.equipmentOf(profile).ifEmpty { setOf(RecommendationEngine.BODYWEIGHT) }
        return RecommendationEngine.recommend(catalog, RecommendationEngine.context(plan, level, equipment), limit = MAX_RECOMMENDATIONS)
    }

    fun summary(): Flow<DiscoverSummary> =
        combine(plans.getActivePlanDetail(), profiles.getProfile(), exercises.getAllExercises()) { plan, profile, catalog ->
            DiscoverSummary(catalog.size, recommend(plan, profile, catalog).size)
        }

    companion object {
        const val MAX_RECOMMENDATIONS = 10
    }
}
