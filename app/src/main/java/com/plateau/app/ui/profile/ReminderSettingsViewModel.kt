package com.plateau.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.ReminderSettingsRepository
import com.plateau.app.domain.model.ReminderSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Card "Promemoria" del Profilo: preferenze salvate subito, la sera sempre dopo il mattino. */
@HiltViewModel
class ReminderSettingsViewModel @Inject constructor(
    private val repository: ReminderSettingsRepository,
    plans: PlanRepository,
) : ViewModel() {

    val reminders: StateFlow<ReminderSettings> =
        repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, ReminderSettings())

    /** true finché non si sa (niente avviso che lampeggia). */
    val planHasWeekdays: StateFlow<Boolean> = plans.getActivePlanDetail()
        .map { plan -> plan?.days?.any { it.day.weekday != null } == true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setRemindersEnabled(enabled: Boolean) { viewModelScope.launch { repository.setEnabled(enabled) } }

    fun setEveningEnabled(enabled: Boolean) { viewModelScope.launch { repository.setEveningEnabled(enabled) } }

    /** false se il mattino non resterebbe prima della sera. */
    fun setMorningMinute(minute: Int): Boolean {
        if (minute !in 0 until MINUTES_PER_DAY || minute >= reminders.value.eveningMinute) return false
        viewModelScope.launch { repository.setMorningMinute(minute) }
        return true
    }

    /** false se la sera non resterebbe dopo il mattino. */
    fun setEveningMinute(minute: Int): Boolean {
        if (minute !in 0 until MINUTES_PER_DAY || minute <= reminders.value.morningMinute) return false
        viewModelScope.launch { repository.setEveningMinute(minute) }
        return true
    }

    private companion object {
        const val MINUTES_PER_DAY = 24 * 60
    }
}
