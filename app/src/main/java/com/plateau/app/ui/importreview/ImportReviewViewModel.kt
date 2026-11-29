package com.plateau.app.ui.importreview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.ImportDraftStore
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.SeedRepository
import com.plateau.app.data.repository.UserProfileRepository
import com.plateau.app.domain.model.CustomExerciseDraft
import com.plateau.app.domain.model.ManualDayDraft
import com.plateau.app.domain.model.ManualItemDraft
import com.plateau.app.domain.model.ManualPlanDraft
import com.plateau.app.domain.model.MatchStatus
import com.plateau.app.domain.service.PlanImportParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Revisione obbligatoria di una scheda importata: nessuna scheda viene salvata senza passare da qui.
 * Il testo arriva da [ImportDraftStore] tramite l'id della rotta.
 */
@HiltViewModel
class ImportReviewViewModel @Inject constructor(
    private val draftStore: ImportDraftStore,
    private val exerciseRepository: ExerciseRepository,
    private val planRepository: PlanRepository,
    private val seedRepository: SeedRepository,
    private val profileRepository: UserProfileRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImportReviewUiState())
    val uiState: StateFlow<ImportReviewUiState> = _uiState.asStateFlow()

    private var importId: String? = null
    private val saveMutex = Mutex()

    fun load(importId: String) {
        if (this.importId == importId) return
        this.importId = importId
        viewModelScope.launch {
            val text = draftStore.get(importId)
            if (text == null) {
                _uiState.update { it.copy(isLoading = false, errors = listOf(ReviewError.UnknownImport)) }
                return@launch
            }
            seedRepository.seeded.first { it }
            val catalog = exerciseRepository.getAllOnce()
            val draft = withContext(Dispatchers.Default) { PlanImportParser.parse(text, catalog) }
            // Un giorno con più weekday ("Lun/Gio") diventa un giorno per weekday; un weekday già usato resta libero.
            val used = mutableSetOf<Int>()
            val days = draft.days.flatMapIndexed { source, day ->
                val items = day.items.map(ReviewItem::from)
                if (day.weekdays.isEmpty()) listOf(ReviewDay(day.label, null, items, source))
                else day.weekdays.map { w -> ReviewDay(day.label, if (used.add(w)) w else null, items, source) }
            }
            val active = planRepository.getActiveOnce()
            _uiState.update {
                recompute(
                    it.copy(
                        isLoading = false,
                        name = draft.suggestedName ?: "Scheda importata",
                        days = days,
                        notes = draft.notes,
                        warnings = draft.warnings,
                        activateByDefault = active == null,
                        catalog = catalog
                    )
                )
            }
        }
    }

    fun onNameChange(text: String) = _uiState.update { recompute(it.copy(name = text)) }

    fun onWeekdayChange(dayIndex: Int, weekday: Int?) = _uiState.update { s ->
        val clash = weekday != null && s.days.withIndex().any { (i, d) -> i != dayIndex && d.weekday == weekday }
        if (clash) {
            s.copy(errors = s.errors.filterNot { it is ReviewError.DuplicateWeekday } + ReviewError.DuplicateWeekday(dayIndex, weekday!!))
        } else {
            recompute(s.copy(days = s.days.mapIndexed { i, d -> if (i == dayIndex) d.copy(weekday = weekday) else d })
                .let { it.copy(errors = it.errors.filterNot { e -> e is ReviewError.DuplicateWeekday }) })
        }
    }

    fun onItemEdit(dayIndex: Int, itemIndex: Int, sets: Int, repsMin: Int, repsMax: Int, restSec: Int, weightKg: Double?) {
        val valid = sets in 1..20 && repsMin >= 1 && repsMax >= repsMin && repsMax <= 100 && restSec in 0..900 &&
            (weightKg == null || weightKg in 0.0..1000.0)
        _uiState.update { s ->
            if (!valid) return@update s.copy(errors = s.errors + ReviewError.InvalidPrescription(dayIndex, itemIndex))
            recompute(
                updateItem(s, dayIndex, itemIndex) {
                    it.copy(sets = sets, repsMin = repsMin, repsMax = repsMax, restSec = restSec, weightKg = weightKg, usedDefaults = false)
                }.let { st -> st.copy(errors = st.errors.filterNot { it is ReviewError.InvalidPrescription }) }
            )
        }
    }

    fun onResolve(dayIndex: Int, itemIndex: Int, exerciseId: String) = _uiState.update { s ->
        val exercise = s.catalog.firstOrNull { it.id == exerciseId } ?: return@update s
        recompute(updateItem(s, dayIndex, itemIndex) { it.copy(exercise = exercise, match = MatchStatus.EXACT, ignored = false) })
    }

    fun onCreateCustom(dayIndex: Int, itemIndex: Int, draft: CustomExerciseDraft) {
        viewModelScope.launch {
            val exercise = exerciseRepository.createCustomExercise(draft)
            _uiState.update { s ->
                recompute(
                    updateItem(s.copy(catalog = s.catalog + exercise), dayIndex, itemIndex) {
                        it.copy(exercise = exercise, match = MatchStatus.EXACT, ignored = false)
                    }
                )
            }
        }
    }

    fun onIgnore(dayIndex: Int, itemIndex: Int) =
        _uiState.update { s -> recompute(updateItem(s, dayIndex, itemIndex) { it.copy(ignored = true) }) }

    /** Salva le righe risolte (non ignorate) come scheda; un secondo tocco non crea un'altra scheda. */
    fun onConfirm(activate: Boolean) {
        viewModelScope.launch {
            saveMutex.withLock {
                val s = _uiState.value
                if (!s.canImport || s.importedPlanId != null) return@withLock
                _uiState.update { it.copy(isSaving = true) }
                val level = profileRepository.getProfileOnce()?.level ?: 2
                val draft = ManualPlanDraft(
                    name = s.name.trim().ifEmpty { "Scheda importata" },
                    level = level,
                    days = s.days.mapNotNull { day ->
                        val items = day.items.filter { it.isResolved }.map {
                            ManualItemDraft(it.exercise!!.id, it.sets, it.repsMin, it.repsMax, it.restSec, it.weightKg, it.notes)
                        }
                        if (items.isEmpty()) null else ManualDayDraft(day.weekday, day.label, items)
                    }
                )
                val id = try {
                    planRepository.createManualPlan(draft, activate, origin = PlanRepository.ORIGIN_IMPORTED)
                } catch (e: Exception) {
                    _uiState.update { it.copy(isSaving = false, errors = it.errors + ReviewError.SaveFailed) }
                    return@withLock
                }
                importId?.let { draftStore.clear(it) }
                _uiState.update { it.copy(isSaving = false, importedPlanId = id) }
            }
        }
    }

    fun onCancel() {
        viewModelScope.launch { importId?.let { draftStore.clear(it) } }
    }

    /** Modifica l'esercizio [i] del giorno [d] e dei giorni espansi dalla stessa intestazione. */
    private fun updateItem(s: ImportReviewUiState, d: Int, i: Int, transform: (ReviewItem) -> ReviewItem): ImportReviewUiState {
        val source = s.days.getOrNull(d)?.sourceIndex ?: return s
        return s.copy(days = s.days.mapIndexed { di, day ->
            val sameSource = di == d || (source >= 0 && day.sourceIndex == source)
            if (!sameSource) day else day.copy(items = day.items.mapIndexed { ii, item -> if (ii == i) transform(item) else item })
        })
    }

    private fun recompute(s: ImportReviewUiState): ImportReviewUiState {
        val blocking = s.errors.any { it is ReviewError.UnknownImport }
        return s.copy(canImport = !blocking && !s.isLoading && s.resolvedCount > 0 && s.importedPlanId == null)
    }
}
