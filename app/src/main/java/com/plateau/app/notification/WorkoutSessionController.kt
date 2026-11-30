package com.plateau.app.notification

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.plateau.app.domain.model.ActiveSession
import com.plateau.app.domain.service.WorkoutMode
import com.plateau.app.domain.service.workoutMode
import com.plateau.app.domain.usecase.SessionEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tiene il servizio (o il ripiego) allineato alla seduta aperta: seduta aperta → servizio "salute" se permesso,
 * altrimenti notifica fissa dall'app e sveglia di fine recupero; nessuna seduta → tutto fermo e cancellato.
 */
@Singleton
class WorkoutSessionController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val engine: SessionEngine,
    private val notifier: WorkoutNotifier,
) {
    /** true mentre il servizio è stato avviato per la seduta corrente: si avvia una volta sola, non a ogni modifica. */
    @Volatile private var serviceRunning = false

    fun start(scope: CoroutineScope): Job = scope.launch {
        engine.active.collect { s -> try { apply(s) } catch (e: Exception) { Log.e(TAG, "Seduta in sottofondo non aggiornata", e) } }
    }

    /** Da chiamare quando cambia un permesso (es. "Attività fisica" appena concesso): ripassa al servizio se ora si può. */
    fun refresh() {
        try { apply(engine.active.value) } catch (e: Exception) { Log.e(TAG, "Seduta in sottofondo non aggiornata", e) }
    }

    private fun apply(s: ActiveSession?) {
        if (s == null) {
            serviceRunning = false
            context.stopService(Intent(context, WorkoutSessionService::class.java))
            cancelRestAlarm()
            notifier.cancelAll()
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
        if (workoutMode(Build.VERSION.SDK_INT, granted) == WorkoutMode.SERVICE) {
            // il servizio segue da solo le modifiche: qui si avvia solo al passaggio da "nessuna seduta" a "seduta aperta"
            if (serviceRunning || startService()) {
                serviceRunning = true
                cancelRestAlarm()
                return
            }
        }
        // ripiego: notifica dall'app e sveglia del recupero
        notifier.postOngoing(s)
        val restEnd = s.restEndsAtMs
        if (restEnd != null && restEnd > System.currentTimeMillis()) scheduleRestAlarm(restEnd) else cancelRestAlarm()
    }

    /** false se Android non lascia partire il servizio (es. app in sottofondo dopo un riavvio del processo). */
    private fun startService(): Boolean = try {
        ContextCompat.startForegroundService(context, Intent(context, WorkoutSessionService::class.java))
        true
    } catch (e: IllegalStateException) {
        false
    } catch (e: SecurityException) {
        false
    }

    private fun restIntent(): PendingIntent = PendingIntent.getBroadcast(
        context, 2,
        Intent(context, RestAlarmReceiver::class.java).setAction(RestAlarmReceiver.ACTION_REST_OVER),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun scheduleRestAlarm(at: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, restIntent())
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, restIntent())
    }

    private fun cancelRestAlarm() = context.getSystemService(AlarmManager::class.java).cancel(restIntent())

    private companion object { const val TAG = "WorkoutSession" }
}
