package com.plateau.app.domain.service

import com.plateau.app.domain.model.WeeklyVolumePoint
import kotlin.math.roundToInt

/**
 * Volume della settimana [selected] rispetto alla media delle *altre* settimane con dati, in percentuale arrotondata;
 * null se non ce ne sono (una sola settimana con dati non ha niente con cui confrontarsi).
 */
fun vsAverage(weeks: List<WeeklyVolumePoint>, selected: Int): Int? {
    val current = weeks.getOrNull(selected) ?: return null
    val others = weeks.filterIndexed { i, w -> i != selected && w.volume > 0 }
    if (others.isEmpty()) return null
    val avg = others.sumOf { it.volume } / others.size
    return ((current.volume / avg - 1) * 100).roundToInt()
}
