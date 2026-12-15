package com.plateau.app.ui.photo

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.plateau.app.domain.body.CapturePose
import com.plateau.app.domain.body.ShutterMode
import com.plateau.app.ui.photo.capture.CameraPermission
import com.plateau.app.ui.photo.capture.CaptureState
import com.plateau.app.ui.photo.capture.PhotoCaptureContent
import com.plateau.app.ui.theme.PlateauTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhotoCaptureContentTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun shootStaysEnabledDuringCountdown() {
        compose.setContent {
            PlateauTheme {
                PhotoCaptureContent(
                    CapturePose.FRONT, emptyList(), CaptureState.Countdown(3), ShutterMode.PALM, CameraPermission.Granted,
                    onBack = {}, onSwitchCamera = {}, switchLabel = "", onSelectPose = {}, onSelectMode = {}, onCancelCountdown = {},
                    onShoot = {}, onGallery = {}, onRetryPermission = {}, onDismissError = {},
                )
            }
        }
        compose.onNodeWithText("Scatta").assertIsEnabled()
    }
}
