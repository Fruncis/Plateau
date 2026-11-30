package com.plateau.app.domain.service

import com.plateau.app.domain.model.ManualPlanDraft

sealed interface PlanDraftError {
    data object BlankName : PlanDraftError
    data object NoDays : PlanDraftError
    data class DayWithoutExercises(val dayIndex: Int) : PlanDraftError
    data class RepsMinGreaterThanMax(val dayIndex: Int, val itemIndex: Int) : PlanDraftError
    data class SetsLessThanOne(val dayIndex: Int, val itemIndex: Int) : PlanDraftError
    data class InvalidReps(val dayIndex: Int, val itemIndex: Int) : PlanDraftError
    /** Più giorni sullo stesso weekday ([dayIndices], in ordine): PlanDayDao.getByWeekday ne restituisce uno solo. */
    data class DuplicateWeekday(val weekday: Int, val dayIndices: List<Int>) : PlanDraftError
    data class InvalidWeekday(val dayIndex: Int) : PlanDraftError
}

object PlanDraftValidator {
    private val WeekdayNames = listOf("lunedì", "martedì", "mercoledì", "giovedì", "venerdì", "sabato", "domenica")

    fun validate(draft: ManualPlanDraft): List<PlanDraftError> = buildList {
        if (draft.name.isBlank()) add(PlanDraftError.BlankName)
        if (draft.days.isEmpty()) add(PlanDraftError.NoDays)
        draft.days.forEachIndexed { d, day ->
            if (day.weekday != null && day.weekday !in 1..7) add(PlanDraftError.InvalidWeekday(d))
            if (day.items.isEmpty()) add(PlanDraftError.DayWithoutExercises(d))
            day.items.forEachIndexed { i, item ->
                if (item.sets < 1) add(PlanDraftError.SetsLessThanOne(d, i))
                if (item.repsMin < 1 || item.repsMax < 1) add(PlanDraftError.InvalidReps(d, i))
                if (item.repsMin > item.repsMax) add(PlanDraftError.RepsMinGreaterThanMax(d, i))
            }
        }
        draft.days.withIndex().filter { it.value.weekday != null }
            .groupBy({ it.value.weekday!! }, { it.index })
            .filter { it.value.size > 1 }.toSortedMap()
            .forEach { (weekday, days) -> add(PlanDraftError.DuplicateWeekday(weekday, days)) }
    }

    /** I giorni a cui appartiene l'errore (vuoto per nome e "nessun giorno"). */
    fun daysOf(error: PlanDraftError): List<Int> = when (error) {
        PlanDraftError.BlankName, PlanDraftError.NoDays -> emptyList()
        is PlanDraftError.DayWithoutExercises -> listOf(error.dayIndex)
        is PlanDraftError.RepsMinGreaterThanMax -> listOf(error.dayIndex)
        is PlanDraftError.SetsLessThanOne -> listOf(error.dayIndex)
        is PlanDraftError.InvalidReps -> listOf(error.dayIndex)
        is PlanDraftError.InvalidWeekday -> listOf(error.dayIndex)
        is PlanDraftError.DuplicateWeekday -> error.dayIndices
    }

    /** Gli errori da mostrare sulla card del giorno [day], nell'ordine di [validate]. */
    fun dayErrors(errors: List<PlanDraftError>, day: Int): List<PlanDraftError> = errors.filter { day in daysOf(it) }

    /** Il primo giorno con un errore, per portarcelo sotto gli occhi; null se gli errori non riguardano un giorno. */
    fun firstErrorDay(errors: List<PlanDraftError>): Int? = errors.flatMap(::daysOf).minOrNull()

    /** L'esercizio dell'errore, se ne riguarda uno: (giorno, posizione). */
    fun itemOf(error: PlanDraftError): Pair<Int, Int>? = when (error) {
        is PlanDraftError.RepsMinGreaterThanMax -> error.dayIndex to error.itemIndex
        is PlanDraftError.SetsLessThanOne -> error.dayIndex to error.itemIndex
        is PlanDraftError.InvalidReps -> error.dayIndex to error.itemIndex
        else -> null
    }

    /** Messaggio in italiano che dice cosa correggere, con i nomi dei giorni e degli esercizi. */
    fun message(error: PlanDraftError, draft: ManualPlanDraft, exerciseName: (String) -> String): String {
        fun label(d: Int) = draft.days.getOrNull(d)?.label?.takeIf { it.isNotBlank() } ?: "Giorno ${d + 1}"
        fun exercise(d: Int, i: Int) = draft.days.getOrNull(d)?.items?.getOrNull(i)?.let { exerciseName(it.exerciseId) } ?: "Esercizio ${i + 1}"
        return when (error) {
            PlanDraftError.BlankName -> "Dai un nome alla scheda"
            PlanDraftError.NoDays -> "Aggiungi almeno un giorno"
            is PlanDraftError.DayWithoutExercises -> "${label(error.dayIndex)} non ha esercizi: aggiungine almeno uno"
            is PlanDraftError.RepsMinGreaterThanMax -> {
                val item = draft.days[error.dayIndex].items[error.itemIndex]
                "${exercise(error.dayIndex, error.itemIndex)}: le ripetizioni minime (${item.repsMin}) superano le massime (${item.repsMax})"
            }
            is PlanDraftError.SetsLessThanOne -> "${exercise(error.dayIndex, error.itemIndex)}: serve almeno una serie"
            is PlanDraftError.InvalidReps -> "${exercise(error.dayIndex, error.itemIndex)}: ripetizioni non valide"
            is PlanDraftError.DuplicateWeekday -> {
                val names = error.dayIndices.map(::label)
                val weekday = WeekdayNames.getOrElse(error.weekday - 1) { "lo stesso giorno" }
                if (names.size == 2) "${names[0]} e ${names[1]} sono tutti e due di $weekday: cambiane uno"
                else "${names.dropLast(1).joinToString(", ")} e ${names.last()} sono tutti di $weekday: lasciane uno"
            }
            is PlanDraftError.InvalidWeekday -> "${label(error.dayIndex)}: giorno della settimana non valido"
        }
    }
}
