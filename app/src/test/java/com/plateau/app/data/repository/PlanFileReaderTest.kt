package com.plateau.app.data.repository

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.plateau.app.domain.service.ImportLimits
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

@RunWith(RobolectricTestRunner::class)
class PlanFileReaderTest {
    private val reader = PlanFileReader(ApplicationProvider.getApplicationContext())

    private fun file(bytes: ByteArray): Uri {
        val f = File.createTempFile("scheda", ".md").apply { writeBytes(bytes); deleteOnExit() }
        return Uri.fromFile(f)
    }

    @Test fun read_overLimit_returnsTooLarge() = runBlocking {
        var served = 0
        reader.open = {
            object : InputStream() {
                override fun read(): Int = if (served++ < 10 * ImportLimits.MAX_BYTES) 'a'.code else -1
            }
        }
        assertEquals(FileReadResult.TooLarge, reader.read(Uri.parse("content://x/y")))
        // letti al massimo limite + 1 byte, non tutto lo stream
        assertEquals(true, served <= ImportLimits.MAX_BYTES + 1)
    }

    @Test fun read_emptyFile_returnsEmpty() = runBlocking {
        assertEquals(FileReadResult.Empty, reader.read(file(ByteArray(0))))
    }

    @Test fun read_whitespaceOnly_returnsEmpty() = runBlocking {
        assertEquals(FileReadResult.Empty, reader.read(file(" \n\t \r\n".toByteArray())))
    }

    @Test fun read_unreadableUri_returnsUnreadable() = runBlocking {
        reader.open = { throw SecurityException("no permission") }
        assertEquals(FileReadResult.Unreadable, reader.read(Uri.parse("content://x/y")))
        reader.open = { throw IOException("gone") }
        assertEquals(FileReadResult.Unreadable, reader.read(Uri.parse("content://x/y")))
        reader.open = { null }
        assertEquals(FileReadResult.Unreadable, reader.read(Uri.parse("content://x/y")))
    }

    @Test fun read_validFile_returnsDecodedText() = runBlocking {
        val result = reader.read(file("## Lunedì\nPanca 4x8".toByteArray()))
        assertEquals(FileReadResult.Text("## Lunedì\nPanca 4x8"), result)
    }

    @Test fun read_streamWorks() = runBlocking {
        reader.open = { ByteArrayInputStream("Squat 5x5".toByteArray()) }
        assertEquals(FileReadResult.Text("Squat 5x5"), reader.read(Uri.parse("content://x/y")))
    }
}
