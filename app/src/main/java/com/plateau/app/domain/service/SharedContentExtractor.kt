package com.plateau.app.domain.service

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat

sealed interface SharedContent {
    data class Text(val text: String) : SharedContent
    data class Stream(val uri: Uri) : SharedContent
}

/** Contenuto condiviso con l'app (ACTION_SEND di testo o file, ACTION_VIEW di un file di testo). */
object SharedContentExtractor {
    fun extract(intent: Intent?): SharedContent? {
        intent ?: return null
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                if (!text.isNullOrBlank()) SharedContent.Text(text)
                else IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { SharedContent.Stream(it) }
            }
            Intent.ACTION_VIEW -> intent.data?.let { SharedContent.Stream(it) }
            else -> null
        }
    }
}
