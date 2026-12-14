package com.plateau.app.domain.service

import com.plateau.app.domain.body.CaptureCheck
import com.plateau.app.domain.body.CheckStatus

/** Cosa dire sopra la fotocamera: una frase breve all'imperativo e, per ogni controllo, cosa fare. */
object CheckAdvice {
    val priority: List<String> = listOf("framing", "distance", "light", "exposure", "shadows")

    private val headlines = mapOf(
        "framing" to "Entra tutto",
        "distance" to "Cambia distanza",
        "light" to "Guarda la luce",
        "exposure" to "Cambia luce",
        "shadows" to "Ammorbidisci le ombre",
        "pose" to "Rifai la posa",
        "time" to "Scegli l'orario solito",
    )

    private val advices = mapOf(
        "framing" to "Allontanati finché testa e piedi stanno dentro, con un po' di margine.",
        "distance" to "Mettiti alla stessa distanza dell'ultima foto: avvicinati o allontanati di un passo.",
        "light" to "Mettiti di fronte alla finestra o alla luce, così i due lati del corpo sono uguali.",
        "exposure" to "Se l'immagine è scura accendi una luce, se è bruciata allontanati dalla fonte di luce.",
        "shadows" to "Evita la luce dall'alto o di lato: usa una luce diffusa davanti a te.",
        "pose" to "Ripeti la posa dell'ultima foto: braccia leggermente staccate, piedi alla larghezza delle anche.",
        "time" to "Scatta più o meno alla stessa ora dell'ultima foto, la luce sarà simile.",
    )

    fun headline(checks: List<CaptureCheck>): String {
        if (checks.isEmpty()) return "Entra nell'inquadratura"
        val rank = { c: CaptureCheck -> priority.indexOf(c.id).let { if (it < 0) priority.size else it } }
        val worst = checks.filter { it.status != CheckStatus.OK }
            .sortedWith(compareBy<CaptureCheck> { if (it.status == CheckStatus.FAIL) 0 else 1 }.thenBy(rank))
            .firstOrNull() ?: return "Tutto a posto"
        return headlines[worst.id] ?: "Sistema ${worst.label.lowercase()}"
    }

    fun advice(check: CaptureCheck): String = advices[check.id] ?: check.detail
}
