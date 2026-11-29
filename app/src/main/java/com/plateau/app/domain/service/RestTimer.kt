package com.plateau.app.domain.service

import java.time.Duration
import java.time.Instant

/** Timer di recupero calcolato dagli istanti: sopravvive a rotazione, blocco schermo e ricreazione. */
object RestTimer {
    /** Secondi mancanti a [endsAt], arrotondati per eccesso; mai negativi. */
    fun remainingSeconds(now: Instant, endsAt: Instant): Int {
        val ms = Duration.between(now, endsAt).toMillis()
        if (ms <= 0) return 0
        return ((ms + 999) / 1000).toInt()
    }
}
