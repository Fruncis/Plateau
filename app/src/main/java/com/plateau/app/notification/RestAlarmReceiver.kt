package com.plateau.app.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.plateau.app.domain.usecase.SessionEngine
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Ripiego senza servizio: la sveglia di fine recupero e l'azione "Salta recupero" della notifica. */
@AndroidEntryPoint
class RestAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var engine: SessionEngine
    @Inject lateinit var notifier: WorkoutNotifier

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                if (engine.active.value == null) engine.restore()
                when (intent.action) {
                    ACTION_SKIP_REST -> engine.skipRest()
                    ACTION_REST_OVER -> engine.active.value?.let { notifier.restOverAndRefresh(it) }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_SKIP_REST = "com.plateau.app.SKIP_REST"
        const val ACTION_REST_OVER = "com.plateau.app.REST_OVER"
    }
}
