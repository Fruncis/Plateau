package com.plateau.app.ui.photo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.domain.body.BodyProfile
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.GlassTextField
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.SectionLabel
import com.plateau.app.ui.components.SegmentedPill
import com.plateau.app.ui.components.it
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Spacing

private val SexLabels = listOf("Uomo", "Donna")

/** Pannello "I tuoi dati": altezza, peso, anno di nascita e sesso, precompilati dal [profile] se c'è. */
@Composable
fun ProfileSheet(
    profile: BodyProfile?,
    currentYear: Int,
    saveError: String?,
    onSave: (heightCm: Double, weightKg: Double, birthYear: Int, sexMale: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    FilterSheet(title = "I tuoi dati", onDismiss = onDismiss) {
        ProfileSheetContent(profile, currentYear, saveError, onSave)
    }
}

/** Il contenuto del pannello, senza la finestra a scomparsa (così si può mostrare in anteprima). */
@Composable
internal fun ProfileSheetContent(
    profile: BodyProfile?,
    currentYear: Int,
    saveError: String?,
    onSave: (heightCm: Double, weightKg: Double, birthYear: Int, sexMale: Boolean) -> Unit,
) {
    var height by remember { mutableStateOf(profile?.heightCm?.it().orEmpty()) }
    var weight by remember { mutableStateOf(profile?.weightKg?.it().orEmpty()) }
    var birthYear by remember { mutableStateOf(profile?.birthYear?.toString().orEmpty()) }
    var male by remember { mutableStateOf(profile?.sexMale ?: true) }
    // l'errore di un campo compare solo dopo che lo si è toccato, o dopo aver premuto Salva
    var heightTouched by remember { mutableStateOf(false) }
    var weightTouched by remember { mutableStateOf(false) }
    var yearTouched by remember { mutableStateOf(false) }

    val input = parseProfileInput(height, weight, birthYear, currentYear)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        Field("Altezza (cm)", height, { height = it; heightTouched = true }, "180", KeyboardType.Number, input.heightError.takeIf { heightTouched })
        Field("Peso (kg)", weight, { weight = it; weightTouched = true }, "72,5", KeyboardType.Decimal, input.weightError.takeIf { weightTouched })
        Field("Anno di nascita", birthYear, { birthYear = it; yearTouched = true }, "1995", KeyboardType.Number, input.birthYearError.takeIf { yearTouched })
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SectionLabel("Sesso")
            SegmentedPill(SexLabels, if (male) 0 else 1, onSelect = { male = it == 0 })
        }
        Text(
            "Servono solo per stimare grasso e FFMI. Restano sul telefono.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (saveError != null) {
            Text(saveError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        PlateauButton(
            text = "Salva",
            enabled = input.isValid,
            onClick = {
                val h = input.heightCm
                val w = input.weightKg
                val y = input.birthYear
                if (h != null && w != null && y != null) onSave(h, w, y, male)
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType,
    error: String?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SectionLabel(label)
        GlassTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
        )
        if (error != null) {
            Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = Spacing.xs))
        }
    }
}

private val SampleProfile = BodyProfile(180.0, 72.5, 1995, true)

@Preview(name = "Dati · scuro", widthDp = 380)
@Composable
private fun ProfileSheetDarkPreview() = PlateauTheme(darkTheme = true) {
    Column(Modifier.padding(Spacing.lg)) { ProfileSheetContent(SampleProfile, 2026, null) { _, _, _, _ -> } }
}

@Preview(name = "Dati · chiaro", widthDp = 380)
@Composable
private fun ProfileSheetLightPreview() = PlateauTheme(darkTheme = false) {
    Column(Modifier.padding(Spacing.lg)) { ProfileSheetContent(null, 2026, "Non sono riuscito a salvare. Riprova.") { _, _, _, _ -> } }
}
