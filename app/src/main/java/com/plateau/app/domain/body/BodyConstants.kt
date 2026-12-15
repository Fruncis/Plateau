package com.plateau.app.domain.body

/** Soglie e mappature dell'analisi del corpo: euristiche, da tarare su foto reali. */
object BodyConstants {
    // Righe di misura, in frazioni del torso t = yHip - yShoulder
    const val SHOULDER_ROW = 0.08 // TARABILE
    const val CHEST_ROW = 0.25 // TARABILE
    const val WAIST_ROW_FROM = 0.55 // TARABILE
    const val WAIST_ROW_TO = 0.85 // TARABILE
    const val HIP_ROW_ABOVE = 0.05 // TARABILE
    const val HIP_ROW_BELOW = 0.10 // TARABILE
    const val THIGH_ROW = 0.35 // TARABILE (frazione anca→ginocchio)
    const val CALF_ROW = 0.35 // TARABILE (frazione ginocchio→caviglia)

    // Arto "non misurato" se il suo run è più largo di questa frazione (arto attaccato al corpo o all'altro arto)
    const val ARM_MAX_OF_SHOULDER = 0.40 // TARABILE (larghezza braccio / larghezza spalle)
    const val THIGH_MAX_OF_HIP = 0.75 // TARABILE (larghezza coscia / larghezza anche)
    // Mezzo braccio, in frazione del torso: dove si taglia il busto quando un braccio ci è attaccato
    const val ARM_HALF_OF_TORSO = 0.08 // TARABILE
    // Avambraccio "che pende" se il polso si scosta dalla verticale del gomito al massimo di questa frazione del torso
    const val FOREARM_HANGING_OF_TORSO = 0.15 // TARABILE
    const val ARM_MIN_VISIBILITY = 0.5f // TARABILE (sotto, il braccio è nascosto e non si usa per tagliare il busto)

    // Sviluppo: rapporto mappato linearmente in 0..100
    const val SHOULDER_DEV_LOW = 1.20 // TARABILE
    const val SHOULDER_DEV_HIGH = 1.65 // TARABILE
    const val CHEST_DEV_LOW = 1.05 // TARABILE
    const val CHEST_DEV_HIGH = 1.40 // TARABILE
    const val ARM_DEV_LOW = 0.16 // TARABILE
    const val ARM_DEV_HIGH = 0.26 // TARABILE
    const val LEG_DEV_LOW = 0.45 // TARABILE
    const val LEG_DEV_HIGH = 0.62 // TARABILE

    // Definizione: varianza del laplaciano normalizzata, su celle di t / TEXTURE_TORSO_CELLS
    const val TEXTURE_TORSO_CELLS = 60.0 // TARABILE
    const val DEFINITION_EPS = 0.0001 // TARABILE
    const val DEFINITION_LOW = 0.02 // TARABILE (tarata su 2 foto: busto in canottiera ~0.015, culturista ~0.5)
    const val DEFINITION_HIGH = 0.30 // TARABILE

    // Rettangoli delle regioni, in frazioni del torso
    const val SHOULDER_BOX = 0.25 // TARABILE
    const val SHOULDER_BOX_INWARD = 0.10 // TARABILE (spostamento verso il centro del corpo)
    const val SHOULDER_BOX_DOWN = 0.08 // TARABILE (spostamento sotto il landmark)
    const val CHEST_BOX_TOP = 0.10 // TARABILE
    const val CHEST_BOX_BOTTOM = 0.35 // TARABILE
    const val ABS_BOX_WIDTH = 0.60 // TARABILE (frazione centrale del run della vita)
    const val ABS_BOX_TOP = 0.45 // TARABILE
    const val ABS_BOX_BOTTOM = 0.05 // TARABILE (sopra le anche)
    const val ARM_BOX = 0.18 // TARABILE
    const val LEG_BOX = 0.22 // TARABILE

    // Grado di separazione
    const val SEPARATION_MEDIUM = 25.0 // TARABILE
    const val SEPARATION_HIGH = 50.0 // TARABILE
    const val SEPARATION_VERY_HIGH = 75.0 // TARABILE

    // Simmetria dell'altezza delle spalle: 0 a questo dislivello (frazione di t)
    const val SHOULDER_LEVEL_ZERO = 0.10 // TARABILE

