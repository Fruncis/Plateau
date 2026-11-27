package com.plateau.app.domain.service

data class ProfileInput(
    val sex: String?,
    val birthYear: Int?,
    val heightCm: Double?,
    val level: Int?,
    val equipment: Set<String>,
    val weightKg: Double?
)

enum class ProfileError { SEX_MISSING, BIRTH_YEAR_OUT_OF_RANGE, HEIGHT_OUT_OF_RANGE, LEVEL_MISSING, EQUIPMENT_EMPTY, WEIGHT_OUT_OF_RANGE }

object ProfileValidator {
    const val MIN_AGE = 10
    const val MAX_AGE = 100
    val HEIGHT_RANGE = 120.0..230.0
    val WEIGHT_RANGE = 30.0..300.0

    fun validate(input: ProfileInput, currentYear: Int): List<ProfileError> = buildList {
        if (input.sex != "M" && input.sex != "F") add(ProfileError.SEX_MISSING)
        val year = input.birthYear
        if (year == null || year < currentYear - MAX_AGE || year > currentYear - MIN_AGE) add(ProfileError.BIRTH_YEAR_OUT_OF_RANGE)
        if (input.heightCm == null || input.heightCm !in HEIGHT_RANGE) add(ProfileError.HEIGHT_OUT_OF_RANGE)
        if (input.level == null || input.level !in 1..3) add(ProfileError.LEVEL_MISSING)
        if (input.equipment.isEmpty()) add(ProfileError.EQUIPMENT_EMPTY)
        if (input.weightKg != null && input.weightKg !in WEIGHT_RANGE) add(ProfileError.WEIGHT_OUT_OF_RANGE)
    }

    fun message(error: ProfileError): String = when (error) {
        ProfileError.SEX_MISSING -> "Indica il sesso"
        ProfileError.BIRTH_YEAR_OUT_OF_RANGE -> "Anno di nascita non valido"
        ProfileError.HEIGHT_OUT_OF_RANGE -> "Altezza tra 120 e 230 cm"
        ProfileError.LEVEL_MISSING -> "Scegli il livello"
        ProfileError.EQUIPMENT_EMPTY -> "Scegli almeno un'attrezzatura"
        ProfileError.WEIGHT_OUT_OF_RANGE -> "Peso tra 30 e 300 kg"
    }
}
