package com.plateau.app.ui.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.plateau.app.ui.components.BirthYearWheel
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.glass
import java.util.Calendar
import com.plateau.app.ui.components.tabBarInset
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.domain.service.ProfileError
import com.plateau.app.domain.service.ProfileValidator
import com.plateau.app.ui.components.ChoiceTile
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.GlassCard
import androidx.hilt.navigation.compose.hiltViewModel
import com.plateau.app.ui.progress.GoalViewModel
import com.plateau.app.ui.components.GoalToggle
import com.plateau.app.ui.components.GlassTextField
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.LevelTiles
import com.plateau.app.ui.components.MultiChoiceChips
import com.plateau.app.ui.components.OrbTone
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.PlateauMark
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.orb
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

@Composable
fun ProfileSetupScreen(viewModel: ProfileSetupViewModel, onDone: () -> Unit, onBack: (() -> Unit)? = null, asTab: Boolean = false) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(state.saved) { if (state.saved) onDone() }
    // Al primo avvio non si torna indietro: il profilo serve per tutto il resto
    if (onBack != null && state.isEditing) BackHandler(onBack = onBack)
    ProfileSetupContent(state, viewModel, if (state.isEditing && !asTab) onBack else null, asTab)
}

internal interface ProfileActions {
    fun onSex(sex: String); fun onBirthYear(text: String); fun onHeight(text: String); fun onLevel(level: Int)
    fun onWeight(text: String); fun onToggleEquipment(id: String); fun save()
}

@Composable
private fun ProfileSetupContent(state: ProfileSetupUiState, vm: ProfileSetupViewModel, onBack: (() -> Unit)?, asTab: Boolean) = ProfileSetupBody(
    state,
    object : ProfileActions {
        override fun onSex(sex: String) = vm.onSex(sex)
        override fun onBirthYear(text: String) = vm.onBirthYear(text)
        override fun onHeight(text: String) = vm.onHeight(text)
        override fun onLevel(level: Int) = vm.onLevel(level)
        override fun onWeight(text: String) = vm.onWeight(text)
        override fun onToggleEquipment(id: String) = vm.onToggleEquipment(id)
        override fun save() = vm.save()
    },
    onBack,
    goal = { GoalSection(hiltViewModel()) },
    reminders = { RemindersSection(hiltViewModel()) },
    asTab = asTab,
)

@Composable
internal fun ProfileSetupBody(
    state: ProfileSetupUiState,
    actions: ProfileActions,
    onBack: (() -> Unit)? = null,
    asTab: Boolean = false,
    goal: (@Composable () -> Unit)? = null,
    reminders: (@Composable () -> Unit)? = null,
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val ember = MaterialTheme.colorScheme.primary
    GlowBackdrop {
        // come tab, "Salva" resta sopra la tab bar (e sopra la barra dell'allenamento, se c'è)
        val tabInset = if (asTab) tabBarInset() else 0.dp
        Column(Modifier.fillMaxSize().padding(top = top + Spacing.sm, bottom = maxOf(bottom + Spacing.lg, tabInset))) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        if (onBack != null) CircleIconButton(PlateauIcons.Back, contentDescription = "Indietro", onClick = onBack)
                        else PlateauMark(Modifier.size(Size.orbLarge))
                        if (state.isEditing) ScreenHeader(title = "Il tuo", accent = "profilo")
                        else ScreenHeader(title = "Benvenuto in", accent = "Plateau")
                        Text("Bastano pochi dati per adattare consigli e schede.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (asTab && state.saved) Text("Profilo salvato", style = MaterialTheme.typography.labelLarge, color = PlateauTheme.extras.progressText)
                    }
                }
                item {
                    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        CardTitle("Tu", OrbTone.Ember)
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Text("Serve per il calcolo del metabolismo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                ChoiceTile("Uomo", state.sex == "M", { actions.onSex("M") }, Modifier.weight(1f), accent = ember)
                                ChoiceTile("Donna", state.sex == "F", { actions.onSex("F") }, Modifier.weight(1f), accent = ember)
                            }
                            InlineError(state, ProfileError.SEX_MISSING)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            YearField(state.birthYear, actions::onBirthYear, Modifier.weight(1f), error = errorOf(state, ProfileError.BIRTH_YEAR_OUT_OF_RANGE))
                            LabeledField("Altezza, cm", state.heightCm, actions::onHeight, KeyboardType.Decimal, Modifier.weight(1f), error = errorOf(state, ProfileError.HEIGHT_OUT_OF_RANGE))
                        }
                        LabeledField("Peso attuale, kg · facoltativo", state.weightKg, actions::onWeight, KeyboardType.Decimal, Modifier.fillMaxWidth(), error = errorOf(state, ProfileError.WEIGHT_OUT_OF_RANGE), last = true)
                    }
                }
                item {
                    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        CardTitle("Allenamento", OrbTone.Dusk)
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            SectionLabel("Livello")
                            LevelTiles(state.level, actions::onLevel)
                            InlineError(state, ProfileError.LEVEL_MISSING)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            SectionLabel("Attrezzi che hai")
                            MultiChoiceChips(EQUIPMENT_OPTIONS.map { it.key to it.value }, state.equipment, actions::onToggleEquipment)
                            InlineError(state, ProfileError.EQUIPMENT_EMPTY)
                        }
                    }
                }
                if (goal != null) item { goal() }
                if (reminders != null) item { reminders() }
            }
            PlateauButton(
                if (state.isEditing) "Salva" else "Inizia",
                onClick = actions::save,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
            )
        }
    }
}

