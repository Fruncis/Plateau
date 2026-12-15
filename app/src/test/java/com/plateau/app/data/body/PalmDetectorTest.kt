package com.plateau.app.data.body

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PalmDetectorTest {
    @Test
    fun detectAfterCloseDoesNotReopenTheModel() {
        val detector = PalmDetector(ApplicationProvider.getApplicationContext())
        detector.close()
        // un fotogramma ancora in analisi dopo la chiusura: nessun riconoscitore nuovo (qui MediaPipe non c'è e lancerebbe)
        assertEquals(PalmDetector.Result(false, 0f, null), detector.detect(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)))
    }
}
