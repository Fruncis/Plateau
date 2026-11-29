package com.plateau.app.data.repository

import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.dao.ExerciseDao
import com.plateau.app.data.local.dao.MuscleGroupDao
import com.plateau.app.data.local.seed.CatalogSeed
import kotlinx.coroutines.CoroutineScope
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SeedRepository @Inject constructor(
    private val database: PlateauDatabase
) {
    private val exerciseDao: ExerciseDao = database.exerciseDao()
    private val muscleGroupDao: MuscleGroupDao = database.muscleGroupDao()

    /** Carica muscoli ed esercizi del catalogo se il database è vuoto (anche se un avvio precedente si era fermato a metà). */
    suspend fun seedIfEmpty() {
        if (muscleGroupDao.getAllList().isEmpty()) muscleGroupDao.insertAll(CatalogSeed.muscleGroups)
        if (exerciseDao.count() == 0) {
            val known = CatalogSeed.muscleGroups.map { it.id }.toSet()
            // "none" o id sconosciuti come muscolo secondario violano la chiave esterna: diventano null
            exerciseDao.insertAll(CatalogSeed.exercises.map { e -> if (e.secondaryMuscleId in known) e else e.copy(secondaryMuscleId = null) })
        }
    }
}