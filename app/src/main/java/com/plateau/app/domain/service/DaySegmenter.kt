package com.plateau.app.domain.service

data class RawDay(val label: String, val weekdays: List<Int>, val lines: List<TextLine>)

/** Seconda fase dell'import: divide le righe in giorni (per weekday o per etichetta). */
object DaySegmenter {
    private val weekdayTokens: Map<String, Int> = mapOf(
        "lunedi" to 1, "lun" to 1, "monday" to 1, "mon" to 1,
        "martedi" to 2, "mar" to 2, "tuesday" to 2, "tue" to 2, "tues" to 2,
        "mercoledi" to 3, "mer" to 3, "wednesday" to 3, "wed" to 3,
        "giovedi" to 4, "gio" to 4, "thursday" to 4, "thu" to 4, "thur" to 4, "thurs" to 4,
        "venerdi" to 5, "ven" to 5, "friday" to 5, "fri" to 5,
        "sabato" to 6, "sab" to 6, "saturday" to 6, "sat" to 6,
        "domenica" to 7, "dom" to 7, "sunday" to 7, "sun" to 7
    )
    private val connectors = setOf("e", "ed", "and", "o")
    private val prescription = Regex("\\d\\s*x\\s*\\d")
    private val dayPattern = Regex("^(?:giorno|day|allenamento|workout|seduta|sessione|session)\\s+[a-z0-9]{1,3}(?:\\s|$)")

    /** Giorni trovati; le righe prima del primo giorno non appartengono a nessun giorno (vedi [preamble]). */
    fun segment(lines: List<TextLine>): List<RawDay> = split(lines).second

    /** Righe che precedono il primo giorno (titolo della scheda, note iniziali). */
    fun preamble(lines: List<TextLine>): List<TextLine> = split(lines).first

    internal fun split(lines: List<TextLine>): Pair<List<TextLine>, List<RawDay>> {
        if (lines.isEmpty()) return emptyList<TextLine>() to emptyList()
        val headerIndexes = lines.indices.filter { dayHeader(lines[it]) != null }
        if (headerIndexes.isEmpty()) {
            val body = lines.filterNot { it.isHeading }
            val preamble = lines.filter { it.isHeading }
            return preamble to listOf(RawDay("Giorno 1", emptyList(), body))
        }
        val preamble = lines.subList(0, headerIndexes.first())
        val days = headerIndexes.mapIndexed { n, start ->
            val end = headerIndexes.getOrNull(n + 1) ?: lines.size
            val weekdays = dayHeader(lines[start]).orEmpty()
            RawDay(lines[start].text, weekdays, lines.subList(start + 1, end))
        }
        return preamble to days
    }

    /** Weekday della riga se è un'intestazione di giorno (lista vuota per "Giorno A"); null se non lo è. */
    internal fun dayHeader(line: TextLine): List<Int>? {
        val normalized = ExerciseMatcher.normalize(line.text)
        if (normalized.isEmpty()) return null
        val tokens = normalized.split(' ')
        val weekdays = tokens.mapNotNull { weekdayTokens[it] }.distinct()
        if (line.isHeading) {
            if (weekdays.isNotEmpty()) return weekdays
            if (dayPattern.containsMatchIn(normalized)) return emptyList()
            return null
        }
        // Riga normale che inizia con "Giorno A", "Day 1"... e non contiene una prescrizione (3x8).
        if (dayPattern.containsMatchIn(normalized) && !prescription.containsMatchIn(normalized)) return emptyList()
        // Riga normale: solo giorni (e congiunzioni) prima di ':' o ' - ' ("Lunedì: petto", "Mar e Ven: lower", "Lun/Gio - Push").
        val head = line.text.split(':', limit = 2).takeIf { it.size == 2 }?.first()
            ?: line.text.split(" - ", limit = 2).takeIf { it.size == 2 }?.first()
            ?: return null
        val headTokens = ExerciseMatcher.normalize(head).split(' ').filter { it.isNotEmpty() }
        val headDays = headTokens.mapNotNull { weekdayTokens[it] }
        val onlyDays = headTokens.isNotEmpty() && headTokens.all { it in weekdayTokens || it in connectors }
        return if (onlyDays && headDays.isNotEmpty()) headDays.distinct() else null
    }
}
