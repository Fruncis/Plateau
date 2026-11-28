package com.plateau.app.data.repository

import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.dao.MuscleSets
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.entity.SetLog
import com.plateau.app.domain.model.DoubleProgressionSuggestion
import com.plateau.app.domain.model.E1RMDataPoint
import com.plateau.app.domain.model.E1RMTrend
import com.plateau.app.domain.model.PR
import com.plateau.app.domain.model.VolumeMetrics
import com.plateau.app.domain.model.WeeklyVolumePoint
import com.plateau.app.domain.service.ProgressionEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProgressRepository @Inject constructor(
    private val database: PlateauDatabase
) {
    private val setLogDao = database.setLogDao()
    private val exerciseDao = database.exerciseDao()
    private val muscleGroupDao = database.muscleGroupDao()

    /** Orologio per le finestre temporali; sostituibile nei test. */
    internal var clock: Clock = Clock.systemDefaultZone()

    /**
     * Trend e1RM degli ultimi [days] giorni: un punto per giorno (il miglior e1RM del giorno, fuso locale).
     * change30Days = e1RM attuale − primo punto della finestra. null senza log nella finestra.
     */
    fun getE1RMTrend(exerciseId: String, days: Int = 30): Flow<E1RMTrend?> {
        val since = clock.millis() - days * DAY_MS
        val zone = clock.zone
        return setLogDao.getByExerciseIdSince(exerciseId, since).map { logs ->
            if (logs.isEmpty()) return@map null
            val exercise = exerciseDao.getById(exerciseId) ?: return@map null
            val points = logs.groupBy { Instant.ofEpochMilli(it.completedAt).atZone(zone).toLocalDate() }
                .toSortedMap()
                .values
                .map { dayLogs ->
                    val best = dayLogs.maxWith(compareBy({ ProgressionEngine.e1rm(it.weight, it.reps) }, { it.completedAt }))
                    E1RMDataPoint(best.completedAt, ProgressionEngine.e1rm(best.weight, best.reps), best.weight, best.reps)
                }
            val current = points.last().e1rm
            E1RMTrend(
                exerciseId = exerciseId,
                exerciseName = exercise.name,
                currentE1RM = current,
                bestE1RM = points.maxOf { it.e1rm },
                change30Days = current - points.first().e1rm,
                dataPoints = points
            )
        }
    }

    /** Serie registrate da [startMillis] in poi (tutti gli esercizi). */
    fun getSetLogsSince(startMillis: Long): Flow<List<SetLog>> = setLogDao.getAllSince(startMillis)

    /**
     * Volume per gruppo (muscolo primario): per ciascuna delle ultime [weeks] settimane (da lunedì locale,
     * corrente inclusa, dalla più vecchia) carico (Σ peso × ripetizioni) e serie. Il target del carico è la
     * media delle settimane con dati; il target delle serie è [targetSets]. null se il gruppo non esiste.
     */
    fun getVolumeMetrics(
        muscleGroupId: String,
        weeks: Int = VOLUME_WEEKS,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
        targetSets: Int = DEFAULT_WEEKLY_SETS
    ): Flow<VolumeMetrics?> {
        val currentWeekStart = startOfWeekMillis(now, zone = zone)
        val firstWeekStart = startOfWeekMillis(now, weeksBack = weeks - 1, zone = zone)
        return setLogDao.getByPrimaryMuscleSince(muscleGroupId, firstWeekStart).map { logs ->
            val muscleName = muscleGroupDao.getById(muscleGroupId)?.name ?: return@map null
            val weekStarts = (weeks - 1 downTo 0).map { startOfWeekMillis(now, weeksBack = it, zone = zone) }
            val weeklyData = weekStarts.mapIndexed { i, start ->
                val end = weekStarts.getOrNull(i + 1) ?: Long.MAX_VALUE
                val inWeek = logs.filter { it.completedAt in start until end }
                WeeklyVolumePoint(start, ProgressionEngine.volumeLoad(inWeek), inWeek.size)
            }
            val withData = weeklyData.filter { it.volume > 0.0 }
            val current = weeklyData.firstOrNull { it.weekStart == currentWeekStart }
            VolumeMetrics(
                muscleGroupId = muscleGroupId,
                muscleGroupName = muscleName,
                weeklyVolume = current?.volume ?: 0.0,
                targetVolume = if (withData.isEmpty()) 0.0 else withData.map { it.volume }.average(),
                weeklyData = weeklyData,
                weeklySets = current?.sets ?: 0,
                targetSets = targetSets
            )
        }
    }

    /**
     * Record (miglioramenti stretti dell'e1RM, vedi [ProgressionEngine.prEvents]) dal più recente;
     * isNew = negli ultimi 7 giorni.
     */
    fun getRecentPRs(limit: Int = 10, now: Long = System.currentTimeMillis()): Flow<List<PR>> =
        combine(setLogDao.getAllSince(0L), exerciseDao.getAll()) { logs, exercises ->
            val names = exercises.associate { it.id to it.name }
            ProgressionEngine.prEvents(logs)
                .filter { it.exerciseId in names }
                .sortedByDescending { it.completedAt }
                .take(limit)
                .map { set ->
                    PR(
                        exerciseId = set.exerciseId,
                        exerciseName = names.getValue(set.exerciseId),
                        weight = set.weight,
                        reps = set.reps,
                        e1rm = ProgressionEngine.e1rm(set.weight, set.reps),
                        date = set.completedAt,
                        isNew = set.completedAt >= now - NEW_PR_WINDOW_MS
                    )
                }
        }

    /** Esercizi con almeno una serie registrata, dal più recente. */
    fun getLoggedExercises(): Flow<List<Exercise>> =
        combine(setLogDao.getAllSince(0L), exerciseDao.getAll()) { logs, exercises ->
            val byId = exercises.associateBy { it.id }
            logs.sortedByDescending { it.completedAt }.map { it.exerciseId }.distinct().mapNotNull { byId[it] }
        }

    /** Serie settimanali medie per muscolo primario sulle ultime 4 settimane (zone carenti). */
    suspend fun averageWeeklySetsByMuscle(weeks: Int = 4): Map<String, Int> =
        setLogDao.weeklySetsByMuscle(clock.millis() - weeks * 7 * DAY_MS)
            .associate { it.muscleId to Math.round(it.sets.toDouble() / weeks).toInt() }

    /** Serie per muscolo primario da [since] (per Scopri e zone carenti). */
    suspend fun weeklySetsByMuscle(since: Long): List<MuscleSets> = setLogDao.weeklySetsByMuscle(since)

    /**
     * Doppia progressione per gli esercizi della scheda ([targets], con il range della scheda): per ognuno la
     * sessione più recente e le precedenti vanno a [ProgressionEngine.doubleProgression].
     */
    fun getDoubleProgressionSuggestions(
        targets: List<ProgressionTarget>,
        @Suppress("UNUSED_PARAMETER") zone: ZoneId = ZoneId.systemDefault()
    ): Flow<List<DoubleProgressionSuggestion>> =
        setLogDao.getAllSince(0L).map { logs -> doubleProgressionSuggestions(targets, logs) }

    companion object {
        const val VOLUME_WEEKS = 8
        const val DEFAULT_WEEKLY_SETS = 10
        const val DAY_MS = 24L * 60 * 60 * 1000
        const val NEW_PR_WINDOW_MS = 7L * DAY_MS
    }
}

