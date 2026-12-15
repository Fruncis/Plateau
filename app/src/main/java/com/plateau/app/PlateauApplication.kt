package com.plateau.app

import android.app.Application
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.plateau.app.data.repository.SeedRepository
import com.plateau.app.data.repository.ImportDraftStore
import dagger.hilt.android.HiltAndroidApp
import com.plateau.app.di.ApplicationScope
import com.plateau.app.data.repository.BodyPhotoRepository
import com.plateau.app.work.ReminderSync
import com.plateau.app.domain.usecase.SessionEngine
import com.plateau.app.notification.WorkoutSessionController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class PlateauApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()


    @Inject lateinit var seedRepository: SeedRepository
    @Inject lateinit var importDraftStore: ImportDraftStore
    @Inject lateinit var reminderSync: ReminderSync
    @Inject lateinit var sessionEngine: SessionEngine
    @Inject lateinit var workoutController: WorkoutSessionController
    @Inject lateinit var bodyPhotoRepository: BodyPhotoRepository

    private companion object {
        const val TAG = "PlateauApplication"
    }

    @Inject @ApplicationScope lateinit var applicationScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        reminderSync.start(applicationScope)
        workoutController.start(applicationScope)
        // la seduta aperta (se c'è) torna disponibile subito, anche dopo che Android ha chiuso l'app
        applicationScope.launch { try { sessionEngine.restore() } catch (e: Exception) { Log.e(TAG, "Session restore failed", e) } }
        // dopo un aggiornamento dell'analisi le foto già salvate si rianalizzano in sottofondo
        applicationScope.launch { bodyPhotoRepository.reanalyzeOutdated() }
        applicationScope.launch {
            try {
                importDraftStore.purgeOlderThan(ImportDraftStore.MAX_AGE_MS)
            } catch (e: Exception) {
                Log.e(TAG, "Import cache purge failed", e)
            }
            try {
                seedRepository.seedIfEmpty()
            } catch (e: Exception) {
                Log.e(TAG, "Catalog seed failed", e)
            }
        }
    }
}
