package com.plateau.app.domain.service

enum class SplitType { FULL_BODY, UPPER_LOWER, PPL }

data class DayTemplate(val label: String, val muscleIds: List<String>)

/** Scelta dello split e dei gruppi per giorno (ADR-004). Weekday: 1 = lunedì ... 7 = domenica. */
object SplitSelector {
    val PUSH = listOf("chest", "shoulders", "triceps")
    val PULL = listOf("back", "rear_delts", "traps", "biceps", "forearms", "lower_back")
    val LEGS = listOf("quads", "hamstrings", "glutes", "calves", "abs")

    fun select(daysPerWeek: Int): SplitType = when (daysPerWeek) {
        1, 2, 3 -> SplitType.FULL_BODY
        4 -> SplitType.UPPER_LOWER
        5, 6 -> SplitType.PPL
        else -> throw IllegalArgumentException("Giorni per settimana non validi: $daysPerWeek")
    }

    fun weekdays(daysPerWeek: Int): List<Int> = when (daysPerWeek) {
        1 -> listOf(1)
        2 -> listOf(1, 4)
        3 -> listOf(1, 3, 5)
        4 -> listOf(1, 2, 4, 5)
        5 -> listOf(1, 2, 3, 4, 5)
        6 -> listOf(1, 2, 3, 4, 5, 6)
        else -> throw IllegalArgumentException("Giorni per settimana non validi: $daysPerWeek")
    }

    /**
     * Gruppi per giorno: la partizione dello split filtrata sui gruppi richiesti; i gruppi richiesti fuori
     * dalla partizione vanno nel giorno meno carico; un giorno rimasto vuoto riceve tutti i gruppi richiesti
     * (mai giorni vuoti).
     */
    fun templates(split: SplitType, daysPerWeek: Int, requested: Set<String>): List<DayTemplate> {
        require(requested.isNotEmpty()) { "Nessun gruppo muscolare richiesto" }
        val ordered = (PUSH + PULL + LEGS).filter { it in requested } + requested.filter { it !in PUSH + PULL + LEGS }.sorted()
        val base: List<Pair<String, List<String>>> = when (split) {
            SplitType.FULL_BODY -> List(daysPerWeek) { "Full body ${'A' + it}" to ordered }
            SplitType.UPPER_LOWER -> List(daysPerWeek) { i -> if (i % 2 == 0) "Upper" to PUSH + PULL else "Lower" to LEGS }
            SplitType.PPL -> List(daysPerWeek) { i ->
                when (i % 3) { 0 -> "Push" to PUSH; 1 -> "Pull" to PULL; else -> "Legs" to LEGS }
            }
        }
        val days = base.map { (label, muscles) -> label to muscles.filter { it in requested }.toMutableList() }
        if (split != SplitType.FULL_BODY) {
            val covered = days.flatMap { it.second }.toSet()
            ordered.filter { it !in covered }.forEach { muscle -> days.minBy { it.second.size }.second += muscle }
        }
        return days.map { (label, muscles) -> DayTemplate(label, muscles.ifEmpty { ordered }.distinct()) }
    }
}
