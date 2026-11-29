package com.plateau.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.domain.model.GoalType
import com.plateau.app.ui.theme.PlateauTheme

/**
 * Obiettivo a due posizioni: Volume (BULK) e Definizione (CUT). Con MAINTENANCE nessuna è selezionata;
 * lo stato selezionato ha anche l'icona di spunta (non solo il colore).
 */
@Composable
fun GoalToggle(selected: GoalType, onSelect: (GoalType) -> Unit, modifier: Modifier = Modifier) {
    // Pillola di vetro del brand: Volume o Definizione (mantenimento = nessuna delle due)
    val options = listOf(GoalType.BULK to "Volume", GoalType.CUT to "Definizione")
    SegmentedPill(
        options = options.map { it.second },
        selectedIndex = options.indexOfFirst { it.first == selected },
        onSelect = { i -> onSelect(options[i].first) },
        modifier = modifier,
    )
}

@Preview(name = "Obiettivo scuro")
@Composable
private fun GoalToggleDark() = PlateauTheme(darkTheme = true) { GoalToggle(GoalType.BULK, {}) }

@Preview(name = "Obiettivo chiaro")
@Composable
private fun GoalToggleLight() = PlateauTheme(darkTheme = false) { GoalToggle(GoalType.MAINTENANCE, {}) }
