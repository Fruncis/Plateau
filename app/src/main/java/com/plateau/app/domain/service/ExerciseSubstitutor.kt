package com.plateau.app.domain.service

import com.plateau.app.data.local.entity.Exercise

/** Sceglie un esercizio simile per la rotazione bimestrale (stesso gruppo e schema, attrezzatura disponibile). */
object ExerciseSubstitutor {
    fun pick(
        original: Exercise,
        candidates: List<Exercise>,
        previousCycleIds: Set<String>,
        userLevel: Int,
        equipment: Set<String>
    ): Exercise? = candidates.asSequence()
        .filter { it.id != original.id }
        .filter { it.primaryMuscleId == original.primaryMuscleId && it.movementPattern == original.movementPattern }
        .filter { it.equipment == RecommendationEngine.BODYWEIGHT || it.equipment in equipment }
        .filter { kotlin.math.abs(it.difficulty - original.difficulty) <= 1 && it.difficulty <= userLevel }
        .filter { it.isCompound == original.isCompound }
        .sortedWith(
            compareBy<Exercise>({ it.id in previousCycleIds }, { it.difficulty != original.difficulty }, { it.id })
        )
        .firstOrNull()
}
