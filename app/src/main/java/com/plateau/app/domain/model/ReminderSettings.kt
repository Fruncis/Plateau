package com.plateau.app.domain.model

/** Promemoria dei giorni di allenamento. Orari in minuti dalla mezzanotte; il serale vale solo se dopo il mattutino. */
data class ReminderSettings(
    val enabled: Boolean = true,
    val morningMinute: Int = 480,
    val eveningEnabled: Boolean = true,
    val eveningMinute: Int = 1080,
)
