package com.plateau.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class SetLogSummary(
    val weight: Double,
    val reps: Int,
    val date: Long
)
