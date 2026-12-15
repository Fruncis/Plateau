package com.plateau.app.domain.service

import com.plateau.app.domain.model.ManualDayDraft
import com.plateau.app.domain.model.ManualItemDraft
import com.plateau.app.domain.model.ManualPlanDraft
import org.junit.Assert.assertEquals
import org.junit.Test

class PlanDraftValidatorTest {
    private val names = mapOf("row" to "Rematore", "bench" to "Panca piana")
    private fun name(id: String) = names[id] ?: id
    private fun item(id: String = "bench", min: Int = 8, max: Int = 12) = ManualItemDraft(id, 3, min, max, 90)
    private fun day(label: String, weekday: Int?, items: List<ManualItemDraft> = listOf(item())) = ManualDayDraft(weekday, label, items)

    @Test fun message_dayWithoutExercises_usesLabel() {
        val draft = ManualPlanDraft("A", 1, listOf(day("Push A", 1, emptyList())))
        val error = PlanDraftValidator.validate(draft).single()
        assertEquals("Push A non ha esercizi: aggiungine almeno uno", PlanDraftValidator.message(error, draft, ::name))
    }

    @Test fun message_duplicateWeekday_namesBothDaysAndWeekday() {
        val draft = ManualPlanDraft("A", 1, listOf(day("Push A", 1), day("Push B", 1)))
        val error = PlanDraftValidator.validate(draft).single()
        assertEquals(PlanDraftError.DuplicateWeekday(1, listOf(0, 1)), error)
        assertEquals("Push A e Push B sono tutti e due di lunedì: cambiane uno", PlanDraftValidator.message(error, draft, ::name))
    }

    @Test fun message_duplicateWeekday_threeDays() {
        val draft = ManualPlanDraft("A", 1, listOf(day("A", 3), day("B", 3), day("C", 3)))
        val error = PlanDraftValidator.validate(draft).single()
        assertEquals("A, B e C sono tutti di mercoledì: lasciane uno", PlanDraftValidator.message(error, draft, ::name))
    }

    @Test fun message_repsMinGreaterThanMax_namesExerciseAndValues() {
        val draft = ManualPlanDraft("A", 1, listOf(day("Pull", 2, listOf(item("row", 12, 8)))))
        val error = PlanDraftValidator.validate(draft).single()
        assertEquals("Rematore: le ripetizioni minime (12) superano le massime (8)", PlanDraftValidator.message(error, draft, ::name))
    }

    @Test fun dayErrors_bothShown() {
        val draft = ManualPlanDraft("A", 1, listOf(day("Push A", 1, emptyList()), day("Push B", 1)))
        val messages = PlanDraftValidator.dayErrors(PlanDraftValidator.validate(draft), 0).map { PlanDraftValidator.message(it, draft, ::name) }
        assertEquals(
            listOf("Push A non ha esercizi: aggiungine almeno uno", "Push A e Push B sono tutti e due di lunedì: cambiane uno"),
            messages,
        )
    }

    @Test fun firstErrorDay_isSmallestDayIndex() {
        val draft = ManualPlanDraft("A", 1, listOf(day("A", 1), day("B", 2, emptyList()), day("C", 1)))
        assertEquals(0, PlanDraftValidator.firstErrorDay(PlanDraftValidator.validate(draft)))
    }
}
