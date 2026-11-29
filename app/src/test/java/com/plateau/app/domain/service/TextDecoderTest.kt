package com.plateau.app.domain.service

import org.junit.Assert.assertEquals
import org.junit.Test

class TextDecoderTest {
    @Test fun decode_utf8WithBom_stripsBom() =
        assertEquals("Panca è", TextDecoder.decode(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "Panca è".toByteArray()))

    @Test fun decode_utf8WithoutBom() = assertEquals("Lunedì àèì", TextDecoder.decode("Lunedì àèì".toByteArray()))

    @Test fun decode_windows1252Accents() =
        assertEquals("àè", TextDecoder.decode(byteArrayOf(0xE0.toByte(), 0xE8.toByte())))

    @Test fun decode_utf16LeAndBeBom() {
        assertEquals("Ciao è", TextDecoder.decode(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "Ciao è".toByteArray(Charsets.UTF_16LE)))
        assertEquals("Ciao è", TextDecoder.decode(byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + "Ciao è".toByteArray(Charsets.UTF_16BE)))
    }

    @Test fun decode_emptyBytes_isEmptyString() = assertEquals("", TextDecoder.decode(ByteArray(0)))
}
