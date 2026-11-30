package com.plateau.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.local.entity.UserProfile
import com.plateau.app.data.repository.UserProfileRepository
import com.plateau.app.domain.service.ProfileError
import com.plateau.app.domain.service.ProfileInput
import com.plateau.app.domain.service.ProfileValidator
import com.plateau.app.ui.session.parseDecimal
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class ProfileSetupUiState(
    val sex: String? = null,
    val birthYear: String = "",
    val heightCm: String = "",
    val level: Int? = null,
    val equipment: Set<String> = setOf("bodyweight"),
    val weightKg: String = "",
    val errors: List<ProfileError> = emptyList(),
    val saved: Boolean = false,
    val isEditing: Boolean = false
)

/** Attrezzature selezionabili: id del catalogo → etichetta. */
val EQUIPMENT_OPTIONS = linkedMapOf(
    "bodyweight" to "Peso corporeo",
    "dumbbell" to "Manubri",
    "barbell" to "Bilanciere",
    "machine" to "Macchine",
    "cable" to "Cavi",
    "band" to "Elastici"
)

@HiltViewModel
class ProfileSetupViewModel @Inject constructor(
    private val repository: UserProfileRepository,
    private val clock: Clock
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileSetupUiState())
    val uiState: StateFlow<ProfileSetupUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val profile = repository.getProfileOnce() ?: return@launch
            val weight = repository.latestWeight()
            _uiState.update {
                it.copy(
                    sex = profile.sex,
                    birthYear = profile.birthYear.toString(),
                    heightCm = profile.heightCm.let { h -> if (h % 1.0 == 0.0) h.toLong().toString() else h.toString() },
                    level = profile.level,
                    equipment = repository.equipmentOf(profile).ifEmpty { setOf("bodyweight") },
                    weightKg = weight?.weightKg?.toString()?.replace('.', ',') ?: "",
                    isEditing = true
                )
            }
        }
    }

    fun onSex(sex: String) = _uiState.update { it.copy(sex = sex, saved = false) }
    fun onBirthYear(text: String) = _uiState.update { it.copy(birthYear = text.filter(Char::isDigit).take(4), saved = false) }
    fun onHeight(text: String) = _uiState.update { it.copy(heightCm = text.take(6), saved = false) }
    fun onLevel(level: Int) = _uiState.update { it.copy(level = level, saved = false) }
    fun onWeight(text: String) = _uiState.update { it.copy(weightKg = text.take(6), saved = false) }
    fun onToggleEquipment(id: String) = _uiState.update {
        it.copy(equipment = if (id in it.equipment) it.equipment - id else it.equipment + id, saved = false)
    }

    fun save() {
        val s = _uiState.value
        val weight = s.weightKg.takeIf { it.isNotBlank() }?.let { parseDecimal(it) ?: -1.0 }
        val input = ProfileInput(s.sex, s.birthYear.toIntOrNull(), parseDecimal(s.heightCm), s.level, s.equipment, weight)
        val today = LocalDate.now(clock)
        val errors = ProfileValidator.validate(input, today.year)
        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(errors = errors) }
            return
        }
        viewModelScope.launch {
            val profile = UserProfile(
                sex = input.sex!!,
                birthYear = input.birthYear!!,
                heightCm = input.heightCm!!,
                level = input.level!!,
                equipment = Json.encodeToString(ListSerializer(String.serializer()), input.equipment.toList())
            )
            repository.saveProfileWithWeight(profile, input.weightKg, today, clock.zone)
            _uiState.update { it.copy(errors = emptyList(), saved = true) }
        }
    }
}

/** Decide la prima schermata: senza profilo si apre il setup. null mentre legge. */
@HiltViewModel
class ProfileGateViewModel @Inject constructor(repository: UserProfileRepository) : ViewModel() {
    val hasProfile: StateFlow<Boolean?> = repository.getProfile().map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
