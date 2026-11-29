package com.plateau.app.domain.service

import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.entity.Plan
import com.plateau.app.data.local.entity.PlanDay
import com.plateau.app.data.local.entity.PlanExercise
import com.plateau.app.data.local.entity.SetLog
import com.plateau.app.domain.model.PlanDayWithExercises
import com.plateau.app.domain.model.PlanDetail
import com.plateau.app.domain.model.PlanExerciseWithDetails
import com.plateau.app.domain.model.SetLogSummary

/** Costruisce un [PlanDetail] da righe già lette: nessun accesso al database, testabile in JVM. */
object PlanDetailAssembler {
    const val LAST_SETS = 3

    fun assemble(
        plan: Plan,
        days: List<PlanDay>,
        planExercises: List<PlanExercise>,
        exercises: Map<String, Exercise>,
        recentLogs: List<SetLog>
    ): PlanDetail {
        val logsByExercise = recentLogs.groupBy { it.exerciseId }
            .mapValues { (_, logs) ->
                logs.sortedByDescending { it.completedAt }.take(LAST_SETS)
                    .map { SetLogSummary(it.weight, it.reps, it.completedAt) }
            }
        val byDay = planExercises.groupBy { it.planDayId }
        val assembled = days.filter { it.planId == plan.id }.sortedBy { it.order }.map { day ->
            val items = byDay[day.id].orEmpty().sortedBy { it.order }.mapNotNull { pe ->
                val exercise = exercises[pe.exerciseId] ?: return@mapNotNull null
                PlanExerciseWithDetails(pe, exercise, logsByExercise[pe.exerciseId].orEmpty())
            }
            PlanDayWithExercises(day, items)
        }
        return PlanDetail(plan, assembled)
    }
}
