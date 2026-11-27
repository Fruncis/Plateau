package com.plateau.app.ui.discover

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.ui.theme.Spacing

/** Scelta del giorno e della prescrizione per aggiungere un esercizio alla scheda attiva. */
@Composable
fun AddToPlanSheet(
    exercise: Exercise,
    days: List<PlanDayOption>,
    defaults: AddToPlanDefaults,
    onDismiss: () -> Unit,
    onConfirm: (planDayId: String, sets: Int, repsMin: Int, repsMax: Int, restSec: Int) -> Unit
) {
    var day by remember { mutableStateOf(days.firstOrNull()?.planDayId) }
    var sets by remember { mutableStateOf(defaults.sets.toString()) }
    var min by remember { mutableStateOf(defaults.repsMin.toString()) }
    var max by remember { mutableStateOf(defaults.repsMax.toString()) }
    var rest by remember { mutableStateOf(defaults.restSec.toString()) }
    val s = sets.toIntOrNull(); val a = min.toIntOrNull(); val b = max.toIntOrNull(); val r = rest.toIntOrNull()
    val valid = day != null && s != null && s >= 1 && a != null && b != null && a in 1..b && r != null && r >= 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Aggiungi ${exercise.name}") },
        confirmButton = { TextButton(onClick = { onConfirm(day!!, s!!, a!!, b!!, r!!) }, enabled = valid) { Text("Aggiungi") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text("Giorno", style = MaterialTheme.typography.labelMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    days.forEach { d -> FilterChip(selected = day == d.planDayId, onClick = { day = d.planDayId }, label = { Text(d.label) }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Num("Serie", sets, Modifier.weight(1f)) { sets = it }
                    Num("Rip. min", min, Modifier.weight(1f)) { min = it }
                    Num("Rip. max", max, Modifier.weight(1f)) { max = it }
                }
                Num("Recupero (s)", rest, Modifier) { rest = it }
            }
        }
    )
}

@Composable
private fun Num(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) = OutlinedTextField(
    value = value,
    onValueChange = { onChange(it.filter(Char::isDigit).take(4)) },
    label = { Text(label) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    modifier = modifier
)
