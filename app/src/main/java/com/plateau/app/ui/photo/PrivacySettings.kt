package com.plateau.app.ui.photo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.theme.Spacing

internal const val PRIVACY_TEXT =
    "Le foto restano solo su questo telefono, nella memoria privata dell'app: non vanno in galleria, non finiscono " +
        "nel backup e l'analisi avviene sul dispositivo, senza invio a server. Puoi eliminarle tutte in qualsiasi momento."

/** Consenso prima del primo uso: cosa viene salvato, dove, come eliminarlo. */
@Composable
fun ConsentContent(onAccept: () -> Unit, onCancel: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        Text("Prima di iniziare", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Salviamo le foto che scatti (frontale, laterale, dorsale), il punteggio di qualità e le misure stimate per regione.",
            style = MaterialTheme.typography.bodyLarge
        )
        Text(PRIVACY_TEXT, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PlateauButton("Accetto, continua", onClick = onAccept, modifier = Modifier.fillMaxWidth())
        TextButton(onClick = onCancel) { Text("Non ora") }
    }
}

/** Impostazioni privacy della schermata Foto: eliminazione completa con conferma. */
@Composable
fun PrivacySettings(photoCount: Int, onDeleteAll: () -> Unit) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text("Privacy", style = MaterialTheme.typography.titleMedium)
            Text(PRIVACY_TEXT, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { confirm = true }, enabled = photoCount > 0) { Text("Elimina tutte le foto") }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Eliminare tutte le foto?") },
            text = { Text("Verranno eliminate $photoCount foto e le loro analisi. Non si può annullare.") },
            confirmButton = { TextButton(onClick = { confirm = false; onDeleteAll() }) { Text("Elimina") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Annulla") } }
        )
    }
}
