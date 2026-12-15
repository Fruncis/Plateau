package com.plateau.app.ui.exercise

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.domain.model.ExerciseDetail
import com.plateau.app.domain.model.PlanDetail
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ExerciseDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    exerciseRepository: ExerciseRepository,
    private val planRepository: PlanRepository,
) : ViewModel() {
    private val exerciseId: String = checkNotNull(savedStateHandle["exerciseId"])

    val detail: StateFlow<ExerciseDetail?> = exerciseRepository.getExerciseDetail(exerciseId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val activePlan: StateFlow<PlanDetail?> = planRepository.getActivePlanDetail()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _added = MutableSharedFlow<String>(extraBufferCapacity = 1)
    /** Etichetta del giorno a cui l'esercizio è stato appena aggiunto. */
    val added: SharedFlow<String> = _added

    fun addToDay(dayId: String, dayLabel: String, sets: Int, repsMin: Int, repsMax: Int) {
        viewModelScope.launch {
            planRepository.addExerciseToDay(dayId, exerciseId, sets, repsMin, repsMax)
            _added.emit(dayLabel)
        }
    }
}
