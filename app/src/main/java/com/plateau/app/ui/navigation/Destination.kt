package com.plateau.app.ui.navigation

import android.net.Uri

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

    companion object {
        const val SESSION_PATTERN = "session/{planDayId}"
        const val DISCOVER_PATTERN = "discover?muscle={muscle}"

        fun discoverRoute(muscleId: String): String = "discover?muscle=${Uri.encode(muscleId)}"
        const val IMPORT_ID = "importId"
        const val importReviewPattern = "import-review/{importId}"

        /** Le cinque voci della barra inferiore, in ordine. */
        val tabs: List<Destination> get() = listOf(Home, Plans, Discover, Progress, Photo)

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
    }
}
