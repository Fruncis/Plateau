package com.plateau.app.domain.service

import com.plateau.app.data.local.entity.Exercise
import com.plateau.app.domain.model.ImportWarning
import com.plateau.app.domain.model.ImportedDay
import com.plateau.app.domain.model.ImportedItem
import com.plateau.app.domain.model.ImportedPlanDraft
import com.plateau.app.domain.model.MatchStatus

/**
 * Pipeline di import di una scheda: normalizza → segmenta in giorni → parsa ogni riga → associa al catalogo
 * → completa i campi mancanti. Non lancia eccezioni su input arbitrario: le righe non capite diventano avvisi.
 */
object PlanImportParser {
    const val DEFAULT_SETS = 3
    const val DEFAULT_REPS_MIN = 8
    const val DEFAULT_REPS_MAX = 12

    fun parse(text: String, catalog: List<Exercise>): ImportedPlanDraft {
        val lines = PlanTextNormalizer.normalize(text)
        val (preamble, rawDays) = DaySegmenter.split(lines)
        val index = ExerciseMatcher.index(catalog)
        val cache = HashMap<String, com.plateau.app.domain.service.MatchResult>()
        val notes = mutableListOf<String>()
        val warnings = mutableListOf<ImportWarning>()
        val suggestedName = (preamble.firstOrNull { it.isHeading } ?: preamble.firstOrNull { !looksLikeNote(it.text) })
            ?.text?.take(MAX_NAME)

        preamble.filter { it.text != suggestedName }.forEach { line ->
            when (val r = ExerciseLineParser.parse(line.text)) {
                is LineResult.Note -> notes += r.text
                else -> if (!line.isHeading) notes += line.text
            }
        }

        val days = rawDays.map { raw ->
            val items = mutableListOf<ImportedItem>()
            for (line in raw.lines) {
                if (line.isHeading) {
                    notes += line.text
                    continue
                }
                when (val r = ExerciseLineParser.parse(line.text)) {
                    is LineResult.Note -> notes += r.text
                    is LineResult.Unparsed -> warnings += ImportWarning.UnparsedLine(line.number, line.text.take(MAX_WARNING))
                    is LineResult.Exercise -> {
                        val match = cache.getOrPut(ExerciseMatcher.normalize(r.parsed.rawName)) {
                            ExerciseMatcher.match(r.parsed.rawName, index)
                        }
                        val item = toItem(r.parsed, match)
                        if (item.usedDefaults) warnings += ImportWarning.DefaultsApplied(item.rawName)
                        items += item
                    }
                }
            }
            ImportedDay(raw.label.take(MAX_NAME), raw.weekdays, items)
        }.filter { it.items.isNotEmpty() || it.weekdays.isNotEmpty() }

        return ImportedPlanDraft(suggestedName, days, notes, warnings)
    }

    private fun looksLikeNote(text: String) = ExerciseLineParser.parse(text) is LineResult.Note

    private fun toItem(parsed: ParsedExerciseLine, match: com.plateau.app.domain.service.MatchResult): ImportedItem {
        val (exercise, status, candidates) = when (match) {
            is com.plateau.app.domain.service.MatchResult.Exact -> Triple(match.exercise, MatchStatus.EXACT, emptyList())
            is com.plateau.app.domain.service.MatchResult.Fuzzy -> Triple(match.exercise, MatchStatus.FUZZY, emptyList())
            is com.plateau.app.domain.service.MatchResult.Ambiguous -> Triple(null, MatchStatus.AMBIGUOUS, match.candidates)
            is com.plateau.app.domain.service.MatchResult.None -> Triple(null, MatchStatus.UNRESOLVED, match.suggestions)
        }
        val missingSets = parsed.sets == null
        val missingReps = parsed.repsMin == null && !parsed.isAmrap && parsed.durationSec == null
        val noteParts = listOfNotNull(
            parsed.supersetGroup?.let { "Superset $it" },
            if (parsed.isAmrap) "AMRAP" else null,
            parsed.durationSec?.let { "Durata $it s" },
            parsed.rpe?.let { "RPE ${formatNumber(it)}" }
        )
        val repsMin = when {
            parsed.durationSec != null || parsed.isAmrap -> 1
            else -> parsed.repsMin ?: DEFAULT_REPS_MIN
        }
        val repsMax = when {
            parsed.durationSec != null -> 1
            parsed.isAmrap -> DEFAULT_REPS_MAX
            else -> parsed.repsMax ?: DEFAULT_REPS_MAX
        }
        val rest = parsed.restSec ?: exercise?.let { RestDefaults.restSec(it.isCompound) } ?: RestDefaults.UNKNOWN_SEC
        return ImportedItem(
            rawName = parsed.rawName.take(MAX_NAME),
            exercise = exercise,
            match = status,
            candidates = candidates,
            sets = parsed.sets ?: DEFAULT_SETS,
            repsMin = repsMin,
            repsMax = repsMax,
            weightKg = parsed.weightKg,
            restSec = rest,
            notes = noteParts.takeIf { it.isNotEmpty() }?.joinToString(" · "),
            usedDefaults = missingSets || missingReps
        )
    }

    private fun formatNumber(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString().replace('.', ',')

    private const val MAX_NAME = 120
    private const val MAX_WARNING = 200
}
