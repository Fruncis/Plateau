package com.plateau.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.plateau.app.data.local.entity.Plan
import kotlinx.coroutines.flow.Flow

@Dao
interface PlanDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(plan: Plan)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(plans: List<Plan>)

    @Update
    suspend fun update(plan: Plan)

    @Query("SELECT * FROM plans WHERE status = 'active' ORDER BY startDate DESC LIMIT 1")
    fun getActivePlan(): Flow<Plan?>

    @Query("SELECT * FROM plans WHERE status = :status ORDER BY startDate DESC")
    fun getByStatus(status: String): Flow<List<Plan>>

    @Query("SELECT * FROM plans WHERE id = :id")
    fun observeById(id: String): Flow<Plan?>

    @Query("SELECT * FROM plans WHERE status = 'active' ORDER BY startDate DESC LIMIT 1")
    suspend fun getActiveOnce(): Plan?

    @Query("SELECT * FROM plans WHERE status = :status ORDER BY startDate DESC")
    suspend fun getByStatusOnce(status: String): List<Plan>

    @Query("UPDATE plans SET status = :status, updatedAt = :now WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, now: Long)

    @Query("SELECT * FROM plans WHERE id = :id")
    suspend fun getById(id: String): Plan?

    @Query("UPDATE plans SET status = 'archived', updatedAt = :now WHERE status = 'active'")
    suspend fun archiveActive(now: Long)

    @Query("UPDATE plans SET status = :status, updatedAt = :now WHERE id = :id")
    suspend fun setStatus(id: String, status: String, now: Long)

    @Query("UPDATE plans SET name = :name, updatedAt = :now WHERE id = :id")
    suspend fun rename(id: String, name: String, now: Long)

    @Query("SELECT * FROM plans ORDER BY startDate DESC")
    fun getAll(): Flow<List<Plan>>

    @Query("DELETE FROM plans WHERE id = :id")
    suspend fun delete(id: String)
}