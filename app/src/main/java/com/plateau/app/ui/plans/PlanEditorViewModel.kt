package com.plateau.app.ui.plans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.domain.model.ManualDayDraft
import com.plateau.app.domain.model.ManualItemDraft
import com.plateau.app.domain.model.ManualPlanDraft
import com.plateau.app.domain.service.PlanDraftValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EditorItem(
    val exerciseId: String, val exerciseName: String, val isCompound: Boolean, val sets: Int, val repsMin: Int, val repsMax: Int, val restSec: Int,
    /** Per riconoscere l'esercizio nella lista: orb e colore del muscolo, "muscolo · attrezzo". */
    val primaryMuscleId: String = "",
    val equipment: String = "",
)

data class EditorDay(val weekday: Int?, val label: String, val items: List<EditorItem> = emptyList())

data class PlanEditorUiState(
    val name: String = "",
    val level: Int = 2,
    val days: List<EditorDay> = emptyList(),
    val errors: List<String> = emptyList(),
    /** Errori strutturati, per mostrarli accanto al campo o al giorno da correggere. */
    val draftErrors: List<com.plateau.app.domain.service.PlanDraftError> = emptyList(),
    /** Il primo giorno con un errore dopo "Salva scheda": la lista ci scorre. */
    val firstErrorDay: Int? = null,
    val isSaving: Boolean = false,
    val savedPlanId: String? = null,
    val pickerDayIndex: Int? = null,
    /** Con il catalogo aperto da "Sostituisci": l'esercizio scelto prende il posto di questo (stessa prescrizione). */
    val replaceItemIndex: Int? = null,
    val query: String = "",
    val results: List<Exercise> = emptyList()
)

/** Prescrizione proposta quando si aggiunge un esercizio (modificabile nell'editor). */
internal object EditorDefaults {
    const val SETS = 3
    fun reps(isCompound: Boolean): IntRange = if (isCompound) 6..10 else 10..15
    fun restSec(isCompound: Boolean): Int = if (isCompound) 120 else 75
}

@OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
@HiltViewModel
class PlanEditorViewModel @Inject constructor(
    private val planRepository: PlanRepository,
    exerciseRepository: ExerciseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlanEditorUiState())
    val uiState: StateFlow<PlanEditorUiState> = _uiState.asStateFlow()

    private val query = MutableStateFlow("")

    init {
        query.debounce(150)
            .flatMapLatest { q -> exerciseRepository.getFilteredExercises(null, null, null, null, q.trim().ifBlank { null }) }
            .map { it.take(MAX_RESULTS) }
            .onEach { results -> _uiState.update { it.copy(results = results) } }
            .launchIn(viewModelScope)
    }

    fun onNameChange(name: String) = _uiState.update { it.copy(name = name, errors = emptyList(), draftErrors = emptyList(), firstErrorDay = null) }

    fun onLevelChange(level: Int) = _uiState.update { it.copy(level = level.coerceIn(1, 3)) }

    fun addDay() = _uiState.update { s ->
        s.copy(days = s.days + EditorDay(weekday = null, label = "Giorno ${s.days.size + 1}"), errors = emptyList())
    }

    fun removeDay(index: Int) = updateDays { days -> days.filterIndexed { i, _ -> i != index } }

    fun onDayLabelChange(index: Int, label: String) = updateDay(index) { it.copy(label = label) }

    fun onDayWeekdayChange(index: Int, weekday: Int?) = updateDay(index) { it.copy(weekday = weekday) }

    fun openPicker(dayIndex: Int) = _uiState.update { it.copy(pickerDayIndex = dayIndex, replaceItemIndex = null) }

    /** Apre il catalogo per sostituire un esercizio tenendo serie, ripetizioni e recupero. */
    fun openPickerToReplace(dayIndex: Int, itemIndex: Int) = _uiState.update { it.copy(pickerDayIndex = dayIndex, replaceItemIndex = itemIndex) }

    fun closePicker() = _uiState.update { it.copy(pickerDayIndex = null, replaceItemIndex = null) }

    fun onQueryChange(text: String) {
        query.value = text
        _uiState.update { it.copy(query = text) }
    }

    fun pickExercise(exercise: Exercise) {
        val dayIndex = _uiState.value.pickerDayIndex ?: return
        val replace = _uiState.value.replaceItemIndex
        if (replace != null) {
            updateDay(dayIndex) { day ->
                day.copy(items = day.items.mapIndexed { i, old ->
                    if (i == replace) old.copy(exerciseId = exercise.id, exerciseName = exercise.name, isCompound = exercise.isCompound,
                        primaryMuscleId = exercise.primaryMuscleId, equipment = exercise.equipment) else old
                })
            }
        } else {
            val reps = EditorDefaults.reps(exercise.isCompound)
            val item = EditorItem(
                exercise.id, exercise.name, exercise.isCompound, EditorDefaults.SETS, reps.first, reps.last,
                EditorDefaults.restSec(exercise.isCompound), exercise.primaryMuscleId, exercise.equipment
            )
            updateDay(dayIndex) { it.copy(items = it.items + item) }
        }
        _uiState.update { it.copy(pickerDayIndex = null, replaceItemIndex = null) }
    }

    fun removeItem(dayIndex: Int, itemIndex: Int) =
        updateDay(dayIndex) { day -> day.copy(items = day.items.filterIndexed { i, _ -> i != itemIndex }) }

    fun updateItem(dayIndex: Int, itemIndex: Int, sets: Int, repsMin: Int, repsMax: Int, restSec: Int) =
        updateDay(dayIndex) { day ->
            day.copy(items = day.items.mapIndexed { i, item ->
                if (i == itemIndex) item.copy(sets = sets, repsMin = repsMin, repsMax = repsMax, restSec = restSec) else item
            })
        }

    fun toDraft(state: PlanEditorUiState = _uiState.value) = state.toDraft()

    /** Valida e salva; un secondo tocco mentre salva (o dopo) non crea un'altra scheda. */
    fun save(activate: Boolean = true) {
        val state = _uiState.value
        if (state.isSaving || state.savedPlanId != null) return
        val draft = toDraft(state)
        val errors = PlanDraftValidator.validate(draft)
        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(errors = errors.map(state::errorText), draftErrors = errors, firstErrorDay = PlanDraftValidator.firstErrorDay(errors)) }
            return
        }
        _uiState.update { it.copy(isSaving = true, errors = emptyList(), draftErrors = emptyList(), firstErrorDay = null) }
        viewModelScope.launch {
            val id = planRepository.createManualPlan(draft, activate)
            _uiState.update { it.copy(isSaving = false, savedPlanId = id) }
        }
    }

    private fun updateDays(transform: (List<EditorDay>) -> List<EditorDay>) =
        _uiState.update { it.copy(days = transform(it.days), errors = emptyList(), draftErrors = emptyList(), firstErrorDay = null) }

    private fun updateDay(index: Int, transform: (EditorDay) -> EditorDay) =
        updateDays { days -> days.mapIndexed { i, d -> if (i == index) transform(d) else d } }

    private companion object {
        const val MAX_RESULTS = 50
    }
}

fun PlanEditorUiState.toDraft() = ManualPlanDraft(
    name = name,
    level = level,
    days = days.map { day ->
        ManualDayDraft(day.weekday, day.label, day.items.map { ManualItemDraft(it.exerciseId, it.sets, it.repsMin, it.repsMax, it.restSec) })
    }
)

/** Testo dell'errore con i nomi dei giorni e degli esercizi di questa bozza. */
fun PlanEditorUiState.errorText(error: com.plateau.app.domain.service.PlanDraftError): String {
    val names = days.flatMap { it.items }.associate { it.exerciseId to it.exerciseName }
    return PlanDraftValidator.message(error, toDraft()) { id -> names[id] ?: id }
}
