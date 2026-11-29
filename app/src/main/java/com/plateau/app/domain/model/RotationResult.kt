package com.plateau.app.domain.model

sealed interface RotationResult {
    data class Created(val planId: String) : RotationResult
    data class NotDue(val daysLeft: Long) : RotationResult
    data class AlreadyPending(val planId: String) : RotationResult
    data object NoActivePlan : RotationResult
    data object Disabled : RotationResult
}

data class RotationSettings(val enabled: Boolean = true, val keepFundamentals: Boolean = true)
