package com.plateau.app

import android.app.Application
import android.util.Log
import com.plateau.app.data.repository.SeedRepository
import dagger.hilt.android.HiltAndroidApp
import com.plateau.app.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class PlateauApplication : Application() {

    @Inject lateinit var seedRepository: SeedRepository

    private companion object {
        const val TAG = "PlateauApplication"
    }

    @Inject @ApplicationScope lateinit var applicationScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch {
            try {
                seedRepository.seedIfEmpty()
            } catch (e: Exception) {
                Log.e(TAG, "Catalog seed failed", e)
            }
        }
    }
}
