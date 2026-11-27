package com.plateau.app.ui.profile

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plateau.app.domain.service.ProfileValidator
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Spacing

@Composable
fun ProfileSetupScreen(viewModel: ProfileSetupViewModel, onDone: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onDone() }
    ProfileSetupContent(state, viewModel)
}

internal interface ProfileActions {
    fun onSex(sex: String); fun onBirthYear(text: String); fun onHeight(text: String); fun onLevel(level: Int)
    fun onWeight(text: String); fun onToggleEquipment(id: String); fun save()
}

@Composable
private fun ProfileSetupContent(state: ProfileSetupUiState, vm: ProfileSetupViewModel) = ProfileSetupBody(
    state,
    object : ProfileActions {
        override fun onSex(sex: String) = vm.onSex(sex)
        override fun onBirthYear(text: String) = vm.onBirthYear(text)
        override fun onHeight(text: String) = vm.onHeight(text)
        override fun onLevel(level: Int) = vm.onLevel(level)
        override fun onWeight(text: String) = vm.onWeight(text)
        override fun onToggleEquipment(id: String) = vm.onToggleEquipment(id)
        override fun save() = vm.save()
    }
)

@Composable
internal fun ProfileSetupBody(state: ProfileSetupUiState, actions: ProfileActions) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg)
            ) {
                Text(if (state.isEditing) "Profilo" else "Benvenuto", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                Text(
                    "Bastano pochi dati per adattare consigli e schede.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Label("Sesso")
                Text("Serve per il calcolo del metabolismo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    FilterChip(state.sex == "M", { actions.onSex("M") }, { Text("Uomo") })
                    FilterChip(state.sex == "F", { actions.onSex("F") }, { Text("Donna") })
                }
                OutlinedTextField(
                    state.birthYear, actions::onBirthYear, label = { Text("Anno di nascita") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    state.heightCm, actions::onHeight, label = { Text("Altezza (cm)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                )
                Label("Livello")
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    listOf(1 to "Beginner", 2 to "Intermedio", 3 to "Esperto").forEach { (lvl, text) ->
                        FilterChip(state.level == lvl, { actions.onLevel(lvl) }, { Text(text) })
                    }
                }
                Label("Attrezzatura disponibile")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    EQUIPMENT_OPTIONS.forEach { (id, text) -> FilterChip(id in state.equipment, { actions.onToggleEquipment(id) }, { Text(text) }) }
                }
                OutlinedTextField(
                    state.weightKg, actions::onWeight, label = { Text("Peso attuale (kg, facoltativo)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                )
                state.errors.forEach { Text(ProfileValidator.message(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
            }
            PlateauButton("Salva", onClick = actions::save, modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.lg))
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)

private val NoActions = object : ProfileActions {
    override fun onSex(sex: String) {}
    override fun onBirthYear(text: String) {}
    override fun onHeight(text: String) {}
    override fun onLevel(level: Int) {}
    override fun onWeight(text: String) {}
    override fun onToggleEquipment(id: String) {}
    override fun save() {}
}

@Preview(name = "Profilo scuro")
@Composable
private fun ProfileDark() = PlateauTheme(darkTheme = true) { ProfileSetupBody(ProfileSetupUiState(sex = "M", level = 2), NoActions) }

@Preview(name = "Profilo chiaro")
@Composable
private fun ProfileLight() = PlateauTheme(darkTheme = false) { ProfileSetupBody(ProfileSetupUiState(), NoActions) }
