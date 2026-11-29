package com.plateau.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.plateau.app.data.local.entity.SetLog
import kotlinx.coroutines.flow.Flow

data class MuscleSets(
    val muscleId: String,
    val sets: Int
)

data class LastSet(
    val weight: Double,
    val reps: Int
)

@Dao
interface SetLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<SetLog>)

    @Query("SELECT * FROM set_logs WHERE sessionId = :sessionId ORDER BY exerciseId, setIndex")
    fun getBySessionId(sessionId: String): Flow<List<SetLog>>

    @Query("SELECT * FROM set_logs WHERE exerciseId = :exerciseId ORDER BY completedAt DESC LIMIT :limit")
    fun getByExerciseId(exerciseId: String, limit: Int): Flow<List<SetLog>>

    @Query("SELECT * FROM set_logs WHERE exerciseId = :exerciseId ORDER BY completedAt DESC LIMIT :limit")
    suspend fun getByExerciseIdOnce(exerciseId: String, limit: Int): List<SetLog>

    @Query("SELECT * FROM set_logs WHERE exerciseId = :exerciseId AND completedAt >= :startDate ORDER BY completedAt DESC")
    fun getByExerciseIdSince(exerciseId: String, startDate: Long): Flow<List<SetLog>>

    @Query("SELECT * FROM set_logs WHERE completedAt >= :startDate ORDER BY completedAt DESC")
    fun getAllSince(startDate: Long): Flow<List<SetLog>>

    @Query("""
        SELECT s.* FROM set_logs s
        INNER JOIN exercises e ON e.id = s.exerciseId
        WHERE e.primaryMuscleId = :muscleId AND s.completedAt >= :startDate
        ORDER BY s.completedAt DESC
    """)
    fun getByPrimaryMuscleSince(muscleId: String, startDate: Long): Flow<List<SetLog>>

    @Query("SELECT * FROM set_logs WHERE sessionId = :sessionId AND exerciseId = :exerciseId ORDER BY setIndex")
    suspend fun getBySessionAndExercise(sessionId: String, exerciseId: String): List<SetLog>

    @Query("""
        SELECT e.primaryMuscleId AS muscleId, COUNT(*) AS sets FROM set_logs s
        INNER JOIN exercises e ON e.id = s.exerciseId
        WHERE s.completedAt >= :since
        GROUP BY e.primaryMuscleId
    """)
    suspend fun weeklySetsByMuscle(since: Long): List<MuscleSets>

    @Query("""
        SELECT e.primaryMuscleId AS muscleId, COUNT(*) AS sets FROM set_logs s
        INNER JOIN exercises e ON e.id = s.exerciseId
        WHERE s.completedAt >= :since
        GROUP BY e.primaryMuscleId
    """)
    fun observeSetsByMuscle(since: Long): Flow<List<MuscleSets>>

    @Query("SELECT MAX(weight) FROM set_logs WHERE exerciseId = :exerciseId")
    suspend fun getMaxWeight(exerciseId: String): Double?

    @Query("SELECT weight, reps FROM set_logs WHERE exerciseId = :exerciseId ORDER BY completedAt DESC LIMIT 1")
    suspend fun getLastSet(exerciseId: String): LastSet?
}