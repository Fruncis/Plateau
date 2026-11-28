package com.plateau.app.domain.service

import com.plateau.app.data.local.entity.BodyMetric
import com.plateau.app.domain.model.GoalType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import com.plateau.app.domain.service.NutritionThresholds as T

/** Media mobile del peso e variazione settimanale (finestre di 7 giorni di calendario). */
object WeightTrend {
    const val MIN_POINTS = 3

    private fun window(metrics: List<BodyMetric>, from: LocalDate, to: LocalDate, zone: ZoneId): List<Double> =
        metrics.filter {
            val d = Instant.ofEpochMilli(it.date).atZone(zone).toLocalDate()
            !d.isBefore(from) && !d.isAfter(to)
        }.map { it.weightKg }

    /** Media degli ultimi 7 giorni (oggi compreso); null con meno di 3 pesate. */
    fun movingAverage7(metrics: List<BodyMetric>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Double? =
        window(metrics, today.minusDays(6), today, zone).takeIf { it.size >= MIN_POINTS }?.average()

    /** Variazione % tra la media degli ultimi 7 giorni e quella dei 7 precedenti; null se una finestra ha meno di 3 pesate. */
    fun weeklyChangePercent(metrics: List<BodyMetric>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Double? {
        val last = movingAverage7(metrics, today, zone) ?: return null
        val prev = window(metrics, today.minusDays(13), today.minusDays(7), zone)
            .takeIf { it.size >= MIN_POINTS }?.average() ?: return null
        return (last / prev - 1) * 100
    }
}

/** Correzione adattiva: ±100 kcal se il peso si muove fuori dall'intervallo atteso per l'obiettivo, entro ±300. */
object AdaptiveKcal {
    fun nextAdjustment(goal: GoalType, weeklyChangePercent: Double?, currentAdjustment: Int): Int {
        val change = weeklyChangePercent ?: return currentAdjustment
        val delta = when (goal) {
            GoalType.BULK -> when {
                change < T.BULK_WEEKLY_MIN -> T.ADJUSTMENT_STEP
                change > T.BULK_WEEKLY_MAX -> -T.ADJUSTMENT_STEP
                else -> 0
            }
            GoalType.CUT -> when {
                change > T.CUT_WEEKLY_MAX -> -T.ADJUSTMENT_STEP
                change < T.CUT_WEEKLY_MIN -> T.ADJUSTMENT_STEP
                else -> 0
            }
            GoalType.MAINTENANCE -> 0
        }
        return (currentAdjustment + delta).coerceIn(-T.ADJUSTMENT_LIMIT, T.ADJUSTMENT_LIMIT)
    }
}
