package com.plateau.app.domain.service

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Limiti dell'import di testo (file e testo incollato o condiviso). */
object ImportLimits {
    /** 1 MiB. */
    const val MAX_BYTES = 1024 * 1024
    const val MAX_CHARS = MAX_BYTES
}

/** Decodifica i byte di un file di testo: BOM UTF-8/UTF-16, poi UTF-8 rigoroso, poi Windows-1252. */
object TextDecoder {
    private val windows1252: Charset = Charset.forName("windows-1252")

    fun decode(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        fun b(i: Int) = bytes.getOrNull(i)?.toInt()?.and(0xFF)
        return when {
            b(0) == 0xEF && b(1) == 0xBB && b(2) == 0xBF -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            b(0) == 0xFF && b(1) == 0xFE -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            b(0) == 0xFE && b(1) == 0xFF -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> strictUtf8(bytes) ?: String(bytes, windows1252)
        }
    }

    private fun strictUtf8(bytes: ByteArray): String? = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (e: CharacterCodingException) {
        null
    }
}
