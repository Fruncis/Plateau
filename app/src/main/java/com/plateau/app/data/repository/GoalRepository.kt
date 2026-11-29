package com.plateau.app.data.repository

import androidx.room.withTransaction
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.entity.Goal
import com.plateau.app.domain.model.GoalType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Obiettivo corrente con storico: al più una riga aperta (toDate == null); lo storico non si cancella mai. */
@Singleton
class GoalRepository @Inject constructor(private val database: PlateauDatabase) {
    private val goalDao = database.goalDao()
    private val mutex = Mutex()

    fun observeCurrent(): Flow<GoalType> = goalDao.getCurrentGoal().map { GoalType.from(it?.type) }.distinctUntilChanged()

    suspend fun currentOnce(): GoalType = GoalType.from(goalDao.getOpenOnce().firstOrNull()?.type)

    suspend fun set(type: GoalType, now: Long = System.currentTimeMillis()) = mutex.withLock {
        database.withTransaction {
            val open = goalDao.getOpenOnce()
            if (open.size == 1 && open.single().type == type.name) return@withTransaction
            open.forEach { goalDao.update(it.copy(toDate = now)) }
            goalDao.insert(Goal(UUID.randomUUID().toString(), type.name, now, null))
        }
    }

    suspend fun history(): List<Goal> = goalDao.getAllOnce()
}
