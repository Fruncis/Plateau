package com.plateau.app.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.plateau.app.ui.theme.PlateauTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MuscleCarouselTest {
    @get:Rule val compose = createComposeRule()

    private val slots = listOf(MuscleSlot("chest", "Petto", 12), MuscleSlot("shoulders", "Spalle", 6), MuscleSlot("triceps", "Tricipiti", 4))

    @Test
    fun tappingASideMuscleBringsItToTheCenter() {
        compose.setContent { PlateauTheme { MuscleCarousel(slots) } }
        compose.onNodeWithText("Petto").assertIsDisplayed()
        compose.onNodeWithContentDescription("Spalle, 6 serie").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Spalle").assertIsDisplayed()
        compose.onNodeWithText("6 SERIE").assertIsDisplayed()
    }
}
