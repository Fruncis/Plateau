package com.plateau.app.domain.body

import kotlinx.serialization.Serializable

@Serializable enum class CapturePose { FRONT, SIDE, BACK }

@Serializable enum class BodyRegion { SHOULDERS, CHEST, ARMS, ABS, LEGS }

@Serializable enum class CheckStatus { OK, WARN, FAIL }

/** value nell'unità della misura; reliability 5..95; low/high = intervallo se esiste. */
@Serializable data class Estimate(val value: Double, val reliability: Int, val low: Double? = null, val high: Double? = null)

/** development null = non misurato (es. arti attaccati al corpo, larghezze di lato); le analisi salvate prima lo hanno sempre. */
@Serializable data class RegionEstimate(val region: BodyRegion, val development: Estimate?, val definition: Estimate)

@Serializable data class Proportions(
    val shoulderToWaist: Estimate, val chestToWaist: Estimate, val waistToHip: Estimate, val upperToLower: Estimate,
)

/** items: nome → simmetria 0..100 ("Spalle", "Vita", "Braccia", "Cosce", "Polpacci", "Altezza spalle"). */
@Serializable data class Symmetry(val overall: Estimate, val items: Map<String, Double>)

/** Misure grezze in pixel, salvate per ricalcolare grasso e FFMI quando cambiano altezza o peso. */
@Serializable data class Measurements(
    val bodyHeightPx: Double, val shoulderWidthPx: Double, val chestWidthPx: Double, val waistWidthPx: Double,
    val hipWidthPx: Double, val armWidthsPx: List<Double>, val thighWidthsPx: List<Double>, val calfWidthsPx: List<Double>,
)

@Serializable data class CaptureCheck(val id: String, val label: String, val status: CheckStatus, val detail: String)

/**
 * bodyHeightFraction: altezza della sagoma / altezza immagine (per l'inquadratura).
 * landmarkSpanFraction: (y media dei talloni − y del naso) / altezza immagine, per la distanza; 0 se manca
 * (anche nelle analisi salvate prima che esistesse).
 */
@Serializable data class CaptureConditions(
    val exposure: Double, val balance: Double, val shadowHardness: Double, val bodyHeightFraction: Double,
    val visibility: Double, val headAndFeetInFrame: Boolean, val poseAngles: List<Double>, val hourOfDay: Int,
    val quality: Double, val landmarkSpanFraction: Double = 0.0,
)

@Serializable data class BodyAnalysisResult(
    val pose: CapturePose,
    val regions: List<RegionEstimate>, // le 5 regioni, sempre in quest'ordine: SHOULDERS, CHEST, ARMS, ABS, LEGS
    val separation: Estimate, // 0..100
    val separationGrade: String, // "Bassa" | "Media" | "Alta" | "Molto alta"
    val proportions: Proportions?, // null se pose != FRONT e != BACK
    val symmetry: Symmetry?, // null se pose == SIDE
    val measurements: Measurements,
    val conditions: CaptureConditions,
    val checks: List<CaptureCheck>,
    val overallReliability: Int, // media arrotondata delle affidabilità presenti (sviluppi non misurati esclusi)
    val modelVersion: String = MODEL_VERSION,
) {
    companion object {
        /** Da cambiare quando l'analisi cambia: all'avvio le foto analizzate con un'altra versione si rianalizzano. */
        const val MODEL_VERSION = "plateau-body-2"
    }
}

@Serializable data class Composition(
    val bodyFatPercent: Estimate, val ffmi: Estimate, val normalizedFfmi: Estimate, val method: String,
)

/** Dati del profilo per la composizione. sexMale = true per uomo. */
data class BodyProfile(val heightCm: Double, val weightKg: Double, val birthYear: Int, val sexMale: Boolean)