/** Volume o Definizione: si sceglie solo qui e vale per calorie, Progressi e nuove schede. Si salva al tocco. */
@Composable
private fun GoalSection(viewModel: GoalViewModel) {
    val goal by viewModel.goal.collectAsState()
    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        CardTitle("Obiettivo", OrbTone.Ember)
        GoalToggle(goal, viewModel::select)
        Text(
            "Vale per le calorie, i Progressi e le nuove schede.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun CardTitle(text: String, tone: OrbTone) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Box(Modifier.size(Size.iconSmall).orb(tone))
        SectionLabel(text, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun LabeledField(label: String, value: String, onValue: (String) -> Unit, type: KeyboardType, modifier: Modifier, error: String?, last: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        GlassTextField(value, onValue, placeholder = "–", keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = if (last) ImeAction.Done else ImeAction.Next))
        if (error != null) Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

/** Anno di nascita: si tocca e si sceglie sulla rotella, niente tastiera. */
@Composable
private fun YearField(value: String, onValue: (String) -> Unit, modifier: Modifier, error: String?) {
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    var open by rememberSaveable { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Text("Anno di nascita", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(
            Modifier.fillMaxWidth().heightIn(min = Size.minTouch).glass(MaterialTheme.shapes.medium)
                .clickable(onClickLabel = "Scegli l'anno di nascita") { open = true }
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                value.ifEmpty { "–" },
                style = MaterialTheme.typography.bodyLarge,
                color = if (value.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
        }
        if (error != null) Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    if (open) {
        var year by remember { mutableIntStateOf(value.toIntOrNull() ?: (currentYear - 30)) }
        FilterSheet(title = "Anno di nascita", onDismiss = { open = false }, fullHeight = true) {
            BirthYearWheel(year, (currentYear - ProfileValidator.MAX_AGE)..(currentYear - ProfileValidator.MIN_AGE), currentYear, { year = it }, Modifier.align(Alignment.CenterHorizontally))
            Text("Parte dal tuo anno; se manca, da 30 anni fa.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PlateauButton("Fatto", onClick = { onValue(year.toString()); open = false }, modifier = Modifier.fillMaxWidth())
        }
    }
}

private fun errorOf(state: ProfileSetupUiState, error: ProfileError): String? =
    if (error in state.errors) ProfileValidator.message(error) else null

@Composable
private fun InlineError(state: ProfileSetupUiState, error: ProfileError) {
    if (error in state.errors) Text(ProfileValidator.message(error), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}

private val NoActions = object : ProfileActions {
    override fun onSex(sex: String) {}
    override fun onBirthYear(text: String) {}
    override fun onHeight(text: String) {}
    override fun onLevel(level: Int) {}
    override fun onWeight(text: String) {}
    override fun onToggleEquipment(id: String) {}
    override fun save() {}
}

@Preview(name = "Profilo · scuro", widthDp = 380, heightDp = 1400)
@Composable
private fun ProfileDark() = PlateauTheme(darkTheme = true) {
    ProfileSetupBody(ProfileSetupUiState(sex = "M", level = 2, birthYear = "1995", heightCm = "180", equipment = setOf("bodyweight", "dumbbell")), NoActions) {
        RemindersCard(RemindersCardState(), NoReminderActions)
    }
}

@Preview(name = "Profilo · chiaro", widthDp = 380, heightDp = 900)
@Composable
private fun ProfileLight() = PlateauTheme(darkTheme = false) {
    ProfileSetupBody(ProfileSetupUiState(sex = "F", level = 1, errors = listOf(ProfileError.HEIGHT_OUT_OF_RANGE)), NoActions)
}

@Preview(name = "Profilo da Progressi · chiaro", widthDp = 380, heightDp = 1400)
@Composable
private fun ProfileEditLight() = PlateauTheme(darkTheme = false) {
    ProfileSetupBody(ProfileSetupUiState(sex = "M", level = 3, isEditing = true), NoActions, onBack = {}) {
        RemindersCard(RemindersCardState(), NoReminderActions)
    }
}
