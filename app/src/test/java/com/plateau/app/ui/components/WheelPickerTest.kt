package com.plateau.app.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WheelPickerTest {
    @get:Rule val compose = createComposeRule()

    private val minutes = (0..55 step 5).toList()

    @Test
    fun nearestIndexExact() {
        assertEquals(3, nearestIndex(minutes, 15))
    }

    @Test
    fun nearestIndexBetweenStepsRoundsToNearest() {
        assertEquals(minutes.indexOf(5), nearestIndex(minutes, 7))
        assertEquals(minutes.indexOf(10), nearestIndex(minutes, 8))
    }

    @Test
    fun nearestIndexOutsideRangeClamps() {
        val years = (1930..2012).toList()
        assertEquals(0, nearestIndex(years, 1890))
        assertEquals(years.lastIndex, nearestIndex(years, 2100))
    }

    @Test
    fun swipeChangesValue() {
        var got = -1
        compose.setContent {
            PlateauTheme {
                var sel by remember { mutableIntStateOf(5) }
                WheelPicker((0..9).toList(), sel, onSelected = { got = it; sel = it }, label = "Ore")
            }
        }
        val row = with(compose.density) { Size.wheelRow.toPx() }
        compose.onNodeWithContentDescription("Ore").performTouchInput {
            swipeUp(startY = centerY, endY = centerY - row, durationMillis = 800)
        }
        compose.waitForIdle()
        assertEquals(6, got)
    }

    @Test
    fun swipeBackReturnsToStart() {
        var got = -1
        compose.setContent {
            PlateauTheme {
                var sel by remember { mutableIntStateOf(5) }
                WheelPicker((0..9).toList(), sel, onSelected = { got = it; sel = it }, label = "Ore")
            }
        }
        val row = with(compose.density) { Size.wheelRow.toPx() }
        compose.onNodeWithContentDescription("Ore").performTouchInput { swipeUp(startY = centerY, endY = centerY - row, durationMillis = 800) }
        compose.waitForIdle()
        assertEquals(6, got)
        compose.onNodeWithContentDescription("Ore").performTouchInput { swipeDown(startY = centerY, endY = centerY + row, durationMillis = 800) }
        compose.waitForIdle()
        assertEquals(5, got)
    }

    @Test
    fun birthYearOutsideRangeIsReportedAsShown() {
        var got = -1
        compose.setContent { PlateauTheme { BirthYearWheel(2014, 1930..2012, 2026, { got = it }) } }
        compose.waitForIdle()
        assertEquals(2012, got)
    }
}
