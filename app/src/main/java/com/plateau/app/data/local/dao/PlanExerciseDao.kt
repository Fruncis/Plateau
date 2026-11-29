package com.plateau.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.plateau.app.data.local.entity.PlanExercise
import kotlinx.coroutines.flow.Flow

@Dao
interface PlanExerciseDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(exercises: List<PlanExercise>)

    @Query("SELECT * FROM plan_exercises WHERE planDayId = :planDayId ORDER BY \"order\"")
    fun getByPlanDayId(planDayId: String): Flow<List<PlanExercise>>

    @Query("""
        SELECT pe.* FROM plan_exercises pe
        INNER JOIN plan_days d ON d.id = pe.planDayId
        WHERE d.planId = :planId
        ORDER BY d."order", pe."order"
    """)
    fun getByPlanId(planId: String): Flow<List<PlanExercise>>

    @Query("""
        SELECT pe.* FROM plan_exercises pe
        INNER JOIN plan_days d ON d.id = pe.planDayId
        WHERE d.planId = :planId
        ORDER BY d."order", pe."order"
    """)
    suspend fun getByPlanIdOnce(planId: String): List<PlanExercise>

    @Query("SELECT * FROM plan_exercises WHERE planDayId = :planDayId ORDER BY \"order\"")
    suspend fun getByPlanDayIdOnce(planDayId: String): List<PlanExercise>

    @Query("SELECT * FROM plan_exercises WHERE id = :id")
    suspend fun getById(id: String): PlanExercise?

    @Query("DELETE FROM plan_exercises WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE plan_exercises SET \"order\" = :order WHERE id = :id")
    suspend fun updateOrder(id: String, order: Int)

    @Query("UPDATE plan_exercises SET sets = :sets, repsMin = :repsMin, repsMax = :repsMax, restSec = :restSec WHERE id = :id")
    suspend fun updatePrescription(id: String, sets: Int, repsMin: Int, repsMax: Int, restSec: Int)

    @Query("UPDATE plan_exercises SET targetWeight = :targetWeight WHERE id = :id")
    suspend fun updateTargetWeight(id: String, targetWeight: Double?)

    @Query("DELETE FROM plan_exercises WHERE planDayId = :planDayId")
    suspend fun deleteByPlanDayId(planDayId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(exercise: PlanExercise)

    @Query("SELECT COUNT(*) FROM plan_exercises WHERE planDayId = :planDayId")
    suspend fun countByPlanDayId(planDayId: String): Int
}
