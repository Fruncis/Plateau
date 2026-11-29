package com.plateau.app.domain.service

/**
 * Soglie nutrizionali di questo piano, raccolte in un solo punto per poterle regolare.
 * DA VALIDARE CON UN PROFESSIONISTA prima della pubblicazione (pavimenti calorici e soglie di salute).
 */
object NutritionThresholds {
    const val CUT_DEFICIT_FRACTION = 0.15
    const val CUT_DEFICIT_MIN = 300.0
    const val CUT_DEFICIT_MAX = 500.0
    const val BULK_SURPLUS_FRACTION = 0.075
    const val BULK_SURPLUS_MIN = 200.0
    const val BULK_SURPLUS_MAX = 300.0

    const val PROTEIN_PER_KG_BULK = 1.8
    const val PROTEIN_PER_KG_CUT = 2.2
    const val PROTEIN_PER_KG_MAINTENANCE = 1.8
    const val FAT_FRACTION = 0.25

    const val FLOOR_KCAL_MALE = 1500.0
    const val FLOOR_KCAL_FEMALE = 1200.0
    const val MIN_AGE = 18
    const val MIN_BMI_FOR_CUT = 18.5

    /** Variazione di peso attesa a settimana (% del peso). */
    const val BULK_WEEKLY_MIN = 0.25
    const val BULK_WEEKLY_MAX = 0.5
    const val CUT_WEEKLY_MIN = -1.0
    const val CUT_WEEKLY_MAX = -0.5
    const val ADJUSTMENT_STEP = 100
    const val ADJUSTMENT_LIMIT = 300
    const val ADJUSTMENT_INTERVAL_DAYS = 7L
}
