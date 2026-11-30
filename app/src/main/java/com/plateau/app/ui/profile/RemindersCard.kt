package com.plateau.app.ui.profile

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.plateau.app.domain.model.ReminderSettings
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.OrbTone
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.PlateauSwitch
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

/** Cosa mostra la card: preferenze, se la scheda ha giorni della settimana, se il telefono lascia notificare. */
data class RemindersCardState(
    val settings: ReminderSettings = ReminderSettings(),
    val planHasWeekdays: Boolean = true,
    val notificationsAllowed: Boolean = true,
)

internal interface RemindersActions {
    fun onEnabled(enabled: Boolean)
    fun onEveningEnabled(enabled: Boolean)
    fun onPickMorning()
    fun onPickEvening()
    fun onOpenSettings()
}

private enum class Picking { MORNING, EVENING }

/** Card collegata: legge il ViewModel, chiede il permesso quando si accende, apre il selettore dell'ora. */
@Composable
fun RemindersSection(viewModel: ReminderSettingsViewModel) {
    val settings by viewModel.reminders.collectAsState()
    val hasWeekdays by viewModel.planHasWeekdays.collectAsState()
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    // al ritorno dalle impostazioni del telefono lo stato del permesso si aggiorna
    LifecycleResumeEffect(Unit) {
        allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> allowed = granted }
    var picking by rememberSaveable { mutableStateOf<Picking?>(null) }

    RemindersCard(
        RemindersCardState(settings, hasWeekdays, allowed),
        object : RemindersActions {
            override fun onEnabled(enabled: Boolean) {
                viewModel.setRemindersEnabled(enabled)
                if (enabled && !allowed && Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            override fun onEveningEnabled(enabled: Boolean) = viewModel.setEveningEnabled(enabled)
            override fun onPickMorning() { picking = Picking.MORNING }
            override fun onPickEvening() { picking = Picking.EVENING }
            override fun onOpenSettings() {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        },
    )

    when (picking) {
        Picking.MORNING -> ReminderTimeSheet(
            "Promemoria del mattino", settings.morningMinute, "Il mattino deve venire prima della sera",
            onPick = viewModel::setMorningMinute, onDismiss = { picking = null },
        )
        Picking.EVENING -> ReminderTimeSheet(
            "Richiamo serale", settings.eveningMinute, "La sera deve venire dopo il mattino",
            onPick = viewModel::setEveningMinute, onDismiss = { picking = null },
        )
        null -> Unit
    }
}

/** Card senza stato, per l'app e per i preview. */
@Composable
internal fun RemindersCard(state: RemindersCardState, actions: RemindersActions) {
    val s = state.settings
    GlassCard(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        CardTitle("Promemoria", OrbTone.Fresh)
        ToggleRow("Avvisami nei giorni di allenamento", "Ti dico cosa tocca oggi", s.enabled, actions::onEnabled)
        if (s.enabled && !state.notificationsAllowed) {
            NoticeLine("Notifiche bloccate nelle impostazioni del telefono", "Apri", actions::onOpenSettings, error = true)
        }
        if (s.enabled && !state.planHasWeekdays) {
            NoticeLine("La tua scheda non ha giorni della settimana: i promemoria partono quando li assegni")
        }
        if (s.enabled) {
            TimeRow("Mattino", s.morningMinute, enabled = true, onClick = actions::onPickMorning)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ToggleRow("Richiamo serale", "Solo se non ti sei ancora allenato", s.eveningEnabled, actions::onEveningEnabled)
            TimeRow("Sera", s.eveningMinute, enabled = s.eveningEnabled, onClick = actions::onPickEvening)
        }
    }
}

internal fun formatMinute(minute: Int): String = "%02d:%02d".format(minute / 60, minute % 60)

@Composable
private fun ToggleRow(title: String, caption: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Size.minTouch).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        PlateauSwitch(checked, onCheckedChange = null)
    }
}

@Composable
private fun TimeRow(label: String, minute: Int, enabled: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Size.minTouch)
            .clickable(enabled = enabled, onClickLabel = "Cambia orario", role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = if (enabled) c.onSurface else c.onSurfaceVariant)
        Text(
            formatMinute(minute),
            Modifier.background(c.surfaceVariant, MaterialTheme.shapes.small).padding(horizontal = Spacing.md, vertical = Spacing.xs),
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) c.primary else c.onSurfaceVariant,
        )
    }
}

@Composable
private fun NoticeLine(text: String, action: String? = null, onAction: () -> Unit = {}, error: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            text, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (action != null) {
            TextButton(onClick = onAction) { Text(action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
        }
    }
}

/** Selettore dell'ora in un foglio: [onPick] restituisce false se l'orario non va bene (mattino dopo la sera). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimeSheet(title: String, minute: Int, rejectedMessage: String, onPick: (Int) -> Boolean, onDismiss: () -> Unit) {
    val picker = rememberTimePickerState(initialHour = minute / 60, initialMinute = minute % 60, is24Hour = true)
    var rejected by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    FilterSheet(title = title, onDismiss = onDismiss) {
        // campo ore:minuti compatto (24 h): il foglio resta basso e "Fatto" sempre visibile
        TimeInput(
            picker,
            modifier = Modifier.align(Alignment.CenterHorizontally),
            colors = TimePickerDefaults.colors(
                timeSelectorSelectedContainerColor = c.primary.copy(alpha = 0.16f),
                timeSelectorSelectedContentColor = c.primary,
                timeSelectorUnselectedContainerColor = c.surfaceVariant,
                timeSelectorUnselectedContentColor = c.onSurface,
            ),
        )
        if (rejected) Text(rejectedMessage, style = MaterialTheme.typography.bodySmall, color = c.error)
        PlateauButton(
            "Fatto",
            onClick = { if (onPick(picker.hour * 60 + picker.minute)) onDismiss() else rejected = true },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

internal val NoReminderActions = object : RemindersActions {
    override fun onEnabled(enabled: Boolean) {}
    override fun onEveningEnabled(enabled: Boolean) {}
    override fun onPickMorning() {}
    override fun onPickEvening() {}
    override fun onOpenSettings() {}
}

@Composable
private fun RemindersStates() = Column(
    Modifier.background(MaterialTheme.colorScheme.background).padding(Spacing.lg),
    verticalArrangement = Arrangement.spacedBy(Spacing.md),
) {
    RemindersCard(RemindersCardState(notificationsAllowed = false), NoReminderActions)
    RemindersCard(RemindersCardState(planHasWeekdays = false, settings = ReminderSettings(eveningEnabled = false)), NoReminderActions)
    RemindersCard(RemindersCardState(settings = ReminderSettings(enabled = false)), NoReminderActions)
}

@Preview(name = "Promemoria · chiaro", widthDp = 380, heightDp = 900)
@Composable
private fun RemindersLight() = PlateauTheme(darkTheme = false) { RemindersStates() }

@Preview(name = "Promemoria · scuro", widthDp = 380, heightDp = 900)
@Composable
private fun RemindersDark() = PlateauTheme(darkTheme = true) { RemindersStates() }
