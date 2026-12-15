package com.plateau.app.ui.photo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.plateau.app.domain.body.CaptureCheck
import com.plateau.app.domain.body.CheckStatus
import com.plateau.app.ui.photo.capture.CheckOverlay
import com.plateau.app.ui.theme.PlateauTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CheckOverlayTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun tappingIconShowsTooltip() {
        compose.setContent {
            PlateauTheme {
                CheckOverlay(listOf(CaptureCheck("shadows", "Niente ombre dure", CheckStatus.WARN, "Bordi duri sul 14% del corpo")))
            }
        }
        compose.onNodeWithContentDescription("Niente ombre dure", substring = true).performClick()
        compose.onNodeWithText("Bordi duri sul 14% del corpo").assertIsDisplayed()
    }
}
