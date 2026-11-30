package com.plateau.app.ui.plans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.GoalRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.UserProfileRepository
import com.plateau.app.domain.model.GeneratedPlan
import com.plateau.app.domain.model.GeneratorRequest
import com.plateau.app.domain.model.GeneratorResult
import com.plateau.app.domain.model.GeneratorWarning
import com.plateau.app.domain.model.GoalType
import com.plateau.app.domain.service.EquipmentAdvisor
import com.plateau.app.domain.service.PlanGenerator
import com.plateau.app.ui.profile.EQUIPMENT_OPTIONS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class WizardStep { DAYS, MINUTES, MUSCLES, LEVEL, EQUIPMENT, PREVIEW }

data class GeneratorUiState(
    val step: WizardStep = WizardStep.DAYS,
    val daysPerWeek: Int = 3,
    val minutesPerSession: Int = 60,
    val muscleIds: Set<String> = DEFAULT_MUSCLES,
    val level: Int = 1,
    val equipment: Set<String> = setOf("bodyweight"),
    val goal: GoalType = GoalType.MAINTENANCE,
    val preview: GeneratedPlan? = null,
    val warnings: List<GeneratorWarning> = emptyList(),
    /** Gruppi senza esercizi con gli attrezzi scelti, con l'attrezzo che li sbloccherebbe. */
    val insufficient: List<InsufficientMuscle> = emptyList(),
    val error: String? = null,
    val exerciseNames: Map<String, String> = emptyMap(),
    /** Esercizi dell'anteprima: muscolo, attrezzo e multiarticolare per riconoscerli nella lista. */
    val exercises: Map<String, com.plateau.app.data.local.entity.Exercise> = emptyMap(),
    val muscleNames: Map<String, String> = emptyMap(),
    val savedPlanId: String? = null,
    val isWorking: Boolean = false,
    /** Ultimo step raggiunto: quelli fino a qui si possono riaprire dall'indicatore. */
    val furthestStep: WizardStep = WizardStep.DAYS
) {
    /** Nomi dei gruppi senza esercizi. */
    val insufficientMuscles: List<String> get() = insufficient.map { it.muscleName }

    /** Step da correggere per gli errori dell'anteprima. */
    val errorSteps: Set<WizardStep>
        get() = buildSet {
            if (insufficientMuscles.isNotEmpty()) { add(WizardStep.MUSCLES); add(WizardStep.EQUIPMENT) }
            if (warnings.any { it is GeneratorWarning.TimeExceeded }) add(WizardStep.MINUTES)
        }

    companion object {
        val DEFAULT_MUSCLES = setOf("chest", "back", "quads", "hamstrings", "shoulders", "biceps", "triceps")
    }
}

/** Un gruppo senza esercizi: [suggestedEquipment] è l'attrezzo da aggiungere, null se nessuno basta. */
data class InsufficientMuscle(val muscleId: String, val muscleName: String, val suggestedEquipment: String?, val equipmentLabel: String?)

