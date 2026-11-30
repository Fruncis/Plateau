package com.plateau.app.notification

import android.app.NotificationManager
import android.content.Context
import android.os.Vibrator
import androidx.test.core.app.ApplicationProvider
import com.plateau.app.Fx
import com.plateau.app.domain.model.ActiveSession
import com.plateau.app.domain.model.PlanExerciseWithDetails
import com.plateau.app.domain.model.SetRowSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Notifiche della seduta: quelle che il servizio (o il ripiego) posta, cancella e fa vibrare. */
@RunWith(RobolectricTestRunner::class)
class WorkoutSessionServiceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val notifier = WorkoutNotifier(context)

    @org.junit.Before fun grant() {
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    private val session = ActiveSession(
        planDayId = "d1", dayLabel = "Push A",
        items = listOf(PlanExerciseWithDetails(Fx.pe("x1", "d1", "bench", 0, sets = 3), Fx.exercise("bench", name = "Panca piana"), emptyList())),
        exerciseIndex = 0,
        sets = listOf(SetRowSnapshot(0, 60.0, 8, true), SetRowSnapshot(1, null, null, false), SetRowSnapshot(2, null, null, false)),
        weightInput = "60", repsInput = "8", sessionId = "s", firstSetAtMs = 0, lastSetAtMs = 0, restEndsAtMs = System.currentTimeMillis() + 60_000,
    )


    @Test fun start_postsOngoingNotification() {
        notifier.postOngoing(session)
        val n = shadowOf(manager).getNotification(WorkoutNotifier.ID_ONGOING)
        assertNotNull(n)
        assertEquals(WorkoutNotifier.CHANNEL_ONGOING, n.channelId)
        assertEquals("Push A · Esercizio 1 di 1", shadowOf(n).contentTitle)
        assertTrue(n.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0)
    }

    @Test fun restEnd_postsRestOver() {
        notifier.restOver(session)
        val n = shadowOf(manager).getNotification(WorkoutNotifier.ID_REST_OVER)
        assertNotNull(n)
        assertEquals(WorkoutNotifier.CHANNEL_REST, n.channelId)
        assertEquals("Recupero finito", shadowOf(n).contentTitle)
    }

    @Test fun vibratesDirectly_whenNotificationsBlocked() {
        shadowOf(manager).setNotificationsEnabled(false)
        notifier.restOver(session)
        assertNull(shadowOf(manager).getNotification(WorkoutNotifier.ID_REST_OVER))
        assertTrue(shadowOf(context.getSystemService(Vibrator::class.java)).isVibrating)
    }

    @Test fun stop_whenSessionCleared_removesNotifications() {
        notifier.postOngoing(session)
        notifier.restOver(session)
        notifier.cancelAll()
        assertNull(shadowOf(manager).getNotification(WorkoutNotifier.ID_ONGOING))
        assertNull(shadowOf(manager).getNotification(WorkoutNotifier.ID_REST_OVER))
    }

    @Test fun restOverAndRefresh_dropsTheCountdown() {
        notifier.postOngoing(session)
        notifier.restOverAndRefresh(session)
        val n = shadowOf(manager).getNotification(WorkoutNotifier.ID_ONGOING)
        assertEquals(false, n.extras.getBoolean(android.app.Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals(0, n.actions?.size ?: 0)
        assertNotNull(shadowOf(manager).getNotification(WorkoutNotifier.ID_REST_OVER))
    }
}
