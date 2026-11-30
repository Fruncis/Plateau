package com.plateau.app.domain.service

import com.plateau.app.domain.model.ActiveSession

data class OngoingText(val title: String, val body: String)

/** Testi della notifica fissa e di fine recupero per la seduta in corso. */
object WorkoutNotificationTexts {
    fun ongoing(s: ActiveSession): OngoingText = OngoingText(
        "${s.dayLabel} · Esercizio ${s.exerciseIndex + 1} di ${s.items.size}",
        "${exerciseName(s)} · serie ${activeSet(s)} di ${s.sets.size}",
    )

    fun restOver(s: ActiveSession): OngoingText = OngoingText("Recupero finito", "Serie ${activeSet(s)} di ${exerciseName(s)}")

    private fun exerciseName(s: ActiveSession) = s.items.getOrNull(s.exerciseIndex)?.exercise?.name ?: ""

    /** Numero (da 1) della serie da fare; con tutte fatte, l'ultima. */
    private fun activeSet(s: ActiveSession): Int =
        s.sets.indexOfFirst { !it.completed }.let { if (it == -1) s.sets.size else it + 1 }
}

enum class WorkoutMode { SERVICE, FALLBACK }

/** Servizio "salute" se il sistema non chiede "Attività fisica" (prima di Android 14) o se è concesso. */
fun workoutMode(sdk: Int, activityRecognitionGranted: Boolean): WorkoutMode =
    if (sdk < 34 || activityRecognitionGranted) WorkoutMode.SERVICE else WorkoutMode.FALLBACK
