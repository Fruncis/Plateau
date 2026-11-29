package com.plateau.app.domain.service

import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.domain.model.GeneratedDay
import com.plateau.app.domain.model.GeneratedItem
import com.plateau.app.domain.model.GeneratedPlan
import com.plateau.app.domain.model.GeneratorRequest
import com.plateau.app.domain.model.GeneratorResult
import com.plateau.app.domain.model.GeneratorWarning
import com.plateau.app.domain.model.GoalType
import javax.inject.Inject

/**
 * Genera una scheda da zero (ADR-004). Deterministico: nessun Random; candidati ordinati per composto
 * prima, difficoltà crescente, id crescente.
 */
class PlanGenerator @Inject constructor(private val exercises: ExerciseRepository) {

    suspend fun generate(request: GeneratorRequest): GeneratorResult = generate(request, exercises.getAllOnce())

    companion object {
        const val MAX_SETS_PER_EXERCISE = 4
        const val MIN_SETS_WHEN_TRIMMED = 2

        fun repRange(goal: GoalType, compound: Boolean): IntRange = when (goal) {
            GoalType.BULK -> if (compound) 6..10 else 10..15
            GoalType.CUT -> if (compound) 8..12 else 12..15
            GoalType.MAINTENANCE -> if (compound) 8..12 else 10..15
        }

        fun generate(request: GeneratorRequest, catalog: List<Exercise>): GeneratorResult {
            require(request.daysPerWeek in 1..6) { "Giorni non validi" }
            require(request.muscleIds.isNotEmpty()) { "Nessun gruppo muscolare" }
            val available = catalog
                .filter { it.difficulty <= request.level }
                .filter { it.equipment == RecommendationEngine.BODYWEIGHT || it.equipment in request.equipment }
                .sortedWith(compareByDescending<Exercise> { it.isCompound }.thenBy { it.difficulty }.thenBy { it.id })
            val byMuscle = available.groupBy { it.primaryMuscleId }
            val missing = request.muscleIds.filter { byMuscle[it].isNullOrEmpty() }.toSet()
            if (missing.isNotEmpty()) return GeneratorResult.Insufficient(missing)

            val split = SplitSelector.select(request.daysPerWeek)
            val templates = SplitSelector.templates(split, request.daysPerWeek, request.muscleIds)
            val weekdays = SplitSelector.weekdays(request.daysPerWeek)
            val target = VolumeTargets.weeklySets(request.level).first
            val exerciseById = available.associateBy { it.id }

            // Serie settimanali per gruppo ripartite sui giorni in cui compare (resto ai primi giorni).
            val appearances = request.muscleIds.associateWith { m -> templates.indices.filter { m in templates[it].muscleIds } }
            val quota = mutableMapOf<Pair<Int, String>, Int>()
            appearances.forEach { (muscle, days) ->
                days.forEachIndexed { n, day -> quota[day to muscle] = target / days.size + if (n < target % days.size) 1 else 0 }
            }

            val occurrence = mutableMapOf<String, Int>()
            val days = templates.mapIndexed { dayIndex, template ->
                val used = mutableSetOf<String>()
                val items = mutableListOf<GeneratedItem>()
                for (muscle in template.muscleIds) {
                    val q = quota[dayIndex to muscle] ?: continue
                    if (q <= 0) continue
                    val candidates = byMuscle.getValue(muscle).filter { it.id !in used }
                    if (candidates.isEmpty()) continue
                    val count = minOf((q + MAX_SETS_PER_EXERCISE - 1) / MAX_SETS_PER_EXERCISE, candidates.size)
                    val start = occurrence.getOrDefault(muscle, 0)
                    occurrence[muscle] = start + 1
                    val chosen = (0 until count).map { candidates[(start + it) % candidates.size] }.distinct()
                    val sets = splitSets(q, chosen.size)
                    chosen.zip(sets).forEach { (ex, s) ->
                        used += ex.id
                        val reps = repRange(request.goal, ex.isCompound)
                        items += GeneratedItem(ex.id, s, reps.first, reps.last, SessionTimeEstimator.defaultRestSec(ex.isCompound))
                    }
                }
                val ordered = items.sortedWith(compareByDescending<GeneratedItem> { exerciseById.getValue(it.exerciseId).isCompound })
                GeneratedDay(weekdays[dayIndex], template.label, ordered)
            }

            val warnings = mutableListOf<GeneratorWarning>()
            val trimmed = days.mapIndexed { i, day -> trimToTime(day, request.minutesPerSession, exerciseById, i, warnings) }
            val weekly = trimmed.flatMap { it.items }.groupBy { exerciseById.getValue(it.exerciseId).primaryMuscleId }
                .mapValues { (_, items) -> items.sumOf { it.sets } }
            request.muscleIds.sorted().forEach { m ->
                val sets = weekly[m] ?: 0
                if (sets < target) warnings += GeneratorWarning.BelowVolumeTarget(m, sets)
            }
            val name = when (split) {
                SplitType.FULL_BODY -> "Full body ${request.daysPerWeek} giorni"
                SplitType.UPPER_LOWER -> "Upper/Lower ${request.daysPerWeek} giorni"
                SplitType.PPL -> "Push/Pull/Legs ${request.daysPerWeek} giorni"
            }
            return GeneratorResult.Success(GeneratedPlan(name, request.level, request.goal, trimmed), warnings)
        }

        /** Ripartisce [total] serie su [n] esercizi, il più possibile in parti uguali (le prime più grandi). */
        internal fun splitSets(total: Int, n: Int): List<Int> = List(n) { total / n + if (it < total % n) 1 else 0 }.filter { it > 0 }

        private fun minutesOf(day: GeneratedDay, byId: Map<String, Exercise>) =
            SessionTimeEstimator.minutes(day.items.map { PlannedItem(byId.getValue(it.exerciseId), it.sets, it.restSec) })

        /**
         * Se la seduta sfora: toglie gli isolamenti dal meno prioritario (l'ultimo), poi porta a 2 le serie
         * di ogni esercizio; se sfora ancora la tiene e aggiunge TimeExceeded. Ogni giorno resta con almeno un esercizio.
         */
        private fun trimToTime(
            day: GeneratedDay,
            minutes: Int,
            byId: Map<String, Exercise>,
            dayIndex: Int,
            warnings: MutableList<GeneratorWarning>
        ): GeneratedDay {
            var current = day
            while (minutesOf(current, byId) > minutes && current.items.size > 1) {
                val lastIsolation = current.items.indexOfLast { !byId.getValue(it.exerciseId).isCompound }
                val removeAt = if (lastIsolation >= 0) lastIsolation else break
                current = current.copy(items = current.items.filterIndexed { i, _ -> i != removeAt })
            }
            if (minutesOf(current, byId) > minutes) {
                current = current.copy(items = current.items.map { it.copy(sets = minOf(it.sets, MIN_SETS_WHEN_TRIMMED)) })
            }
            val estimate = minutesOf(current, byId)
            if (estimate > minutes) warnings += GeneratorWarning.TimeExceeded(dayIndex, estimate)
            return current
        }
    }
}
