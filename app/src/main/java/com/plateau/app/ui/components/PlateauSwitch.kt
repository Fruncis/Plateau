package com.plateau.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Spacing

/**
 * Interruttore acceso/spento: binario arancio (`primary`) quando acceso, vetro quando spento.
 * Con [onCheckedChange] null lo gestisce la riga che lo contiene (tutta la riga è toccabile).
 */
@Composable
fun PlateauSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = MaterialTheme.colorScheme
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedTrackColor = c.primary,
            checkedThumbColor = c.onPrimary,
            checkedBorderColor = c.primary,
            uncheckedTrackColor = c.surfaceVariant,
            uncheckedThumbColor = c.onSurfaceVariant,
            uncheckedBorderColor = c.outline,
        ),
    )
}

@Composable
private fun SwitchSamples() = Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    PlateauSwitch(true, {})
    PlateauSwitch(false, {})
    PlateauSwitch(true, {}, enabled = false)
}

@Preview(name = "Interruttore · chiaro")
@Composable
private fun SwitchLight() = PlateauTheme(darkTheme = false) { SwitchSamples() }

@Preview(name = "Interruttore · scuro")
@Composable
private fun SwitchDark() = PlateauTheme(darkTheme = true) { SwitchSamples() }
