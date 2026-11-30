package com.plateau.app.notification

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import com.plateau.app.domain.model.ActiveSession
import com.plateau.app.domain.usecase.SessionEngine
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Servizio in primo piano di tipo "salute" per tutta la seduta: tiene la notifica fissa aggiornata, a fine recupero
 * avvisa (o vibra) anche a schermo spento, e chiude la seduta dopo [SessionEngine.STALE_AFTER_MS] senza serie.
 */
@AndroidEntryPoint
class WorkoutSessionService : Service() {

    @Inject lateinit var engine: SessionEngine
    @Inject lateinit var notifier: WorkoutNotifier

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watch: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // startForeground va chiamato sempre (anche se la seduta è appena stata chiusa), altrimenti Android chiude l'app
        val current = engine.active.value
        ServiceCompat.startForeground(
            this, WorkoutNotifier.ID_ONGOING,
            if (current != null) notifier.buildOngoing(current) else notifier.buildPlaceholder(),
            if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0,
        )
        if (current == null) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        if (watch == null) watch = scope.launch { engine.active.collectLatest { onSession(it) } }
        return START_NOT_STICKY
    }

    private suspend fun onSession(s: ActiveSession?) {
        releaseWakeLock()
        if (s == null) {
            notifier.cancelAll()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        notifier.cancelRestOver()
        getSystemService(android.app.NotificationManager::class.java).notify(WorkoutNotifier.ID_ONGOING, notifier.buildOngoing(s))
        val now = System.currentTimeMillis()
        val restEnd = s.restEndsAtMs
        if (restEnd != null && restEnd > now) {
            acquireWakeLock(restEnd - now + WAKE_MARGIN_MS)
            delay(restEnd - now)
            notifier.restOver(s)
            getSystemService(android.app.NotificationManager::class.java).notify(WorkoutNotifier.ID_ONGOING, notifier.buildOngoing(s.copy(restEndsAtMs = null)))
            releaseWakeLock()
        }
        // nessuna serie per troppo tempo: la seduta si chiude da sola (collectLatest annulla l'attesa a ogni modifica)
        val lastActivity = s.lastSetAtMs ?: s.firstSetAtMs ?: return
        val left = lastActivity + SessionEngine.STALE_AFTER_MS - System.currentTimeMillis()
        if (left > 0) delay(left)
        engine.closeIfStale()
    }

    private fun acquireWakeLock(timeoutMs: Long) {
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "plateau:rest").apply { acquire(timeoutMs) }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val WAKE_MARGIN_MS = 10_000L
    }
}
