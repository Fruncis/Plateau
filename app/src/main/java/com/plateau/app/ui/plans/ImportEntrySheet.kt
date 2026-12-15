package com.plateau.app.ui.plans

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.GlassTextField
import com.plateau.app.ui.components.MetricCard
import com.plateau.app.ui.components.OrbTone
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

/**
 * Foglio "Importa una scheda": la riga del file apre subito il selettore; il testo incollato si rivede con l'unica
 * azione piena. Gli errori di main (testo vuoto, file illeggibile) restano sotto il campo.
 */
@Composable
fun ImportEntrySheet(state: ImportEntryUiState, onFile: (android.net.Uri) -> Unit, onPaste: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(onFile) }
    FilterSheet(title = "Importa una scheda", onDismiss = onDismiss) {
        Text(
            "Giorni, esercizi, serie × ripetizioni, in qualsiasi forma. Prima di salvare rivedi tutto.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Molti .md arrivano come application/octet-stream.
        MetricCard(
            icon = PlateauIcons.Plan,
            tone = OrbTone.Ember,
            value = "Scegli un file",
            valueStyle = MaterialTheme.typography.titleMedium,
            caption = if (state.isWorking) "Lettura in corso…" else ".md o .txt dal telefono",
            onClick = if (state.isWorking) null else { { picker.launch(arrayOf("text/*", "application/octet-stream")) } },
        )
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            SectionLabel("Oppure incolla il testo")
            GlassTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = "Lunedì – Petto\nPanca piana 4x8 80kg\nCroci ai cavi 3x12",
                singleLine = false,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                modifier = Modifier.heightIn(min = Size.chartHeightCompact),
            )
            state.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        }
        PlateauButton(
            if (state.isWorking) "Lettura…" else "Rivedi la scheda",
            onClick = { onPaste(text) },
            enabled = text.isNotBlank() && !state.isWorking,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
