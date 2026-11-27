package com.plateau.app.data.repository

import android.content.Context
import android.net.Uri
import com.plateau.app.domain.service.ImportLimits
import com.plateau.app.domain.service.TextDecoder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject

sealed interface FileReadResult {
    data class Text(val content: String) : FileReadResult
    data object TooLarge : FileReadResult
    data object Empty : FileReadResult
    data object Unreadable : FileReadResult
}

/** Legge un file scelto con il selettore di sistema (SAF) senza caricare più di [ImportLimits.MAX_BYTES] + 1 byte. */
class PlanFileReader @Inject constructor(@ApplicationContext private val context: Context) {

    /** Apertura dello stream, sostituibile nei test. */
    internal var open: (Uri) -> InputStream? = { context.contentResolver.openInputStream(it) }

    suspend fun read(uri: Uri): FileReadResult = withContext(Dispatchers.IO) {
        try {
            val bytes = open(uri)?.use { readLimited(it, ImportLimits.MAX_BYTES + 1) } ?: return@withContext FileReadResult.Unreadable
            when {
                bytes.size > ImportLimits.MAX_BYTES -> FileReadResult.TooLarge
                else -> {
                    val text = TextDecoder.decode(bytes)
                    if (text.isBlank()) FileReadResult.Empty else FileReadResult.Text(text)
                }
            }
        } catch (e: SecurityException) {
            FileReadResult.Unreadable
        } catch (e: IOException) {
            FileReadResult.Unreadable
        } catch (e: IllegalArgumentException) {
            FileReadResult.Unreadable
        }
    }

    private fun readLimited(stream: InputStream, max: Int): ByteArray {
        val buffer = ByteArray(8 * 1024)
        val out = java.io.ByteArrayOutputStream()
        while (out.size() < max) {
            val n = stream.read(buffer, 0, minOf(buffer.size, max - out.size()))
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }
}
