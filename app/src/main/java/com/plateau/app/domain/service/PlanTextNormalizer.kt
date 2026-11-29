package com.plateau.app.domain.service

data class TextLine(val number: Int, val text: String, val isHeading: Boolean)

/**
 * Prima fase dell'import: trasforma testo libero (Markdown, testo semplice, tabelle) in righe pulite.
 * Ogni regola lavora in tempo lineare sulla riga (nessuna regex con quantificatori annidati).
 */
object PlanTextNormalizer {
    private val lineBreak = Regex("\r\n|\r|\n")
    private val headingMarker = Regex("^#{1,6}\\s*")
    private val bullet = Regex("^(?:[-*•+]\\s+|\\d{1,3}[.)]\\s+)")
    private val link = Regex("\\[([^\\]\\n]{0,200})]\\([^)\\n]{0,500}\\)")
    private val emphasis = Regex("\\*\\*|__|`")
    private val singleEmphasis = Regex("(?<![\\w*])[*_](?=\\S)|(?<=\\S)[*_](?![\\w*])")
    private val tableSeparator = Regex("^\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?$")
    private val spaces = Regex("[ \\t]+")
    private val digit = Regex("\\d")

    fun normalize(raw: String): List<TextLine> {
        if (raw.isBlank()) return emptyList()
        val rawLines = raw.removePrefix("﻿").split(lineBreak)
        val result = mutableListOf<TextLine>()
        var i = 0
        while (i < rawLines.size) {
            val number = i + 1
            var line = cleanChars(rawLines[i]).trim()
            val nextIsSeparator = rawLines.getOrNull(i + 1)?.let { tableSeparator.matches(cleanChars(it).trim()) } == true
            i++
            if (line.isEmpty()) continue
            if (line.startsWith("|")) {
                // Riga di separazione o di intestazione (seguita dal separatore): scartata.
                if (tableSeparator.matches(line) || nextIsSeparator) continue
                line = line.trim('|').split('|').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
                line = stripInline(line)
                if (line.isNotEmpty()) result += TextLine(number, line, isHeading = false)
                continue
            }
            var heading = false
            if (line.startsWith("#")) {
                heading = true
                line = line.replaceFirst(headingMarker, "")
            }
            line = line.replaceFirst(bullet, "")
            line = stripInline(line)
            if (!heading && line.endsWith(":") && !digit.containsMatchIn(line)) heading = true
            if (heading) line = line.trimEnd(':', ' ')
            if (line.isNotEmpty()) result += TextLine(number, line, heading)
        }
        return result
    }

    internal fun cleanChars(line: String): String = buildString(line.length) {
        for (c in line) {
            append(
                when (c) {
                    ' ', ' ', ' ', '\t' -> ' '
                    '–', '—', '−' -> '-'
                    '×' -> 'x'
                    '’', '‘' -> '\''
                    '“', '”' -> '"'
                    else -> c
                }
            )
        }
    }

    private fun stripInline(line: String): String =
        line.replace(link, "$1").replace(emphasis, "").replace(singleEmphasis, "").replace(spaces, " ").trim()
}
