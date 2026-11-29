package com.plateau.app.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.repository.GoalRepository
import com.plateau.app.domain.model.GoalType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GoalViewModel @Inject constructor(private val repository: GoalRepository) : ViewModel() {
    val goal: StateFlow<GoalType> = repository.observeCurrent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalType.MAINTENANCE)

    fun select(type: GoalType) {
        viewModelScope.launch { repository.set(type) }
    }
}
