package com.plateau.app

import android.app.Application
import android.util.Log
import com.plateau.app.data.repository.SeedRepository
import com.plateau.app.data.repository.ImportDraftStore
import dagger.hilt.android.HiltAndroidApp
import com.plateau.app.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class PlateauApplication : Application() {

    @Inject lateinit var seedRepository: SeedRepository
    @Inject lateinit var importDraftStore: ImportDraftStore

    private companion object {
        const val TAG = "PlateauApplication"
    }

    @Inject @ApplicationScope lateinit var applicationScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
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
