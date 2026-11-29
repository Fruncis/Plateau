package com.plateau.app.ui.progress

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class ProgressViewModel @Inject constructor() : ViewModel() {
    // TODO: esporre e1RM, volume settimanale e record da ProgressRepository
}

internal fun completionPercent(done: Int, planned: Int): Int? {
    if (planned <= 0) return null
    return ((done.coerceAtLeast(0) * 100.0) / planned).toInt().coerceIn(0, 100)
}
