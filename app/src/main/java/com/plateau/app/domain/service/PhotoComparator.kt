package com.plateau.app.domain.service

import com.plateau.app.domain.model.GoalType
import com.plateau.app.domain.model.PhotoComparison
import com.plateau.app.domain.model.Pose
import com.plateau.app.domain.model.RegionMetric
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.LocalDate

data class AnalyzedPhoto(
    val photoId: String,
    val pose: Pose,
    val date: LocalDate,
    val quality: Double,
    val measures: Map<Region, RegionMeasure>
)

enum class UnavailableReason { NO_PREVIOUS, DIFFERENT_POSE, LOW_QUALITY }

sealed interface ComparisonResult {
    data class Available(val comparison: PhotoComparison) : ComparisonResult
    data class Unavailable(val reason: UnavailableReason) : ComparisonResult
}

/**
 * Confronto con la foto precedente: variazioni stimate con margine, mai percentuali senza incertezza.
 * Incertezza = max(1,5; (1 − qualità minima) × 10) punti percentuali.
 */
object PhotoComparator {
    const val MODEL_VERSION = "geometry-v1"
    const val MIN_UNCERTAINTY = 1.5
    const val MUSCLE_KEEP_TOLERANCE = -1.0
    const val WAIST_BULK_TOLERANCE = 1.0
    val MUSCLE_REGIONS = setOf(Region.SHOULDERS, Region.CHEST, Region.ARMS, Region.THIGHS, Region.CALVES)

    private val json = Json { ignoreUnknownKeys = true }

    fun compare(current: AnalyzedPhoto, previous: AnalyzedPhoto?, goal: GoalType): ComparisonResult {
        previous ?: return ComparisonResult.Unavailable(UnavailableReason.NO_PREVIOUS)
        if (previous.pose != current.pose) return ComparisonResult.Unavailable(UnavailableReason.DIFFERENT_POSE)
        val minQuality = minOf(current.quality, previous.quality)
        if (minQuality < PhotoQuality.COMPARISON_MIN_QUALITY) return ComparisonResult.Unavailable(UnavailableReason.LOW_QUALITY)
        val uncertainty = uncertainty(minQuality)
        val metrics = Region.entries.mapNotNull { region ->
            val now = current.measures[region]?.widthRatio ?: return@mapNotNull null
            val before = previous.measures[region]?.widthRatio?.takeIf { it > 0 } ?: return@mapNotNull null
            val change = (now / before - 1) * 100
            region to RegionMetric(
                regionName = region.name,
                changePercent = change,
                confidence = minQuality,
                isPositive = isPositive(region, change, goal),
                rangeLow = change - uncertainty,
                rangeHigh = change + uncertainty,
                significant = kotlin.math.abs(change) >= uncertainty
            )
        }.toMap()
        val muscles = metrics.filterKeys { it in MUSCLE_REGIONS }.values.map { it.changePercent }
        val overall = when (goal) {
            GoalType.CUT -> metrics[Region.WAIST]?.let { -it.changePercent } ?: 0.0
            else -> if (muscles.isEmpty()) 0.0 else muscles.average()
        }
        return ComparisonResult.Available(
            PhotoComparison(
                currentPhotoId = current.photoId,
                previousPhotoId = previous.photoId,
                overallChangePercent = overall,
                confidence = minQuality,
                regionMetrics = metrics.mapKeys { it.key.name }
            )
        )
    }

    fun uncertainty(minQuality: Double): Double = maxOf(MIN_UNCERTAINTY, (1 - minQuality) * 10)

    fun isPositive(region: Region, change: Double, goal: GoalType): Boolean = when (goal) {
        GoalType.BULK -> if (region == Region.WAIST) change <= WAIST_BULK_TOLERANCE else change > 0
        GoalType.CUT -> if (region == Region.WAIST) change < 0 else change >= MUSCLE_KEEP_TOLERANCE
        GoalType.MAINTENANCE -> if (region == Region.WAIST) change <= WAIST_BULK_TOLERANCE else change >= MUSCLE_KEEP_TOLERANCE
    }

    fun encode(metrics: Map<String, RegionMetric>): String =
        json.encodeToString(MapSerializer(String.serializer(), RegionMetric.serializer()), metrics)

    fun decode(text: String): Map<String, RegionMetric> =
        json.decodeFromString(MapSerializer(String.serializer(), RegionMetric.serializer()), text)
}
