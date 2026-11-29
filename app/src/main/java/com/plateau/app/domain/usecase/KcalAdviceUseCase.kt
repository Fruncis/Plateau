package com.plateau.app.domain.usecase

import com.plateau.app.data.local.entity.BodyMetric
import com.plateau.app.data.repository.GoalRepository
import com.plateau.app.data.repository.KcalAdjustmentStore
import com.plateau.app.data.repository.SessionRepository
import com.plateau.app.data.repository.UserProfileRepository
import com.plateau.app.domain.service.KcalAdvice
import com.plateau.app.domain.service.NutritionGuard
import com.plateau.app.domain.service.WeightTrend
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/**
 * Obiettivo calorico globale dai dati reali: profilo, peso (media 7 giorni), sedute delle ultime 4 settimane,
 * obiettivo Volume/Definizione e correzione adattiva settimanale. Stima indicativa, non è un consiglio medico.
 */
class KcalAdviceUseCase @Inject constructor(
    private val profileRepository: UserProfileRepository,
    private val goalRepository: GoalRepository,
    private val sessionRepository: SessionRepository,
    private val adjustmentStore: KcalAdjustmentStore,
    private val clock: Clock
) {
    suspend fun advice(): KcalAdvice {
        val today = LocalDate.now(clock)
        val zone = clock.zone
        val since = today.minusDays(27).atStartOfDay(zone).toInstant().toEpochMilli()
        val metrics = profileRepository.observeBodyMetricsSince(today.minusDays(13).atStartOfDay(zone).toInstant().toEpochMilli()).first()
        val weight = WeightTrend.movingAverage7(metrics, today, zone) ?: profileRepository.latestWeight()?.weightKg
        val goal = goalRepository.currentOnce()
        val adjustment = adjustmentStore.applyIfDue(goal, WeightTrend.weeklyChangePercent(metrics, today, zone), today)
        val sessions = sessionRepository.observeSessionsBetween(since, clock.millis()).first().size / 4.0
        return NutritionGuard.advise(profileRepository.getProfileOnce(), weight, sessions, goal, adjustment, today)
    }

    suspend fun saveWeight(weightKg: Double) {
        val today = LocalDate.now(clock)
        profileRepository.addBodyMetric(BodyMetric(today.atStartOfDay(clock.zone).toInstant().toEpochMilli(), weightKg))
    }
}
