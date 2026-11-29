package com.plateau.app.data.repository

import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.dao.PlanDao
import com.plateau.app.data.local.dao.PlanDayDao
import com.plateau.app.data.local.dao.PlanExerciseDao
import com.plateau.app.data.local.dao.ExerciseDao
import com.plateau.app.data.local.dao.SetLogDao
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.entity.Plan
import com.plateau.app.data.local.entity.PlanDay
import com.plateau.app.data.local.entity.PlanExercise
import com.plateau.app.data.local.entity.SetLog
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.domain.model.PlanExerciseWithDetails
import com.plateau.app.domain.model.SetLogSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import androidx.room.withTransaction
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlanRepository @Inject constructor(
    private val database: PlateauDatabase
) {
    private val planDao: PlanDao = database.planDao()
    private val planDayDao: PlanDayDao = database.planDayDao()
    private val planExerciseDao: PlanExerciseDao = database.planExerciseDao()
    private val exerciseDao: ExerciseDao = database.exerciseDao()
    private val setLogDao: SetLogDao = database.setLogDao()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getActivePlanDetail(): Flow<PlanDetail?> = planDao.getActivePlan().flatMapLatest { plan ->
        if (plan == null) flowOf(null) else planDetailFlow(plan)
    }.distinctUntilChanged()

    /** Scheda con giorni, esercizi e ultime serie: si aggiorna quando cambia una qualsiasi delle tabelle. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun planDetailFlow(plan: Plan): Flow<PlanDetail> = planDayDao.getByPlanId(plan.id).flatMapLatest { planDays ->
        if (planDays.isEmpty()) return@flatMapLatest flowOf(PlanDetail(plan, emptyList()))
        combine(planDays.map { day -> dayFlow(day) }) { days -> PlanDetail(plan, days.toList()) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun dayFlow(day: PlanDay): Flow<PlanDayWithExercises> = planExerciseDao.getByPlanDayId(day.id).flatMapLatest { planExercises ->
        if (planExercises.isEmpty()) return@flatMapLatest flowOf(PlanDayWithExercises(day, emptyList()))
        combine(planExercises.map { pe ->
            setLogDao.getByExerciseId(pe.exerciseId, 3).map { logs ->
                val exercise = exerciseDao.getById(pe.exerciseId) ?: return@map null
                PlanExerciseWithDetails(pe, exercise, logs.map { SetLogSummary(it.weight, it.reps, it.completedAt) })
            }
        }) { list -> PlanDayWithExercises(day, list.filterNotNull()) }
    }

    suspend fun insertPlan(plan: Plan) = planDao.insert(plan)

    suspend fun insertPlanDays(days: List<PlanDay>) = planDayDao.insertAll(days)

    suspend fun insertPlanExercises(exercises: List<PlanExercise>) = planExerciseDao.insertAll(exercises)

    suspend fun updatePlan(plan: Plan) = planDao.update(plan)

    fun getAllPlans(): Flow<List<Plan>> = planDao.getAll()

    suspend fun getPlanById(id: String): Plan? = planDao.getById(id)

    // --- Lettura per id e archivio -------------------------------------------------------------

    /** Scheda completa per id (attiva, bozza o archiviata). */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePlanDetail(planId: String): Flow<PlanDetail?> = planDao.observeById(planId).flatMapLatest { plan ->
        if (plan == null) flowOf(null) else planDetailFlow(plan)
    }.distinctUntilChanged()

    /** Schede archiviate, dalla più recente, con giorni ed esercizi. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeArchivedPlans(): Flow<List<PlanDetail>> = planDao.getByStatus(STATUS_ARCHIVED).flatMapLatest { plans ->
        if (plans.isEmpty()) flowOf(emptyList()) else combine(plans.map { planDetailFlow(it) }) { it.toList() }
    }

    // --- Scrittura ------------------------------------------------------------------------------

    /**
     * Crea una scheda con i giorni indicati (etichetta + giorno ISO, 1 = lunedì).
     * Se [activate] la scheda diventa attiva e quella attiva finisce in archivio. Ritorna l'id.
     */
    suspend fun createPlan(name: String, goal: String, days: List<Pair<String, Int?>>, activate: Boolean): String {
        val now = System.currentTimeMillis()
        val planId = UUID.randomUUID().toString()
        database.withTransaction {
            if (activate) planDao.archiveActive(now)
            planDao.insert(
                Plan(
                    id = planId, name = name.trim().ifBlank { "Nuova scheda" }, level = 2, goal = goal, startDate = now,
                    status = if (activate) STATUS_ACTIVE else STATUS_DRAFT, origin = "manual", parentPlanId = null,
                    createdAt = now, updatedAt = now,
                ),
            )
            planDayDao.insertAll(days.mapIndexed { i, (label, weekday) -> PlanDay(UUID.randomUUID().toString(), planId, weekday, label, i) })
        }
        return planId
    }

    /** Rende attiva una scheda: quella attiva prima va in archivio. */
    suspend fun activatePlan(planId: String) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            planDao.archiveActive(now)
            planDao.setStatus(planId, STATUS_ACTIVE, now)
        }
    }

    suspend fun archivePlan(planId: String) = planDao.setStatus(planId, STATUS_ARCHIVED, System.currentTimeMillis())

    suspend fun renamePlan(planId: String, name: String) = planDao.rename(planId, name.trim(), System.currentTimeMillis())

    suspend fun addDay(planId: String, label: String, weekday: Int?) {
        val order = planDayDao.countByPlanId(planId)
        planDayDao.insert(PlanDay(UUID.randomUUID().toString(), planId, weekday, label, order))
    }

    suspend fun updateDay(day: PlanDay) = planDayDao.insert(day)

    /** Rimuove il giorno e (per cascata) i suoi esercizi. */
    suspend fun deleteDay(dayId: String) = planDayDao.deleteById(dayId)

    suspend fun addExerciseToDay(dayId: String, exerciseId: String, sets: Int, repsMin: Int, repsMax: Int, targetWeight: Double? = null, restSec: Int = 90) {
        val order = planExerciseDao.countByPlanDayId(dayId)
        planExerciseDao.insert(
            PlanExercise(UUID.randomUUID().toString(), dayId, exerciseId, order, sets, repsMin, repsMax, targetWeight, restSec, null),
        )
    }

    suspend fun updatePlanExercise(exercise: PlanExercise) = planExerciseDao.insert(exercise)

    suspend fun removePlanExercise(id: String) = planExerciseDao.deleteById(id)

    companion object {
        const val STATUS_ACTIVE = "active"
        const val STATUS_DRAFT = "draft"
        const val STATUS_ARCHIVED = "archived"
    }
}
