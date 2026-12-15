package com.plateau.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import org.robolectric.RobolectricTestRunner
import com.plateau.app.ui.theme.PlateauTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(RobolectricTestRunner::class)
class VolumeBarsTest {
    @get:Rule val compose = createComposeRule()

    /** Cambiando muscolo la selezione è un nuovo stato: un tocco deve aggiornare quello nuovo, non il vecchio. */
    @Test fun tap_afterSelectionStateChanges_updatesNewState() {
        var muscle by mutableStateOf("chest")
        compose.setContent {
            PlateauTheme {
                val selected = remember(muscle) { mutableIntStateOf(3) }
                Column {
                    VolumeBars(
                        values = listOf(0.4f, 0.6f, 0.8f, 1f),
                        highlight = 3,
                        labels = listOf("a", "b", "c", "d"),
                        selected = selected.intValue,
                        onSelect = { selected.intValue = it },
                        descriptions = listOf("w0", "w1", "w2", "w3"),
                    )
                    Text("$muscle=${selected.intValue}")
                }
            }
        }
        muscle = "back"
        compose.waitForIdle()
        compose.onNodeWithContentDescription("w0").performTouchInput { click(center) }
        compose.onNodeWithText("back=0").assertExists()
    }
}
