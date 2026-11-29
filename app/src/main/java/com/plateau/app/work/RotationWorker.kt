package com.plateau.app.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.plateau.app.domain.model.RotationResult
import com.plateau.app.domain.usecase.RotatePlanUseCase
import com.plateau.app.notification.RotationNotifier
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/** Verifica giornaliera della rotazione: crea al più una bozza e notifica solo quando la crea. */
@HiltWorker
class RotationWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val rotatePlan: RotatePlanUseCase,
    private val notifier: RotationNotifier
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        val result = rotatePlan.run()
        if (result is RotationResult.Created) notifier.notifyDraftReady(result.planId)
        Result.success()
    } catch (e: Exception) {
        if (runAttemptCount < MAX_ATTEMPTS - 1) Result.retry() else Result.failure()
    }

    companion object {
        const val MAX_ATTEMPTS = 3
    }
}

object RotationScheduler {
    const val UNIQUE_NAME = "plan-rotation-check"
    const val ON_OPEN_NAME = "plan-rotation-on-open"

    /** Job ogni 24 ore (KEEP: una sola pianificazione) e una verifica all'apertura per i produttori che limitano il background. */
    fun ensureScheduled(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.enqueueUniquePeriodicWork(
            UNIQUE_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RotationWorker>(24, TimeUnit.HOURS).build()
        )
        wm.enqueueUniqueWork(ON_OPEN_NAME, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<RotationWorker>().build())
    }
}
