package com.plateau.app

import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.local.entity.MuscleGroup
import com.plateau.app.data.local.entity.Plan
import com.plateau.app.data.local.entity.PlanDay
import com.plateau.app.data.local.entity.PlanExercise
import com.plateau.app.data.local.entity.SetLog
import com.plateau.app.data.local.entity.WorkoutSession

/** Costruttori brevi per i test. */
object Fx {
    fun muscle(id: String, name: String = id) = MuscleGroup(id, name, name, 0)

    fun exercise(
        id: String,
        muscle: String = "chest",
        compound: Boolean = true,
        difficulty: Int = 1,
        equipment: String = "barbell",
        pattern: String = "push",
        name: String = id,
        aliases: String = "[]",
        secondary: String? = null
    ) = Exercise(id, name, aliases, muscle, secondary, pattern, equipment, difficulty, compound, "", "catalog")

    fun plan(
        id: String = "p1",
        status: String = "active",
        startDate: Long = 0L,
        origin: String = "manual",
        name: String = "Scheda",
        level: Int = 2
    ) = Plan(id, name, level, "MAINTENANCE", startDate, status, origin, null, 0L, 0L)

    fun day(id: String, planId: String = "p1", weekday: Int? = null, order: Int = 0, label: String = id) =
        PlanDay(id, planId, weekday, label, order)

    fun pe(
        id: String,
        dayId: String,
        exerciseId: String,
        order: Int = 0,
        sets: Int = 3,
        repsMin: Int = 8,
        repsMax: Int = 10,
        rest: Int = 90,
        target: Double? = null
    ) = PlanExercise(id, dayId, exerciseId, order, sets, repsMin, repsMax, target, rest, null)

    fun session(id: String, date: Long = 0L, planDayId: String? = null) = WorkoutSession(id, planDayId, date, 0)

    fun log(id: String, sessionId: String, exerciseId: String, setIndex: Int, weight: Double, reps: Int, at: Long) =
        SetLog(id, sessionId, exerciseId, setIndex, reps, weight, null, at)

    val muscles = listOf(
        "chest", "back", "quads", "hamstrings", "glutes", "shoulders", "biceps", "triceps",
        "forearms", "calves", "abs", "rear_delts", "traps", "lower_back"
    ).map { muscle(it) }
}
