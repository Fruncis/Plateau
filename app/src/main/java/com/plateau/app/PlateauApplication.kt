package com.plateau.app

import android.app.Application
import android.util.Log
import com.plateau.app.data.repository.SeedRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class PlateauApplication : Application() {
    @Inject lateinit var seedRepository: SeedRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Carica muscoli ed esercizi del catalogo al primo avvio
        appScope.launch {
            runCatching { seedRepository.seedIfEmpty() }
                .onFailure { Log.e("Plateau", "Caricamento del catalogo non riuscito", it) }
        }
    }
}
