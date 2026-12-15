package com.plateau.app.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.plateau.app.MainActivity
import com.plateau.app.R
import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.domain.service.ReminderKind
import com.plateau.app.domain.service.ReminderTexts
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Promemoria del giorno di allenamento: apre la Home. Senza permesso non notifica. */
@Singleton
open class WorkoutReminderNotifier @Inject constructor(@ApplicationContext private val context: Context) {

    open fun notify(kind: ReminderKind, day: PlanDayWithExercises) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Promemoria allenamento", NotificationManager.IMPORTANCE_DEFAULT))
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(RotationNotifier.EXTRA_OPEN, OPEN_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(context, NOTIFICATION_ID, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = ReminderTexts.build(kind, day)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(text.title)
            .setContentText(text.body)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // permesso revocato nel frattempo
        }
    }

    companion object {
        const val CHANNEL_ID = "workout_reminder"
        const val NOTIFICATION_ID = 1002
        const val OPEN_HOME = "home"
    }
}
