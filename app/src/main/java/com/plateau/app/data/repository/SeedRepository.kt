package com.plateau.app.data.repository

import androidx.room.withTransaction
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.seed.CatalogSeed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SeedRepository @Inject constructor(
    private val database: PlateauDatabase
) {
    private val _seeded = MutableStateFlow(false)

    /** True dopo il primo [seedIfEmpty] (riuscito o fallito): le schermate aperte a freddo possono attendere il catalogo. */
    val seeded: StateFlow<Boolean> = _seeded.asStateFlow()

    /**
     * Inserisce in una transazione i gruppi muscolari e gli esercizi del catalogo che mancano
     * (OnConflictStrategy.IGNORE): idempotente, recupera un primo avvio interrotto a metà e non
     * sovrascrive mai righe già presenti (esercizi dell'utente o modificati).
     */
    suspend fun seedIfEmpty() {
        try {
            database.withTransaction {
                database.muscleGroupDao().insertAllIgnore(CatalogSeed.muscleGroups)
                database.exerciseDao().insertAllIgnore(CatalogSeed.exercises)
            }
        } finally {
            _seeded.value = true
        }
    }
}
