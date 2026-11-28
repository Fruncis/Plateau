package com.plateau.app.domain.usecase

import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.seed.CatalogSeed
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.RotationSettingsRepository
import com.plateau.app.data.repository.UserProfileRepository
import com.plateau.app.domain.model.ManualDayDraft
import com.plateau.app.domain.model.ManualItemDraft
import com.plateau.app.domain.model.ManualPlanDraft
import com.plateau.app.domain.model.RotationResult
import com.plateau.app.domain.service.ExerciseSubstitutor
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/**
 * Ogni 8 settimane (56 giorni di calendario dall'attivazione, fuso locale) propone una bozza con esercizi
 * simili sugli stessi gruppi: stesse serie, range e recuperi; nessun carico inventato per i sostituti.
 * Idempotente: con una bozza già in attesa non ne crea un'altra.
 */
class RotatePlanUseCase @Inject constructor(
    private val planRepository: PlanRepository,
    private val exerciseRepository: ExerciseRepository,
    private val profileRepository: UserProfileRepository,
    private val settingsRepository: RotationSettingsRepository,
    private val database: PlateauDatabase,
    private val clock: Clock
) {
    /** Verifica con la data di oggi (usata dal worker). */
    suspend fun run(): RotationResult = invoke(LocalDate.now(clock))

    suspend operator fun invoke(today: LocalDate = LocalDate.now(clock)): RotationResult = lock.withLock {
        val settings = settingsRepository.get()
        if (!settings.enabled) return@withLock RotationResult.Disabled
        val active = planRepository.getActiveOnce() ?: return@withLock RotationResult.NoActivePlan
        // Una bozza qualsiasi in attesa (dell'utente o di una rotazione precedente) blocca la rotazione.
        planRepository.getDraftsOnce().firstOrNull()?.let { return@withLock RotationResult.AlreadyPending(it.id) }

        val start = Instant.ofEpochMilli(active.startDate).atZone(clock.zone).toLocalDate()
        val elapsed = ChronoUnit.DAYS.between(start, today)
        if (elapsed < ROTATION_DAYS) return@withLock RotationResult.NotDue(ROTATION_DAYS - elapsed)

        val detail = planRepository.getDetailOnce(active.id) ?: return@withLock RotationResult.NoActivePlan
        val catalog = exerciseRepository.getAllOnce()
        val profile = profileRepository.getProfileOnce()
        val level = profile?.level ?: active.level
        val equipment = profileRepository.equipmentOf(profile).ifEmpty { ALL_EQUIPMENT }
        val previousIds = detail.days.flatMap { d -> d.exercises.map { it.exercise.id } }.toSet()
        val setLogDao = database.setLogDao()

        // I sostituti già scelti vengono evitati (come quelli del ciclo precedente) e mai ripetuti nello stesso giorno.
        val chosen = mutableSetOf<String>()
        val draft = ManualPlanDraft(
            name = "${active.name} (rotazione)",
            level = active.level,
            goal = active.goal,
            days = detail.days.map { day ->
                val usedToday = mutableSetOf<String>()
                ManualDayDraft(day.day.weekday, day.day.label, day.exercises.map { item ->
                    val pe = item.planExercise
                    val keep = settings.keepFundamentals && item.exercise.id in CatalogSeed.fundamentalIds
                    val candidates = catalog.filter { it.id !in usedToday && it.id !in day.exercises.map { e -> e.exercise.id } }
                    val substitute = if (keep) null else ExerciseSubstitutor.pick(item.exercise, candidates, previousIds + chosen, level, equipment)
                    val exerciseId = substitute?.id ?: item.exercise.id
                    substitute?.let { chosen += it.id }
                    usedToday += exerciseId
                    val targetWeight = if (substitute != null) null else setLogDao.getLastSet(item.exercise.id)?.weight ?: pe.targetWeight
                    ManualItemDraft(exerciseId, pe.sets, pe.repsMin, pe.repsMax, pe.restSec, targetWeight, pe.notes)
                })
            }
        )
        val id = planRepository.createManualPlan(
            draft,
            activate = false,
            origin = PlanRepository.ORIGIN_ROTATED,
            parentPlanId = active.id,
            statusIfInactive = PlanRepository.STATUS_DRAFT
        )
        RotationResult.Created(id)
    }

    companion object {
        const val ROTATION_DAYS = 56L
        val ALL_EQUIPMENT = setOf("barbell", "dumbbell", "machine", "cable", "bodyweight", "band")
        private val lock = Mutex()
    }
}
