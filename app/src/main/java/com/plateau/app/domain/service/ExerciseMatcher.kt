package com.plateau.app.domain.service

import com.plateau.app.data.local.entity.Exercise
import kotlinx.serialization.json.Json
import java.text.Normalizer
import java.util.Locale

sealed interface MatchResult {
    data class Exact(val exercise: Exercise) : MatchResult
    data class Fuzzy(val exercise: Exercise, val confidence: Double) : MatchResult
    data class Ambiguous(val candidates: List<Exercise>) : MatchResult
    data class None(val suggestions: List<Exercise>) : MatchResult
}

/** Soglie dell'associazione automatica: oltre queste la riga resta da risolvere con suggerimenti. */
object MatcherThresholds {
    /** Distanza di edit massima accettata: max(1, lunghezza / [EDIT_DISTANCE_DIVISOR]). */
    const val EDIT_DISTANCE_DIVISOR = 5
    const val MIN_CONFIDENCE = 0.7
    /** Confidenza della regola "tutti i token del nome sono nell'input". */
    const val TOKEN_RULE_CONFIDENCE = 0.8
    const val MAX_SUGGESTIONS = 3
    /** Oltre questa lunghezza l'input non è un nome di esercizio: si confronta solo il prefisso. */
    const val MAX_COMPARED_LENGTH = 60
}

/** Associa un nome scritto dall'utente a un esercizio del catalogo (nome o alias, IT/EN). */
object ExerciseMatcher {
    private val json = Json { ignoreUnknownKeys = true }
    private val diacritics = Regex("\\p{Mn}+")
    private val nonAlnum = Regex("[^a-z0-9]+")

    fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed.replace(diacritics, "").replace(nonAlnum, " ").trim()
    }

    private fun names(exercise: Exercise): List<String> {
        val aliases = try {
            json.decodeFromString<List<String>>(exercise.aliases)
        } catch (e: Exception) {
            emptyList()
        }
        return (listOf(exercise.name) + aliases).map(::normalize).filter { it.isNotEmpty() }.distinct()
    }

    /** Catalogo con nomi e alias già normalizzati: da riusare quando si associano molte righe. */
    class CatalogIndex internal constructor(internal val entries: List<Pair<Exercise, List<String>>>)

    fun index(catalog: List<Exercise>): CatalogIndex = CatalogIndex(catalog.map { it to names(it) })

    fun match(input: String, catalog: List<Exercise>): MatchResult = match(input, index(catalog))

    fun match(input: String, index: CatalogIndex): MatchResult {
        val normalized = normalize(input.take(MatcherThresholds.MAX_COMPARED_LENGTH * 4))
            .take(MatcherThresholds.MAX_COMPARED_LENGTH).trim()
        if (normalized.isEmpty()) return MatchResult.None(emptyList())
        val indexed = index.entries

        indexed.firstOrNull { (_, names) -> normalized in names }?.let { return MatchResult.Exact(it.first) }

        // Regola dei token: tutti i token di un nome (o alias) compaiono nell'input.
        val inputTokens = normalized.split(' ').toSet()
        val tokenHits = indexed.mapNotNull { (exercise, names) ->
            names.filter { name -> name.split(' ').all { it in inputTokens } }
                .maxOfOrNull { it.split(' ').size }
                ?.let { exercise to it }
        }
        if (tokenHits.isNotEmpty()) {
            val best = tokenHits.maxOf { it.second }
            val top = tokenHits.filter { it.second == best }.map { it.first }
            return if (top.size == 1) MatchResult.Fuzzy(top.single(), MatcherThresholds.TOKEN_RULE_CONFIDENCE)
            else MatchResult.Ambiguous(top)
        }

        // Distanza di Levenshtein sul nome o alias più vicino.
        val scored = indexed.map { (exercise, names) ->
            val (distance, length) = names.map { levenshtein(normalized, it) to maxOf(normalized.length, it.length) }
                .minBy { it.first }
            Scored(exercise, distance, 1.0 - distance.toDouble() / length)
        }.sortedWith(compareBy({ it.distance }, { it.exercise.id }))
        val threshold = maxOf(1, normalized.length / MatcherThresholds.EDIT_DISTANCE_DIVISOR)
        val accepted = scored.filter { it.distance <= threshold && it.confidence >= MatcherThresholds.MIN_CONFIDENCE }
        if (accepted.isNotEmpty()) {
            val minDistance = accepted.first().distance
            val tied = accepted.filter { it.distance == minDistance }
            return if (tied.size == 1) MatchResult.Fuzzy(tied.single().exercise, tied.single().confidence)
            else MatchResult.Ambiguous(tied.map { it.exercise })
        }
        return MatchResult.None(scored.take(MatcherThresholds.MAX_SUGGESTIONS).map { it.exercise })
    }

    private data class Scored(val exercise: Exercise, val distance: Int, val confidence: Double)

    internal fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
            }
            val t = prev; prev = curr; curr = t
        }
        return prev[b.length]
    }
}
