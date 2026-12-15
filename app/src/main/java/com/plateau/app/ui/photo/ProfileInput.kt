package com.plateau.app.ui.photo

/** Esito della lettura dei campi del profilo: errore per campo e valori letti (null se il campo non è valido). */
data class ProfileInputResult(
    val heightCm: Double?,
    val weightKg: Double?,
    val birthYear: Int?,
    val heightError: String?,
    val weightError: String?,
    val birthYearError: String?,
) {
    val isValid: Boolean get() = heightCm != null && weightKg != null && birthYear != null
}

internal const val HEIGHT_MIN_CM = 120.0
internal const val HEIGHT_MAX_CM = 230.0
internal const val WEIGHT_MIN_KG = 35.0
internal const val WEIGHT_MAX_KG = 250.0
internal const val BIRTH_YEAR_MIN = 1930
internal const val MIN_AGE_YEARS = 14

private fun parseDecimal(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

/** Legge altezza, peso e anno di nascita scritti a mano: virgola o punto, spazi ignorati, intervalli inclusi. */
fun parseProfileInput(height: String, weight: String, birthYear: String, currentYear: Int): ProfileInputResult {
    val h = parseDecimal(height)?.takeIf { it in HEIGHT_MIN_CM..HEIGHT_MAX_CM }
    val w = parseDecimal(weight)?.takeIf { it in WEIGHT_MIN_KG..WEIGHT_MAX_KG }
    val maxYear = currentYear - MIN_AGE_YEARS
    val y = birthYear.trim().toIntOrNull()?.takeIf { it in BIRTH_YEAR_MIN..maxYear }
    return ProfileInputResult(
        heightCm = h,
        weightKg = w,
        birthYear = y,
        heightError = if (h == null) "Inserisci un'altezza tra 120 e 230 cm" else null,
        weightError = if (w == null) "Inserisci un peso tra 35 e 250 kg" else null,
        birthYearError = if (y == null) "Inserisci un anno tra $BIRTH_YEAR_MIN e $maxYear" else null,
    )
}
