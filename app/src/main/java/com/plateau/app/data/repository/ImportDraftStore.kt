package com.plateau.app.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Testo da importare in attesa di revisione: un file in cacheDir/import/<uuid>.txt identificato da un id.
 * La rotta di navigazione porta solo l'id; il file sopravvive alla morte del processo e viene cancellato
 * a fine import, all'annullamento o dopo 24 ore ([purgeOlderThan] all'avvio).
 */
@Singleton
class ImportDraftStore @Inject constructor(@ApplicationContext private val context: Context) {

    private val dir: File get() = File(context.cacheDir, DIR).apply { mkdirs() }

    suspend fun put(text: String): String = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        File(dir, "$id.txt").writeText(text, Charsets.UTF_8)
        id
    }

    suspend fun get(importId: String): String? = withContext(Dispatchers.IO) {
        fileFor(importId)?.takeIf { it.isFile }?.readText(Charsets.UTF_8)
    }

    suspend fun clear(importId: String) {
        withContext(Dispatchers.IO) { fileFor(importId)?.delete() }
    }

    suspend fun purgeOlderThan(ageMillis: Long, now: Long = System.currentTimeMillis()) {
        withContext(Dispatchers.IO) {
            dir.listFiles()?.filter { it.isFile && now - it.lastModified() > ageMillis }?.forEach { it.delete() }
        }
    }

    /** Solo id generati da [put] (UUID): niente percorsi o "../". */
    private fun fileFor(importId: String): File? =
        if (ID_PATTERN.matches(importId)) File(dir, "$importId.txt") else null

    companion object {
        const val DIR = "import"
        const val MAX_AGE_MS = 24L * 60 * 60 * 1000
        private val ID_PATTERN = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
    }
}
