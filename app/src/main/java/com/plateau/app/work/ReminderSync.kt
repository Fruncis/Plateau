package com.plateau.app.work

import android.util.Log
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.ReminderSettingsRepository
import com.plateau.app.domain.model.PlanDetail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Riprogramma i promemoria quando cambiano le preferenze o i giorni della scheda attiva (attivazione,
 * archiviazione, giorni della settimana). Il primo valore copre l'avvio dell'app.
 */
@Singleton
class ReminderSync internal constructor(
    private val scheduler: ReminderScheduler,
    private val settings: ReminderSettingsRepository,
    private val activePlan: Flow<PlanDetail?>,
) {
    @Inject constructor(scheduler: ReminderScheduler, settings: ReminderSettingsRepository, plans: PlanRepository) :
        this(scheduler, settings, plans.getActivePlanDetail())

    fun start(scope: CoroutineScope): Job = scope.launch {
        val schedule = activePlan.map { p -> p?.plan?.id to p?.days?.map { it.day.id to it.day.weekday } }
        combine(settings.settings, schedule) { s, d -> s to d }
            .distinctUntilChanged()
            .collectLatest {
                try {
                    scheduler.reschedule()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("ReminderSync", "Riprogrammazione promemoria non riuscita", e)
                }
            }
    }
}
