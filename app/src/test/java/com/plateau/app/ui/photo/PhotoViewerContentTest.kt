package com.plateau.app.ui.photo

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.plateau.app.data.local.entity.BodyPhoto
import com.plateau.app.data.repository.PhotoReport
import com.plateau.app.domain.body.CapturePose
import com.plateau.app.ui.photo.gallery.ViewerContent
import com.plateau.app.ui.theme.PlateauTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhotoViewerContentTest {
    @get:Rule val compose = createComposeRule()

    private val photos = listOf(PhotoReport(BodyPhoto("s1", 1_000L, "side", "/s1.jpg", 0.9, "BULK"), null))

    @Test
    fun retakeCarriesThePhotoPose() {
        var got: Pair<String, CapturePose>? = null
        compose.setContent {
            PlateauTheme {
                ViewerContent(photos, "s1", busy = false, error = null, onBack = {}, onRetake = { id, pose -> got = id to pose },
                    onPickFromGallery = {}, onDelete = {}, onDismissError = {}, openReplace = true)
            }
        }
        compose.onNodeWithText("Scatta adesso").performClick()
        assertEquals("s1" to CapturePose.SIDE, got)
    }

    @Test
    fun missingPhotoGoesBack() {
        var back = false
        compose.setContent {
            PlateauTheme {
                ViewerContent(photos, "gone", busy = false, error = null, onBack = { back = true }, onRetake = { _, _ -> },
                    onPickFromGallery = {}, onDelete = {}, onDismissError = {})
            }
        }
        compose.waitForIdle()
        assertTrue(back)
    }
}
