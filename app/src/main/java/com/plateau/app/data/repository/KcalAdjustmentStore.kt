package com.plateau.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.plateau.app.domain.model.GoalType
import com.plateau.app.domain.service.AdaptiveKcal
import com.plateau.app.domain.service.NutritionThresholds
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Correzione kcal corrente e data dell'ultimo aggiustamento (al più uno ogni 7 giorni). */
@Singleton
class KcalAdjustmentStore @Inject constructor(private val dataStore: DataStore<Preferences>) {
    private val valueKey = intPreferencesKey("kcal_adjustment")
    private val dateKey = longPreferencesKey("kcal_adjustment_epoch_day")

    suspend fun get(): Int = dataStore.data.first()[valueKey] ?: 0

    suspend fun applyIfDue(goal: GoalType, weeklyChangePercent: Double?, today: LocalDate): Int {
        val prefs = dataStore.data.first()
        val current = prefs[valueKey] ?: 0
        val last = prefs[dateKey]?.let(LocalDate::ofEpochDay)
        if (last != null && ChronoUnit.DAYS.between(last, today) < NutritionThresholds.ADJUSTMENT_INTERVAL_DAYS) return current
        val next = AdaptiveKcal.nextAdjustment(goal, weeklyChangePercent, current)
        if (weeklyChangePercent == null) return current
        dataStore.edit {
            it[valueKey] = next
            it[dateKey] = today.toEpochDay()
        }
        return next
    }
}
