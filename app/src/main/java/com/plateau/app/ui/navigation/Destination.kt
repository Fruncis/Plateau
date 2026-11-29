package com.plateau.app.ui.navigation

import android.net.Uri
import com.plateau.app.domain.body.CapturePose

sealed class Destination(val route: String, val label: String) {
    data object Home : Destination("home", "Oggi")
    data object Session : Destination("session", "Sessione")
    data object Plans : Destination("plans", "Schede")
    data object Discover : Destination("discover", "Scopri")
    data object Progress : Destination("progress", "Progressi")
    data object Photo : Destination("photo", "Foto")
    data class ImportReview(val input: String) : Destination("import-review/${Uri.encode(input)}", "Importa")

    // Schermate figlie (push, tab bar nascosta)
    data class ExerciseDetail(val exerciseId: String) : Destination("exercise/${Uri.encode(exerciseId)}", "Esercizio")
    data class PlanDetail(val planId: String) : Destination("plan/${Uri.encode(planId)}", "Scheda")
    data class PlanEdit(val planId: String) : Destination("plan/${Uri.encode(planId)}/edit", "Modifica scheda")
    data object NewPlan : Destination("plan-new", "Nuova scheda")
    /** Si apre sulla posa scelta nel report. */
    data class PhotoCapture(val pose: CapturePose) : Destination("photo-capture?pose=${pose.name}", "Scatta foto")

    companion object {
        const val importReviewPattern = "import-review/{input}"
        const val exerciseDetailPattern = "exercise/{exerciseId}"
        const val planDetailPattern = "plan/{planId}"
        const val planEditPattern = "plan/{planId}/edit"
        const val photoCapturePattern = "photo-capture?pose={pose}"

        /** Chiave del savedStateHandle del report: la posa dell'ultimo scatto salvato. */
        const val capturedPoseKey = "capturedPose"
    }
}
