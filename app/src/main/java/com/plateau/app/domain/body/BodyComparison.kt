package com.plateau.app.domain.body

import com.plateau.app.domain.body.BodyConstants as C
import kotlinx.serialization.Serializable
import kotlin.math.min

/** developmentDelta null se lo sviluppo non è misurato in uno dei due scatti. */
@Serializable data class RegionDelta(val region: BodyRegion, val developmentDelta: Double?, val definitionDelta: Double)

@Serializable data class ComparisonResult(
    val regions: List<RegionDelta>, val shoulderToWaistDelta: Double?, val symmetryDelta: Double?,
    val conditionMatch: Double, val reliability: Int, val warnings: List<String>,
)

/** Confronto tra due scatti: differenze (corrente − precedente) e quanto fidarsi. */
object BodyComparison {

    private val checkWarnings = mapOf(
        "distance" to "Distanza dalla fotocamera diversa dall'ultima foto",
        "pose" to "Posa diversa dall'ultima foto",
        "time" to "Orario diverso dall'ultima foto",
        "light" to "Luce non frontale o non uniforme",
    )

    fun compare(current: BodyAnalysisResult, previous: BodyAnalysisResult): ComparisonResult {
        val samePose = current.pose == previous.pose
        val match = CaptureQuality.conditionMatch(current.conditions, previous.conditions)
        val warnings = CaptureQuality.checks(current.conditions, previous.conditions)
            .filter { it.status != CheckStatus.OK }
            .mapNotNull { checkWarnings[it.id] }
            .toMutableList()
        if (!samePose) warnings += "Pose diverse: confronto non possibile"

        val prevRegions = previous.regions.associateBy { it.region }
        val regions = current.regions.map { cur ->
            val prev = prevRegions[cur.region]
            if (!samePose || prev == null) RegionDelta(cur.region, 0.0, 0.0)
            else {
                val curDev = cur.development
                val prevDev = prev.development
                val devDelta = if (curDev == null || prevDev == null) null else curDev.value - prevDev.value
                RegionDelta(cur.region, devDelta, cur.definition.value - prev.definition.value)
            }
        }
        fun delta(a: Double?, b: Double?) = if (a == null || b == null) null else if (samePose) a - b else 0.0

        return ComparisonResult(
            regions = regions,
            shoulderToWaistDelta = delta(current.proportions?.shoulderToWaist?.value, previous.proportions?.shoulderToWaist?.value),
            symmetryDelta = delta(current.symmetry?.overall?.value, previous.symmetry?.overall?.value),
            conditionMatch = match,
            reliability = if (samePose) {
                CaptureQuality.reliability(C.BASE_COMPARISON, min(current.conditions.quality, previous.conditions.quality), match)
            } else C.RELIABILITY_MIN,
            warnings = warnings,
        )
    }
}
