package com.plateau.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.ui.theme.NumberLarge
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

/** Valore numerico con − e +, pensato per la palestra: bersagli da 44 dp, numero grande a cifre tabulari. */
@Composable
fun Stepper(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
    minusEnabled: Boolean = true,
    plusEnabled: Boolean = true
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            FilledTonalIconButton(onClick = onMinus, enabled = minusEnabled) {
                Icon(Icons.Filled.Remove, contentDescription = "Diminuisci $label")
            }
            Text(value, style = NumberLarge, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = Size.minTouch))
            FilledTonalIconButton(onClick = onPlus, enabled = plusEnabled) {
                Icon(Icons.Filled.Add, contentDescription = "Aumenta $label")
            }
        }
    }
}

@Preview(name = "Stepper scuro")
@Composable
private fun StepperDark() = PlateauTheme(darkTheme = true) { Stepper("Ripetizioni", "8", {}, {}) }

@Preview(name = "Stepper chiaro")
@Composable
private fun StepperLight() = PlateauTheme(darkTheme = false) { Stepper("Peso", "62,5", {}, {}) }
