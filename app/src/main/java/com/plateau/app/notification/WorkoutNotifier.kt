package com.plateau.app.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.plateau.app.MainActivity
import com.plateau.app.R
import com.plateau.app.domain.model.ActiveSession
import com.plateau.app.domain.service.WorkoutNotificationTexts
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Notifica fissa della seduta e avviso di fine recupero (o vibrazione diretta se le notifiche sono bloccate). */
@Singleton
open class WorkoutNotifier @Inject constructor(@ApplicationContext private val context: Context) {

    private val manager get() = context.getSystemService(NotificationManager::class.java)

    private fun ensureChannels() {
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ONGOING, "Allenamento in corso", NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null) }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_REST, "Fine recupero", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                vibrationPattern = VIBRATION
            }
        )
    }

    private fun openSession(): PendingIntent = PendingIntent.getActivity(
        context, ID_ONGOING,
        Intent(context, MainActivity::class.java)
            .putExtra(RotationNotifier.EXTRA_OPEN, OPEN_SESSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun skipRest(): PendingIntent = PendingIntent.getBroadcast(
        context, 1,
        Intent(context, RestAlarmReceiver::class.java).setAction(RestAlarmReceiver.ACTION_SKIP_REST),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** La notifica fissa: durante il recupero il conto alla rovescia lo disegna il sistema. */
    fun buildOngoing(s: ActiveSession): Notification {
        ensureChannels()
        val text = WorkoutNotificationTexts.ongoing(s)
        val rest = s.restEndsAtMs?.takeIf { it > System.currentTimeMillis() }
        return NotificationCompat.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(text.title)
            .setContentText(text.body)
            .setContentIntent(openSession())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .apply {
                if (rest != null) {
                    setWhen(rest).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
                    addAction(0, "Salta recupero", skipRest())
                } else setShowWhen(false)
            }
            .build()
    }

    /** Notifica minima per un avvio del servizio quando la seduta è già stata chiusa (viene tolta subito). */
    fun buildPlaceholder(): Notification {
        ensureChannels()
        return NotificationCompat.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Allenamento")
            .setSilent(true)
            .build()
    }

    /** Notifica fissa postata dall'app (ripiego senza servizio). */
    fun postOngoing(s: ActiveSession) {
        if (!canNotify()) return
        try { NotificationManagerCompat.from(context).notify(ID_ONGOING, buildOngoing(s)) } catch (_: SecurityException) { }
    }

    /** Fine recupero: notifica che vibra, oppure solo vibrazione se le notifiche non sono permesse. */
    open fun restOver(s: ActiveSession) {
        ensureChannels()
        if (!canNotify()) { vibrate(); return }
        val text = WorkoutNotificationTexts.restOver(s)
        val n = NotificationCompat.Builder(context, CHANNEL_REST)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(text.title)
            .setContentText(text.body)
            .setContentIntent(openSession())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVibrate(VIBRATION)
            .build()
        try { NotificationManagerCompat.from(context).notify(ID_REST_OVER, n) } catch (_: SecurityException) { vibrate() }
    }

    /** Fine recupero nel ripiego: avviso e notifica fissa senza conto alla rovescia (né "Salta recupero"). */
    fun restOverAndRefresh(s: ActiveSession) {
        restOver(s)
        postOngoing(s.copy(restEndsAtMs = null))
    }

    fun cancelRestOver() = manager.cancel(ID_REST_OVER)

    open fun cancelAll() {
        manager.cancel(ID_ONGOING)
        manager.cancel(ID_REST_OVER)
    }

    private fun canNotify(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
        vibrator.vibrate(VibrationEffect.createWaveform(VIBRATION, -1))
    }

    companion object {
        const val CHANNEL_ONGOING = "active_workout"
        const val CHANNEL_REST = "rest_over"
        const val ID_ONGOING = 2001
        const val ID_REST_OVER = 2002
        const val OPEN_SESSION = "session"
        val VIBRATION = longArrayOf(0, 300, 150, 300)
    }
}
