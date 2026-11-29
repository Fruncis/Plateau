package com.plateau.app.data.repository

import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.dao.ExerciseDao
import com.plateau.app.data.local.dao.MuscleGroupDao
import com.plateau.app.data.local.dao.SetLogDao
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.entity.MuscleGroup
import com.plateau.app.data.local.entity.SetLog
import com.plateau.app.domain.model.ExerciseDetail
import com.plateau.app.domain.model.SetLogSummary
import com.plateau.app.domain.service.ProgressionEngine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import com.plateau.app.domain.model.CustomExerciseDraft
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExerciseRepository @Inject constructor(
    private val database: PlateauDatabase
) {
    private val exerciseDao: ExerciseDao = database.exerciseDao()
    private val muscleGroupDao: MuscleGroupDao = database.muscleGroupDao()
    private val setLogDao: SetLogDao = database.setLogDao()

    fun getAllExercises(): Flow<List<Exercise>> = exerciseDao.getAll()

    fun getMuscleGroups() = muscleGroupDao.getAll()

    suspend fun getMuscleGroupName(muscleId: String): String? = muscleGroupDao.getById(muscleId)?.name

    fun getExercisesByMuscle(muscleId: String): Flow<List<Exercise>> = exerciseDao.getByMuscle(muscleId)

    fun getExercisesByDifficultyAndEquipment(maxDifficulty: Int, equipment: List<String>): Flow<List<Exercise>> =
        exerciseDao.getByDifficultyAndEquipment(maxDifficulty, equipment)

    fun searchExercises(query: String): Flow<List<Exercise>> = exerciseDao.search("%$query%")

    fun getFilteredExercises(
        muscleId: String?,
        equipment: String?,
        difficulty: Int?,
        movementPattern: String?,
        searchQuery: String?
    ): Flow<List<Exercise>> = exerciseDao.getFiltered(
        muscleId, equipment, difficulty, movementPattern, searchQuery
    )

    fun getMuscleGroupNames(): Flow<Map<String, String>> = muscleGroupDao.getAll().map { list -> list.associate { it.id to it.name } }

    /** Dettaglio reattivo: null se l'esercizio (o il suo gruppo primario) non esiste. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun getExerciseDetail(exerciseId: String): Flow<ExerciseDetail?> =
        combine(
            exerciseDao.observeById(exerciseId),
            muscleGroupDao.getAll(),
            setLogDao.getByExerciseId(exerciseId, 1)
        ) { exercise, muscles, lastLogs ->
            exercise ?: return@combine null
            val byId = muscles.associateBy { it.id }
            val primary = byId[exercise.primaryMuscleId] ?: return@combine null
            val last = lastLogs.firstOrNull()?.let { SetLogSummary(it.weight, it.reps, it.completedAt) }
            ExerciseDetail(
                exercise = exercise,
                primaryMuscle = primary,
                secondaryMuscle = exercise.secondaryMuscleId?.let { byId[it] },
                lastSet = last,
                e1rm = last?.let { ProgressionEngine.e1rm(it.weight, it.reps) },
                volumeTrend = null
            )
        }

    suspend fun getAllOnce(): List<Exercise> = exerciseDao.getAllOnce()

    /**
     * Crea un esercizio dell'utente da una riga importata non riconosciuta: source "imported", alias = nome
     * originale, difficoltà 2, isolamento, pattern derivato dal gruppo muscolare.
     */
    suspend fun createCustomExercise(draft: CustomExerciseDraft): Exercise {
        val name = draft.name.trim().take(120)
        require(name.isNotEmpty()) { "Nome vuoto" }
        val exercise = Exercise(
            id = "user_" + UUID.randomUUID().toString(),
            name = name,
            aliases = Json.encodeToString(ListSerializer(String.serializer()), listOf(name)),
            primaryMuscleId = draft.primaryMuscleId,
            secondaryMuscleId = null,
            movementPattern = patternFor(draft.primaryMuscleId),
            equipment = draft.equipment,
            difficulty = 2,
            isCompound = false,
            instructions = "",
            source = "imported"
        )
        exerciseDao.insertAll(listOf(exercise))
        return exercise
    }

    fun getCompoundExercises(): Flow<List<Exercise>> = exerciseDao.getCompoundExercises()

    suspend fun insertExercise(exercise: Exercise) = exerciseDao.insertAll(listOf(exercise))

    suspend fun insertExercises(exercises: List<Exercise>) = exerciseDao.insertAll(exercises)

    suspend fun insertMuscleGroups(groups: List<MuscleGroup>) = muscleGroupDao.insertAll(groups)

    companion object {
        fun patternFor(muscleId: String): String = when (muscleId) {
            "chest", "shoulders", "triceps" -> "push"
            "back", "biceps", "rear_delts", "traps", "forearms" -> "pull"
            "lower_back", "hamstrings", "glutes" -> "hinge"
            "quads", "calves" -> "squat"
            "abs" -> "core"
            else -> "core"
        }

    }
}