@HiltViewModel
class GeneratorViewModel @Inject constructor(
    private val generator: PlanGenerator,
    private val planRepository: PlanRepository,
    private val exerciseRepository: ExerciseRepository,
    private val profileRepository: UserProfileRepository,
    private val goalRepository: GoalRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(GeneratorUiState())
    val uiState: StateFlow<GeneratorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val profile = profileRepository.getProfileOnce()
            val names = exerciseRepository.getMuscleGroupNames().first()
            _uiState.update {
                it.copy(
                    level = profile?.level ?: it.level,
                    equipment = profileRepository.equipmentOf(profile).ifEmpty { it.equipment },
                    goal = goalRepository.currentOnce(),
                    muscleNames = names
                )
            }
        }
    }

    fun setDays(days: Int) = _uiState.update { it.copy(daysPerWeek = days, error = null) }
    fun setMinutes(minutes: Int) = _uiState.update { it.copy(minutesPerSession = minutes, error = null) }
    fun toggleMuscle(id: String) = _uiState.update { s -> s.copy(muscleIds = if (id in s.muscleIds) s.muscleIds - id else s.muscleIds + id, error = null) }
    fun setLevel(level: Int) = _uiState.update { it.copy(level = level, error = null) }
    fun toggleEquipment(id: String) = _uiState.update { s -> s.copy(equipment = if (id in s.equipment) s.equipment - id else s.equipment + id, error = null) }
    fun setGoal(goal: GoalType) {
        _uiState.update { it.copy(goal = goal) }
        viewModelScope.launch { goalRepository.set(goal) }
    }

    /** Errore del passo corrente; null se valido. */
    fun validate(state: GeneratorUiState = _uiState.value): String? = when (state.step) {
        WizardStep.DAYS -> if (state.daysPerWeek !in 1..6) "Da 1 a 6 giorni" else null
        WizardStep.MINUTES -> if (state.minutesPerSession !in 20..120) "Da 20 a 120 minuti" else null
        WizardStep.MUSCLES -> if (state.muscleIds.isEmpty()) "Scegli almeno un gruppo" else null
        WizardStep.LEVEL -> if (state.level !in 1..3) "Scegli il livello" else null
        WizardStep.EQUIPMENT -> null
        WizardStep.PREVIEW -> null
    }

    fun next() {
        val s = _uiState.value
        validate(s)?.let { msg -> _uiState.update { it.copy(error = msg) }; return }
        val nextStep = WizardStep.entries.getOrNull(s.step.ordinal + 1) ?: return
        _uiState.update { it.copy(step = nextStep, error = null, furthestStep = maxOf(it.furthestStep, nextStep)) }
        if (nextStep == WizardStep.PREVIEW) generate()
    }

    /** Torna (o avanza) a uno step già raggiunto, per correggere sul momento. */
    fun goTo(step: WizardStep) {
        val s = _uiState.value
        if (step > s.furthestStep) return
        _uiState.update { it.copy(step = step, error = null) }
        if (step == WizardStep.PREVIEW) generate()
    }

    fun back() = _uiState.update { s -> s.copy(step = WizardStep.entries.getOrNull(s.step.ordinal - 1) ?: s.step, error = null) }

    /** "Aggiungi Macchine": l'attrezzo entra nella scelta e l'anteprima si rigenera. */
    fun addEquipmentAndRegenerate(id: String) {
        _uiState.update { it.copy(equipment = it.equipment + id, error = null) }
        generate()
    }

    /** "Togli Polpacci": il gruppo esce dalla scelta e l'anteprima si rigenera. */
    fun removeMuscleAndRegenerate(muscleId: String) {
        val left = _uiState.value.muscleIds - muscleId
        if (left.isEmpty()) {
            // Era l'ultimo gruppo: senza gruppi non c'è niente da generare, si torna a sceglierli
            _uiState.update { it.copy(muscleIds = left, insufficient = emptyList(), step = WizardStep.MUSCLES, error = "Scegli almeno un gruppo") }
            return
        }
        _uiState.update { it.copy(muscleIds = left, error = null) }
        generate()
    }

    fun generate() {
        val s = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isWorking = true) }
            val request = GeneratorRequest(s.daysPerWeek, s.minutesPerSession, s.muscleIds, s.level, s.goal, s.equipment)
            val all = exerciseRepository.getAllOnce()
            val catalog = all.associateBy { it.id }
            val names = catalog.mapValues { it.value.name }
            when (val r = generator.generate(request)) {
                is GeneratorResult.Success -> _uiState.update {
                    it.copy(preview = r.plan, warnings = r.warnings, insufficient = emptyList(), exerciseNames = names, exercises = catalog, isWorking = false)
                }
                is GeneratorResult.Insufficient -> _uiState.update {
                    // solo gli esercizi del livello scelto: un attrezzo che sblocca solo esercizi più difficili non aiuta
                    val reachable = all.filter { e -> e.difficulty <= s.level }
                    val missing = r.muscleIds.map { id ->
                        val eq = EquipmentAdvisor.suggest(id, s.equipment, reachable)
                        InsufficientMuscle(id, it.muscleNames[id] ?: id, eq, eq?.let { k -> EQUIPMENT_OPTIONS[k] ?: k })
                    }.sortedBy { m -> m.muscleName }
                    it.copy(preview = null, insufficient = missing, isWorking = false)
                }
            }
        }
    }

    fun save(activate: Boolean) {
        val s = _uiState.value
        val plan = s.preview ?: return
        if (s.savedPlanId != null || s.isWorking) return
        _uiState.update { it.copy(isWorking = true) }
        viewModelScope.launch {
            val id = planRepository.saveGenerated(plan, activate)
            _uiState.update { it.copy(savedPlanId = id, isWorking = false) }
        }
    }
}
