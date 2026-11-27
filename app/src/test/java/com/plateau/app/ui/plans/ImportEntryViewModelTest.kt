package com.plateau.app.ui.plans

import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.plateau.app.MainThreadRule
import com.plateau.app.awaitValue
import com.plateau.app.data.repository.ImportDraftStore
import com.plateau.app.data.repository.PlanFileReader
import com.plateau.app.domain.service.ImportLimits
import com.plateau.app.domain.service.SharedContent
import com.plateau.app.domain.service.SharedContentExtractor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

@RunWith(RobolectricTestRunner::class)
class ImportEntryViewModelTest {
    @get:Rule val main = MainThreadRule()
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val reader = PlanFileReader(context)
    private val store = ImportDraftStore(context)
    private val uri = Uri.parse("content://test/file.md")

    private fun vm() = ImportEntryViewModel(reader, store)

    private suspend fun errorOf(v: ImportEntryViewModel) = v.uiState.awaitValue { it.error != null && !it.isWorking }.error

    @Test fun fileTooLarge_showsError() = runBlocking {
        reader.open = { object : InputStream() { override fun read() = 'a'.code } }
        val v = vm(); v.onFilePicked(uri)
        assertEquals("Il file supera 1 MB", errorOf(v))
    }

    @Test fun emptyFile_showsError() = runBlocking {
        reader.open = { ByteArrayInputStream(ByteArray(0)) }
        val v = vm(); v.onFilePicked(uri)
        assertEquals("Il file è vuoto", errorOf(v))
    }

    @Test fun unreadableFile_showsError() = runBlocking {
        reader.open = { throw IOException() }
        val v = vm(); v.onFilePicked(uri)
        assertEquals("Impossibile leggere il file", errorOf(v))
    }

    @Test fun pastedText_blank_isRejected() = runBlocking {
        val v = vm(); v.onPastedText("   ")
        assertNotNull(errorOf(v))
    }

    @Test fun pastedText_overLimit_isRejected() = runBlocking {
        val v = vm(); v.onPastedText("x".repeat(ImportLimits.MAX_CHARS + 1))
        assertEquals("Il testo supera 1 MB", errorOf(v))
    }

    @Test fun validText_storesDraftAndEmitsNavigateEvent() = runBlocking {
        val v = vm()
        v.onPastedText("## Lunedì\nPanca 4x8")
        val event = withTimeout(5_000) { v.events.first() } as ImportEntryEvent.NavigateToReview
        assertEquals("## Lunedì\nPanca 4x8", store.get(event.importId))
        // un secondo collettore (es. dopo una rotazione) non riceve di nuovo l'evento
        assertNull(withTimeoutOrNull(300) { v.events.first() })
    }

    @Test fun extract_sendTextIntent_returnsText() {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Squat 5x5")
        assertEquals(SharedContent.Text("Squat 5x5"), SharedContentExtractor.extract(intent))
    }

    @Test fun extract_sendStreamIntent_returnsUri() {
        val intent = Intent(Intent.ACTION_SEND).setType("text/markdown").putExtra(Intent.EXTRA_STREAM, uri)
        assertEquals(SharedContent.Stream(uri), SharedContentExtractor.extract(intent))
    }

    @Test fun extract_otherAction_returnsNull() {
        assertNull(SharedContentExtractor.extract(Intent(Intent.ACTION_MAIN)))
        assertNull(SharedContentExtractor.extract(null))
    }
}
