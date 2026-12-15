package com.plateau.app.ui.plans

import com.plateau.app.domain.model.PlanExerciseWithDetails
import com.plateau.app.ui.components.it
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Nomi e sigle dei giorni ISO (1 = lunedì). */
val WeekdayShort = listOf("L", "M", "M", "G", "V", "S", "D")
val WeekdayNames = listOf("Lunedì", "Martedì", "Mercoledì", "Giovedì", "Venerdì", "Sabato", "Domenica")

fun weekdayName(iso: Int?): String? = iso?.takeIf { it in 1..7 }?.let { WeekdayNames[it - 1] }

/** Obiettivo salvato in Plan.goal → etichetta. */
val Goals = listOf("BULK" to "Bulk", "CUT" to "Cut", "MAINTENANCE" to "Mantenimento")
fun goalLabel(goal: String): String = Goals.firstOrNull { it.first == goal }?.second ?: goal.lowercase().replaceFirstChar { it.uppercase() }

fun planPeriod(startMillis: Long, endMillis: Long? = null): String {
    val f = SimpleDateFormat("MMM yyyy", Locale.ITALY)
    val start = f.format(Date(startMillis)).replaceFirstChar { it.uppercase() }
    val end = endMillis?.let { f.format(Date(it)).replaceFirstChar { c -> c.uppercase() } }
    return if (end == null || end == start) start else "$start – $end"
}

/** "4 × 8–10 · 80 kg · 90 s" */
fun PlanExerciseWithDetails.summary(): String {
    val pe = planExercise
    val reps = if (pe.repsMin == pe.repsMax) "${pe.repsMin}" else "${pe.repsMin}–${pe.repsMax}"
    return listOfNotNull("${pe.sets} × $reps", pe.targetWeight?.let { "${it.it()} kg" }, "${pe.restSec} s").joinToString(" · ")
}