    // Qualità dello scatto
    const val EXPOSURE_ZERO_LOW = 0.10 // TARABILE
    const val EXPOSURE_OK_LOW = 0.35 // TARABILE
    const val EXPOSURE_OK_HIGH = 0.75 // TARABILE
    const val EXPOSURE_ZERO_HIGH = 0.95 // TARABILE
    const val BALANCE_ZERO = 0.60 // TARABILE
    const val BALANCE_FULL = 0.90 // TARABILE
    const val SHADOW_FULL = 0.02 // TARABILE
    const val SHADOW_ZERO = 0.10 // TARABILE
    const val SHADOW_EDGE_THRESHOLD = 0.35f // TARABILE (gradiente di Sobel)
    const val FRAMING_ZERO_LOW = 0.40 // TARABILE
    const val FRAMING_OK_LOW = 0.70 // TARABILE
    const val FRAMING_OK_HIGH = 0.92 // TARABILE
    const val FRAMING_ZERO_HIGH = 1.00 // TARABILE
    const val EDGE_MARGIN = 0.02 // TARABILE (frazione dell'altezza immagine)
    const val WEIGHT_BALANCE = 0.25 // TARABILE
    const val WEIGHT_SHADOWS = 0.25 // TARABILE
    const val WEIGHT_EXPOSURE = 0.20 // TARABILE
    const val WEIGHT_FRAMING = 0.15 // TARABILE
    const val WEIGHT_VISIBILITY = 0.15 // TARABILE
    const val QUALITY_CAP_NO_FRAMING = 0.30 // TARABILE

    // Affidabilità di base
    const val BASE_SYMMETRY = 0.85 // TARABILE
    const val BASE_PROPORTIONS = 0.80 // TARABILE
    const val BASE_DEVELOPMENT = 0.60 // TARABILE
    const val BASE_DEFINITION = 0.45 // TARABILE
    const val BASE_SEPARATION = 0.40 // TARABILE
    const val BASE_FAT_DEURENBERG = 0.55 // TARABILE
    const val BASE_FAT_COMBINED = 0.65 // TARABILE
    const val BASE_FFMI_OFFSET = 0.05 // TARABILE (sottratto alla base del grasso)
    const val BASE_COMPARISON = 0.80 // TARABILE
    const val RELIABILITY_MIN = 5 // TARABILE
    const val RELIABILITY_MAX = 95 // TARABILE

    // Controlli dal vivo
    const val LIGHT_OK = 0.85 // TARABILE
    const val LIGHT_WARN = 0.70 // TARABILE
    const val SHADOWS_OK = 0.04 // TARABILE
    const val SHADOWS_WARN = 0.08 // TARABILE
    const val EXPOSURE_WARN_LOW = 0.25 // TARABILE
    const val EXPOSURE_WARN_HIGH = 0.85 // TARABILE
    const val FRAMING_WARN_LOW = 0.55 // TARABILE
    const val FRAMING_WARN_HIGH = 0.97 // TARABILE
    const val DISTANCE_OK = 0.05 // TARABILE
    const val DISTANCE_WARN = 0.10 // TARABILE
    const val POSE_OK_DEG = 8.0 // TARABILE
    const val POSE_WARN_DEG = 15.0 // TARABILE
    const val TIME_OK_HOURS = 2 // TARABILE
    const val TIME_WARN_HOURS = 4 // TARABILE

    // Corrispondenza delle condizioni: valore a cui ciascun termine arriva a 0
    const val MATCH_DISTANCE = 0.15 // TARABILE
    const val MATCH_POSE_DEG = 25.0 // TARABILE
    const val MATCH_EXPOSURE = 0.25 // TARABILE
    const val MATCH_HOURS = 6.0 // TARABILE

    // Composizione corporea
    const val DEURENBERG_BMI = 1.20 // TARABILE
    const val DEURENBERG_AGE = 0.23 // TARABILE
    const val DEURENBERG_MALE = 10.8 // TARABILE
    const val DEURENBERG_CONST = 5.4 // TARABILE
    const val WAIST_DEPTH_RATIO = 0.75 // TARABILE (profondità / larghezza senza foto di lato)
    const val RFM_BASE = 64.0 // TARABILE
    const val RFM_FACTOR = 20.0 // TARABILE
    const val RFM_FEMALE = 12.0 // TARABILE
    const val FAT_RANGE_COMBINED = 4.0 // TARABILE
    const val FAT_RANGE_DEURENBERG = 5.0 // TARABILE
    const val FAT_MIN = 3.0 // TARABILE
    const val FAT_MAX = 60.0 // TARABILE
    const val FFMI_NORM_FACTOR = 6.1 // TARABILE
    const val FFMI_NORM_HEIGHT_M = 1.8 // TARABILE
}
