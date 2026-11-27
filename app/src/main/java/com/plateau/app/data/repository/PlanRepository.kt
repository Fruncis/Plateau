package com.plateau.app.data.repository

import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.entity.Plan
import com.plateau.app.data.local.entity.PlanDay
import com.plateau.app.data.local.entity.PlanExercise
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.domain.service.PlanDetailAssembler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlanRepository @Inject constructor(
    private val database: PlateauDatabase
) {
    private val planDao = database.planDao()
    private val planDayDao = database.planDayDao()
    private val planExerciseDao = database.planExerciseDao()
    private val exerciseDao = database.exerciseDao()
    private val setLogDao = database.setLogDao()

    /** Clock usato per finestre temporali e date di attivazione; sostituibile nei test. */
    internal var clock: Clock = Clock.systemDefaultZone()

    /**
     * Scheda attiva con giorni, esercizi e ultime serie: si riemette quando cambia il piano, i suoi giorni,
     * i suoi esercizi, il catalogo o i log degli ultimi [RECENT_LOG_DAYS] giorni.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun getActivePlanDetail(): Flow<PlanDetail?> = planDao.getActivePlan()
        .flatMapLatest { plan -> if (plan == null) flowOf(null) else observeDetail(plan) }
        .distinctUntilChanged()

    /** Dettaglio di una scheda qualsiasi (attiva, bozza o archiviata). */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePlanDetail(planId: String): Flow<PlanDetail?> = planDao.observeById(planId)
        .flatMapLatest { plan -> if (plan == null) flowOf(null) else observeDetail(plan) }
        .distinctUntilChanged()

    private fun observeDetail(plan: Plan): Flow<PlanDetail> {
        val since = clock.millis() - RECENT_LOG_DAYS * DAY_MS
        return combine(
            planDayDao.getByPlanId(plan.id),
            planExerciseDao.getByPlanId(plan.id),
            exerciseDao.getAll().map { list -> list.associateBy { it.id } },
            setLogDao.getAllSince(since)
        ) { days, planExercises, exercises, logs ->
            PlanDetailAssembler.assemble(plan, days, planExercises, exercises, logs)
        }
    }

    suspend fun insertPlan(plan: Plan) = planDao.insert(plan)

    suspend fun insertPlanDays(days: List<PlanDay>) = planDayDao.insertAll(days)

    suspend fun insertPlanExercises(exercises: List<PlanExercise>) = planExerciseDao.insertAll(exercises)

    suspend fun updatePlan(plan: Plan) = planDao.update(plan)

    fun getAllPlans(): Flow<List<Plan>> = planDao.getAll()

    suspend fun getPlanById(id: String): Plan? = planDao.getById(id)

    companion object {
        const val RECENT_LOG_DAYS = 28L
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
