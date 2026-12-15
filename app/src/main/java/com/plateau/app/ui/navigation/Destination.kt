package com.plateau.app.ui.navigation

import android.net.Uri
import com.plateau.app.domain.body.CapturePose

sealed class Destination(val route: String, val label: String) {
    data object Home : Destination("home", "Oggi")
    data object Plans : Destination("plans", "Schede")
    data object Discover : Destination("discover", "Scopri")
    data object Progress : Destination("progress", "Progressi")
    data object Photo : Destination("photo", "Foto")
    data object Session : Destination(SESSION_PATTERN, "Sessione")
    data object Profile : Destination("profile", "Profilo")
    data object Generator : Destination("plans/generate", "Genera scheda")
    data object PlanEditor : Destination("plans/new", "Nuova scheda")
    data class ImportReview(val importId: String) : Destination("import-review/${Uri.encode(importId)}", "Importa")

    // Schermate figlie (push, tab bar nascosta)
    data class ExerciseDetail(val exerciseId: String) : Destination("exercise/${Uri.encode(exerciseId)}", "Esercizio")
    data class PlanDetail(val planId: String) : Destination("plan/${Uri.encode(planId)}", "Scheda")
    data class PlanEdit(val planId: String) : Destination("plan/${Uri.encode(planId)}/edit", "Modifica scheda")
    data object NewPlan : Destination("plan-new", "Nuova scheda")
    /** Si apre sulla posa scelta nel report. */
    data class PhotoCapture(val pose: CapturePose, val replaceId: String? = null) :
        Destination("photo-capture?pose=${pose.name}" + (replaceId?.let { "&replace=${Uri.encode(it)}" } ?: ""), "Scatta foto")
    data object PhotoGallery : Destination("photo-gallery", "Tutte le foto")
    /** [replace]: si apre già sul foglio "Sostituisci la foto" (dal report dopo lo scatto). */
    data class PhotoViewer(val photoId: String, val replace: Boolean = false) :
        Destination("photo/${Uri.encode(photoId)}" + if (replace) "?edit=true" else "", "Foto")

    companion object {
        const val SESSION_PATTERN = "session/{planDayId}"
        const val DISCOVER_PATTERN = "discover?muscle={muscle}"

        fun discoverRoute(muscleId: String): String = "discover?muscle=${Uri.encode(muscleId)}"
        const val IMPORT_ID = "importId"
        const val importReviewPattern = "import-review/{importId}"

        /** Le cinque voci della barra inferiore, in ordine. */
        val tabs: List<Destination> get() = listOf(Home, Plans, Progress, Photo, Profile)

        /** Rotta della sessione per un giorno della scheda (id codificato). */
        fun sessionRoute(planDayId: String): String = "session/${Uri.encode(planDayId)}"

        /**
         * Voce della barra per la rotta corrente: solo le schermate principali ("discover?muscle=..." compreso).
         * Le schermate figlie ("plans/new", "plans/generate", sessione, import, profilo) non hanno la barra:
         * è flottante e coprirebbe le loro azioni.
         */
        fun tabFor(route: String?): Destination? {
            val root = route?.substringBefore('?') ?: return null
            return tabs.firstOrNull { it.route == root }
        }

        const val exerciseDetailPattern = "exercise/{exerciseId}"
        const val planDetailPattern = "plan/{planId}"
        const val planEditPattern = "plan/{planId}/edit"
        const val photoCapturePattern = "photo-capture?pose={pose}&replace={replace}"
        const val PHOTO_ID = "photoId"
        const val PHOTO_EDIT = "edit"
        const val photoViewerPattern = "photo/{photoId}?edit={edit}"

        /** Chiave del savedStateHandle del report: la posa dell'ultimo scatto salvato. */
        const val capturedPoseKey = "capturedPose"
    }
}
