package com.plateau.app.domain.service

data class ParsedExerciseLine(
    val rawName: String,
    val sets: Int?,
    val repsMin: Int?,
    val repsMax: Int?,
    val weightKg: Double?,
    val restSec: Int?,
    val rpe: Double?,
    val durationSec: Int?,
    val isAmrap: Boolean,
    val supersetGroup: String?,
    val notes: String?
)

sealed interface LineResult {
    data class Exercise(val parsed: ParsedExerciseLine) : LineResult
    data class Note(val text: String) : LineResult
    data class Unparsed(val raw: String) : LineResult
}

/** Recuperi predefiniti (secondi) quando la scheda non li indica. */
object RestDefaults {
    const val COMPOUND_SEC = 120
    const val ISOLATION_SEC = 75
    /** Esercizio non ancora associato al catalogo (non si sa se è composto). */
    const val UNKNOWN_SEC = 90
    fun restSec(isCompound: Boolean): Int = if (isCompound) COMPOUND_SEC else ISOLATION_SEC
}

/**
 * Terza fase dell'import: la riga di un esercizio. Ogni frammento riconosciuto (serie×ripetizioni, peso,
 * recupero, RPE, durata, marcatori) viene tolto; il testo che resta è il nome. Le regex sono ancorate a
 * parole e hanno quantificatori limitati: tempo lineare anche su righe lunghe.
 */
object ExerciseLineParser {
    private const val MAX_LINE = 500
    private val noteStart = Regex("^(?:note?|nota|riscaldamento|warm[ -]?up|cardio|stretching|riposo|defaticamento|cool[ -]?down)\\b", RegexOption.IGNORE_CASE)
    private val superset = Regex("^([A-Za-z])([0-9])[.)]\\s+")
    private val restClock = Regex("\\b(?:rest|rec|recupero|riposo|pausa)\\s{0,3}:?\\s{0,3}(\\d{1,2}):(\\d{2})\\b", RegexOption.IGNORE_CASE)
    private val restAmount = Regex(
        "\\b(?:rest|rec|recupero|riposo|pausa)\\s{0,3}:?\\s{0,3}(\\d{1,4})\\s{0,3}(secondi|sec|s|\"|''|minuti|min|m|')?(?![a-z])",
        RegexOption.IGNORE_CASE
    )
    private val weight = Regex("@?\\s{0,3}(\\d{1,4}(?:[.,]\\d{1,2})?)\\s{0,3}(kg|kgs|chili|lbs|lb)\\b", RegexOption.IGNORE_CASE)
    private val rpeWord = Regex("\\brpe\\s{0,3}(\\d{1,2}(?:[.,]\\d)?)", RegexOption.IGNORE_CASE)
    private val rpeAt = Regex("@\\s{0,3}(\\d{1,2}(?:[.,]\\d)?)(?![\\d.,]|\\s{0,3}(?:kg|lb))", RegexOption.IGNORE_CASE)
    private val setsAmrap = Regex("\\b(\\d{1,2})\\s{0,3}x\\s{0,3}(max|amrap|cedimento|failure)\\b", RegexOption.IGNORE_CASE)
    private val setsReps = Regex(
        "\\b(\\d{1,2})\\s{0,3}x\\s{0,3}(\\d{1,3})(?:\\s{0,3}-\\s{0,3}(\\d{1,3}))?\\s{0,2}(secondi|sec|s|\")?(?![a-z0-9])",
        RegexOption.IGNORE_CASE
    )
    private val setsWords = Regex(
        "\\b(\\d{1,2})\\s{0,3}(?:serie|sets?)\\s{0,3}(?:da|di|of|x)?\\s{0,3}(\\d{1,3})(?:\\s{0,3}-\\s{0,3}(\\d{1,3}))?\\s{0,3}(?:reps?|rip|ripetizioni)?\\b",
        RegexOption.IGNORE_CASE
    )
    private val leftover = Regex("[()\\[\\]{}@,;:|]")
    private val spaces = Regex("\\s+")
    private val letters = Regex("[\\p{L}]")

    fun parse(line: String): LineResult {
        val raw = PlanTextNormalizer.cleanChars(line).trim()
        if (raw.isEmpty()) return LineResult.Unparsed(line)
        if (noteStart.containsMatchIn(raw)) return LineResult.Note(raw)
        var work = raw.take(MAX_LINE)

        var group: String? = null
        superset.find(work)?.let {
            group = it.groupValues[1].uppercase()
            work = work.removeRange(it.range)
        }

        var restSec: Int? = null
        restClock.find(work)?.let {
            restSec = it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt()
            work = blank(work, it.range)
        } ?: restAmount.find(work)?.let {
            val amount = it.groupValues[1].toInt()
            val unit = it.groupValues[2].lowercase()
            restSec = if (unit in setOf("minuti", "min", "m", "'")) amount * 60 else amount
            work = blank(work, it.range)
        }

        var weightKg: Double? = null
        weight.find(work)?.let {
            val value = it.groupValues[1].replace(',', '.').toDouble()
            weightKg = if (it.groupValues[2].lowercase().startsWith("lb")) Math.round(value * 0.45359237 * 100) / 100.0 else value
            work = blank(work, it.range)
        }

        var rpe: Double? = null
        rpeWord.find(work)?.let {
            rpe = it.groupValues[1].replace(',', '.').toDouble()
            work = blank(work, it.range)
        } ?: rpeAt.find(work)?.let {
            val value = it.groupValues[1].replace(',', '.').toDouble()
            if (value <= 10.0) {
                rpe = value
                work = blank(work, it.range)
            }
        }

        var sets: Int? = null
        var repsMin: Int? = null
        var repsMax: Int? = null
        var durationSec: Int? = null
        var amrap = false
        val amrapMatch = setsAmrap.find(work)
        if (amrapMatch != null) {
            sets = amrapMatch.groupValues[1].toInt()
            amrap = true
            work = blank(work, amrapMatch.range)
        } else {
            val m = setsReps.find(work) ?: setsWords.find(work)
            if (m != null) {
                sets = m.groupValues[1].toInt()
                val first = m.groupValues[2].toInt()
                val second = m.groupValues[3].toIntOrNull()
                val unit = m.groupValues.getOrNull(4).orEmpty()
                if (unit.isNotEmpty()) {
                    durationSec = first
                } else {
                    repsMin = minOf(first, second ?: first)
                    repsMax = maxOf(first, second ?: first)
                }
                work = blank(work, m.range)
            }
        }

        val name = work.replace(leftover, " ").replace(spaces, " ").trim().trim('-', '.', ' ', '\'', '"')
            .replace(spaces, " ").trim()
        if (name.isEmpty() || !letters.containsMatchIn(name)) return LineResult.Unparsed(line)
        return LineResult.Exercise(
            ParsedExerciseLine(
                rawName = name,
                sets = sets,
                repsMin = repsMin,
                repsMax = repsMax,
                weightKg = weightKg,
                restSec = restSec,
                rpe = rpe,
                durationSec = durationSec,
                isAmrap = amrap,
                supersetGroup = group,
                notes = if (amrap) "AMRAP" else null
            )
        )
    }

    private fun blank(text: String, range: IntRange): String = text.replaceRange(range, " ")
}
