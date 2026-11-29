package com.plateau.app.domain.service

import com.plateau.app.domain.model.ManualPlanDraft

sealed interface PlanDraftError {
    data object BlankName : PlanDraftError
    data object NoDays : PlanDraftError
    data class DayWithoutExercises(val dayIndex: Int) : PlanDraftError
    data class RepsMinGreaterThanMax(val dayIndex: Int, val itemIndex: Int) : PlanDraftError
    data class SetsLessThanOne(val dayIndex: Int, val itemIndex: Int) : PlanDraftError
    data class InvalidReps(val dayIndex: Int, val itemIndex: Int) : PlanDraftError
    /** Due giorni sullo stesso weekday: PlanDayDao.getByWeekday ne restituisce uno solo. */
    data class DuplicateWeekday(val weekday: Int) : PlanDraftError
    data class InvalidWeekday(val dayIndex: Int) : PlanDraftError
}

object PlanDraftValidator {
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
        draft.days.mapNotNull { it.weekday }.groupingBy { it }.eachCount()
            .filter { it.value > 1 }.keys.sorted()
            .forEach { add(PlanDraftError.DuplicateWeekday(it)) }
    }

    /** Messaggio in italiano per la UI. */
    fun message(error: PlanDraftError): String = when (error) {
        PlanDraftError.BlankName -> "Dai un nome alla scheda"
        PlanDraftError.NoDays -> "Aggiungi almeno un giorno"
        is PlanDraftError.DayWithoutExercises -> "Il giorno ${error.dayIndex + 1} non ha esercizi"
        is PlanDraftError.RepsMinGreaterThanMax -> "Giorno ${error.dayIndex + 1}: le ripetizioni minime superano le massime"
        is PlanDraftError.SetsLessThanOne -> "Giorno ${error.dayIndex + 1}: serve almeno una serie"
        is PlanDraftError.InvalidReps -> "Giorno ${error.dayIndex + 1}: ripetizioni non valide"
        is PlanDraftError.DuplicateWeekday -> "Due giorni sono assegnati allo stesso giorno della settimana"
        is PlanDraftError.InvalidWeekday -> "Giorno ${error.dayIndex + 1}: giorno della settimana non valido"
    }
}
