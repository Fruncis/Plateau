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
import androidx.room.withTransaction
import com.plateau.app.domain.model.ManualPlanDraft
import com.plateau.app.domain.model.ManualDayDraft
import com.plateau.app.domain.model.ManualItemDraft
import com.plateau.app.domain.model.GeneratedPlan
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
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

    /**
     * Crea una scheda (piano, giorni e esercizi in ordine) in una transazione e ne restituisce l'id.
     * Con [activate] la scheda attiva precedente passa ad "archived" e la nuova diventa "active",
     * altrimenti nasce come "draft" (bozza) se [origin] lo richiede o "archived" per le schede manuali.
     */
    suspend fun createManualPlan(
        draft: ManualPlanDraft,
        activate: Boolean,
        origin: String = ORIGIN_MANUAL,
        parentPlanId: String? = null,
        statusIfInactive: String = STATUS_ARCHIVED
    ): String {
        val now = clock.millis()
        val planId = UUID.randomUUID().toString()
        database.withTransaction {
            planDao.insert(
                Plan(
                    id = planId,
                    name = draft.name.trim(),
                    level = draft.level,
                    goal = draft.goal,
                    startDate = if (activate) startOfToday() else now,
                    status = statusIfInactive,
                    origin = origin,
                    parentPlanId = parentPlanId,
                    createdAt = now,
                    updatedAt = now
                )
            )
            val days = draft.days.mapIndexed { index, day ->
                PlanDay(UUID.randomUUID().toString(), planId, day.weekday, day.label.trim().ifEmpty { "Giorno ${index + 1}" }, index)
            }
            planDayDao.insertAll(days)
            planExerciseDao.insertAll(
                draft.days.zip(days).flatMap { (dayDraft, day) ->
                    dayDraft.items.mapIndexed { order, item ->
                        PlanExercise(
                            id = UUID.randomUUID().toString(),
                            planDayId = day.id,
                            exerciseId = item.exerciseId,
                            order = order,
                            sets = item.sets,
                            repsMin = item.repsMin,
                            repsMax = item.repsMax,
                            targetWeight = item.targetWeight,
                            restSec = item.restSec,
                            notes = item.notes
                        )
                    }
                }
            )
            if (activate) activateInTransaction(planId)
        }
        return planId
    }

    /** Salva una scheda generata: "active" (archiviando la precedente) o bozza "draft"; origin "generated". */
    suspend fun saveGenerated(plan: GeneratedPlan, activate: Boolean): String = createManualPlan(
        ManualPlanDraft(
            name = plan.name,
            level = plan.level,
            goal = plan.goal.name,
            days = plan.days.map { d ->
                ManualDayDraft(d.weekday, d.label, d.items.map { ManualItemDraft(it.exerciseId, it.sets, it.repsMin, it.repsMax, it.restSec) })
            }
        ),
        activate = activate,
        origin = ORIGIN_GENERATED,
        statusIfInactive = STATUS_DRAFT
    )

    /** Rende attiva [planId] (startDate = inizio di oggi); la scheda attiva precedente passa ad "archived". */
    suspend fun activate(planId: String) {
        database.withTransaction { activateInTransaction(planId) }
    }

    /** Attiva una bozza (la scheda attiva diventa archiviata). */
    suspend fun activateDraft(planId: String) {
        val plan = planDao.getById(planId) ?: return
        if (plan.status != STATUS_DRAFT) return
        activate(planId)
    }

    /** Elimina una bozza; schede attive o archiviate non vengono toccate. */
    suspend fun discardDraft(planId: String): Boolean = database.withTransaction {
        val plan = planDao.getById(planId) ?: return@withTransaction false
        if (plan.status != STATUS_DRAFT) return@withTransaction false
        planDao.delete(planId)
        true
    }

    private suspend fun activateInTransaction(planId: String) {
        val now = clock.millis()
        planDao.getByStatusOnce(STATUS_ACTIVE).filter { it.id != planId }
            .forEach { planDao.updateStatus(it.id, STATUS_ARCHIVED, now) }
        val plan = planDao.getById(planId) ?: return
        planDao.update(plan.copy(status = STATUS_ACTIVE, startDate = startOfToday(), updatedAt = now))
    }

    private fun startOfToday(): Long = LocalDate.now(clock).atStartOfDay(clock.zone).toInstant().toEpochMilli()

    suspend fun getActiveOnce(): Plan? = planDao.getActiveOnce()

    suspend fun getDraftsOnce(): List<Plan> = planDao.getByStatusOnce(STATUS_DRAFT)

    suspend fun getDetailOnce(planId: String): PlanDetail? {
        val plan = planDao.getById(planId) ?: return null
        return PlanDetailAssembler.assemble(
            plan,
            planDayDao.getByPlanIdOnce(planId),
            planExerciseDao.getByPlanIdOnce(planId),
            exerciseDao.getAllOnce().associateBy { it.id },
            emptyList()
        )
    }

    /** Aggiunge un esercizio in fondo al giorno e ne restituisce l'id. */
    suspend fun addExercise(planDayId: String, exerciseId: String, sets: Int, repsMin: Int, repsMax: Int, restSec: Int): String {
        val id = UUID.randomUUID().toString()
        database.withTransaction {
            val order = planExerciseDao.getByPlanDayIdOnce(planDayId).maxOfOrNull { it.order + 1 } ?: 0
            planExerciseDao.insertAll(listOf(PlanExercise(id, planDayId, exerciseId, order, sets, repsMin, repsMax, null, restSec, null)))
            touchPlanOfDay(planDayId)
        }
        return id
    }

    /** Rimuove un esercizio e rinumera gli altri del giorno (ordine contiguo da 0). */
    suspend fun removeExercise(planExerciseId: String) {
        database.withTransaction {
            val pe = planExerciseDao.getById(planExerciseId) ?: return@withTransaction
            planExerciseDao.deleteById(planExerciseId)
            planExerciseDao.getByPlanDayIdOnce(pe.planDayId).forEachIndexed { index, other ->
                if (other.order != index) planExerciseDao.updateOrder(other.id, index)
            }
            touchPlanOfDay(pe.planDayId)
        }
    }

    suspend fun updatePrescription(planExerciseId: String, sets: Int, repsMin: Int, repsMax: Int, restSec: Int) {
        require(sets >= 1 && repsMin >= 1 && repsMin <= repsMax && restSec >= 0) { "Prescrizione non valida" }
        planExerciseDao.updatePrescription(planExerciseId, sets, repsMin, repsMax, restSec)
    }

    /** Modifica rapida dalla schermata Schede: serie, ripetizioni, recupero e carico obiettivo in un colpo. */
    suspend fun updateExercise(planExerciseId: String, sets: Int, repsMin: Int, repsMax: Int, restSec: Int, targetWeight: Double?) {
        require(targetWeight == null || targetWeight in 0.0..1000.0) { "Carico non valido" }
        database.withTransaction {
            updatePrescription(planExerciseId, sets, repsMin, repsMax, restSec)
            planExerciseDao.updateTargetWeight(planExerciseId, targetWeight)
            planExerciseDao.getById(planExerciseId)?.let { touchPlanOfDay(it.planDayId) }
        }
    }

    /** Elimina una scheda non attiva (giorni ed esercizi in cascata); false se è la scheda attiva o non esiste. */
    suspend fun deletePlan(planId: String): Boolean = database.withTransaction {
        val plan = planDao.getById(planId) ?: return@withTransaction false
        if (plan.status == STATUS_ACTIVE) return@withTransaction false
        planDao.delete(planId)
        true
    }

    private suspend fun touchPlanOfDay(planDayId: String) {
        val day = planDayDao.getById(planDayId) ?: return
        val plan = planDao.getById(day.planId) ?: return
        planDao.update(plan.copy(updatedAt = clock.millis()))
    }

    fun observePlansByStatus(status: String): Flow<List<Plan>> = planDao.getByStatus(status)

    suspend fun insertPlan(plan: Plan) = planDao.insert(plan)

    suspend fun insertPlanDays(days: List<PlanDay>) = planDayDao.insertAll(days)

    suspend fun insertPlanExercises(exercises: List<PlanExercise>) = planExerciseDao.insertAll(exercises)

    suspend fun updatePlan(plan: Plan) = planDao.update(plan)

    fun getAllPlans(): Flow<List<Plan>> = planDao.getAll()

    suspend fun getPlanById(id: String): Plan? = planDao.getById(id)

    // --- Archivio e modifica di una scheda esistente (schermate Schede, Dettaglio e Modifica scheda) ---

    /** Schede archiviate, dalla più recente, con giorni ed esercizi. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeArchivedPlans(): Flow<List<PlanDetail>> = planDao.getByStatus(STATUS_ARCHIVED).flatMapLatest { plans ->
        if (plans.isEmpty()) flowOf(emptyList()) else combine(plans.map { observeDetail(it) }) { it.toList() }
    }

    /**
     * Crea una scheda vuota con i giorni indicati (etichetta + giorno ISO, 1 = lunedì); gli esercizi si aggiungono dopo.
     * Se [activate] la scheda diventa attiva e quella attiva finisce in archivio. Ritorna l'id.
     */
    suspend fun createPlan(name: String, goal: String, days: List<Pair<String, Int?>>, activate: Boolean): String {
        val now = clock.millis()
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

    /** Rende attiva una scheda qualsiasi: equivale ad [activate]. */
    suspend fun activatePlan(planId: String) = activate(planId)

    suspend fun archivePlan(planId: String) = planDao.setStatus(planId, STATUS_ARCHIVED, clock.millis())

    suspend fun renamePlan(planId: String, name: String) = planDao.rename(planId, name.trim(), clock.millis())

    suspend fun addDay(planId: String, label: String, weekday: Int?) {
        val order = planDayDao.countByPlanId(planId)
        planDayDao.insert(PlanDay(UUID.randomUUID().toString(), planId, weekday, label, order))
    }

    suspend fun updateDay(day: PlanDay) = planDayDao.insert(day)

    /** Rimuove il giorno e i suoi esercizi. */
    suspend fun deleteDay(dayId: String) = database.withTransaction {
        planExerciseDao.deleteByPlanDayId(dayId)
        planDayDao.deleteById(dayId)
    }

    suspend fun addExerciseToDay(dayId: String, exerciseId: String, sets: Int, repsMin: Int, repsMax: Int, targetWeight: Double? = null, restSec: Int = 90) {
        val id = addExercise(dayId, exerciseId, sets, repsMin, repsMax, restSec)
        if (targetWeight != null) planExerciseDao.updateTargetWeight(id, targetWeight)
    }

    suspend fun updatePlanExercise(exercise: PlanExercise) = planExerciseDao.insert(exercise)

    suspend fun removePlanExercise(id: String) = removeExercise(id)

    companion object {
        const val STATUS_ACTIVE = "active"
        const val STATUS_DRAFT = "draft"
        const val STATUS_ARCHIVED = "archived"
        const val ORIGIN_MANUAL = "manual"
        const val ORIGIN_IMPORTED = "imported"
        const val ORIGIN_GENERATED = "generated"
        const val ORIGIN_ROTATED = "rotated"
        const val RECENT_LOG_DAYS = 28L
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
