package com.plateau.app.ui.plans

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

/** Foglio "Importa scheda": scegli un file di testo o incolla il testo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportEntrySheet(state: ImportEntryUiState, onFile: (android.net.Uri) -> Unit, onPaste: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(onFile) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text("Importa una scheda", style = MaterialTheme.typography.titleLarge)
            Text(
                "File .md o .txt con una struttura qualsiasi: giorni, esercizi, serie × ripetizioni. Prima di salvare potrai rivedere tutto.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // Molti .md arrivano come application/octet-stream.
            OutlinedButton(onClick = { picker.launch(arrayOf("text/*", "application/octet-stream")) }, enabled = !state.isWorking, modifier = Modifier.fillMaxWidth()) {
                Text("Scegli file")
            }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Oppure incolla il testo") },
                modifier = Modifier.fillMaxWidth().heightIn(min = Size.chartHeightCompact)
            )
            OutlinedButton(onClick = { onPaste(text) }, enabled = !state.isWorking, modifier = Modifier.fillMaxWidth()) { Text("Usa il testo incollato") }
            state.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
        }
    }
}
