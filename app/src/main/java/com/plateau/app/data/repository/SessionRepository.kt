package com.plateau.app.data.repository

import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.dao.LastSet
import com.plateau.app.data.local.entity.SetLog
import com.plateau.app.data.local.entity.WorkoutSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import com.plateau.app.domain.service.SessionSummary
import com.plateau.app.domain.service.WorkoutHistory
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionRepository @Inject constructor(
    private val database: PlateauDatabase
) {
    private val sessionDao = database.workoutSessionDao()
    private val setLogDao = database.setLogDao()

    /** Crea la sessione: [startedAt] è l'istante della prima serie (la sessione appartiene a quel giorno). */
    suspend fun startSession(planDayId: String?, startedAt: Long): WorkoutSession {
        val session = WorkoutSession(
            id = UUID.randomUUID().toString(),
            planDayId = planDayId,
            date = startedAt,
            durationSec = 0
        )
        sessionDao.insert(session)
        return session
    }

    suspend fun endSession(sessionId: String, durationSec: Int) =
        sessionDao.updateDuration(sessionId, durationSec.coerceAtLeast(0))

    fun observeSession(sessionId: String): Flow<WorkoutSession?> = sessionDao.observeById(sessionId)

    fun observeSessionsBetween(startMillis: Long, endMillis: Long): Flow<List<WorkoutSession>> =
        sessionDao.getByDateRange(startMillis, endMillis)

    /** Allenamenti svolti tra [startMillis] e [endMillis] con esercizi e serie (storico in Home). */
    fun observeHistory(startMillis: Long, endMillis: Long): Flow<List<SessionSummary>> = combine(
        sessionDao.getByDateRange(startMillis, endMillis),
        setLogDao.getAllSince(startMillis),
        database.exerciseDao().getAll()
    ) { sessions, logs, exercises ->
        val dayIds = sessions.mapNotNull { it.planDayId }.distinct()
        val labels = dayIds.mapNotNull { id -> database.planDayDao().getById(id)?.let { id to it.label } }.toMap()
        WorkoutHistory.summarize(sessions, logs, exercises.associate { it.id to it.name }, labels)
    }

    suspend fun logSet(setLog: SetLog) = setLogDao.insertAll(listOf(setLog))

    fun getSetsForSession(sessionId: String): Flow<List<SetLog>> = setLogDao.getBySessionId(sessionId)

    suspend fun getLastSetForExercise(exerciseId: String): LastSet? = setLogDao.getLastSet(exerciseId)

    /**
     * Serie dell'ultima sessione in cui l'esercizio è stato registrato, per setIndex; [excludeSessionId] (la seduta in
     * corso) non conta, così "Ultima volta" resta la volta precedente anche dopo un ripristino.
     */
    suspend fun getLastSessionSets(exerciseId: String, excludeSessionId: String? = null): List<SetLog> {
        val last = setLogDao.getByExerciseIdOnce(exerciseId, RECENT_LOGS).firstOrNull { it.sessionId != excludeSessionId } ?: return emptyList()
        return setLogDao.getBySessionAndExercise(last.sessionId, exerciseId)
    }

    private companion object {
        /** Basta a superare le serie della seduta in corso (anche con molte serie aggiunte). */
        const val RECENT_LOGS = 100
    }
}