/** Esercizio della scheda attiva con il suo range: [sets] serie da [repsMin]-[repsMax] ripetizioni. */
data class ProgressionTarget(
    val exerciseId: String,
    val exerciseName: String,
    val sets: Int,
    val repsMin: Int,
    val repsMax: Int
)

internal fun doubleProgressionSuggestions(
    targets: List<ProgressionTarget>,
    logs: List<SetLog>
): List<DoubleProgressionSuggestion> {
    val byExercise = logs.groupBy { it.exerciseId }
    return targets.distinctBy { it.exerciseId }.mapNotNull { target ->
        val sessions = byExercise[target.exerciseId].orEmpty()
            .groupBy { it.sessionId }.values
            .map { sets -> sets.sortedBy { it.setIndex } }
            .sortedByDescending { sets -> sets.maxOf { it.completedAt } }
        val last = sessions.firstOrNull() ?: return@mapNotNull null
        ProgressionEngine.doubleProgression(
            target.exerciseId, target.exerciseName, target.repsMin, target.repsMax, last, sessions.drop(1)
        )
    }
}

/** Lunedì 00:00 (fuso [zone]) della settimana di [timeMillis], spostato indietro di [weeksBack] settimane. */
internal fun startOfWeekMillis(
    timeMillis: Long,
    weeksBack: Int = 0,
    zone: ZoneId = ZoneId.systemDefault()
): Long = Instant.ofEpochMilli(timeMillis).atZone(zone).toLocalDate()
    .with(DayOfWeek.MONDAY).minusWeeks(weeksBack.toLong())
    .atStartOfDay(zone).toInstant().toEpochMilli()
