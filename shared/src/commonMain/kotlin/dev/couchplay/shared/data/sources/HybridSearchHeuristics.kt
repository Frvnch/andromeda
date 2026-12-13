package dev.couchplay.shared.data.sources

import dev.couchplay.shared.model.MediaItem
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin Multiplatform heuristics for Hybrid AI Search triggers.
 * Ensures fast TMDB live search handles exact titles at zero cost, while explicit submit
 * automatically engages Gemini AI Search for natural-language/similarity prompts or
 * misspelled queries that yield empty/weak TMDB matches.
 */
object HybridSearchHeuristics {

    private val discoveryKeywords = setOf(
        // English
        "like",
        "similar",
        "scifi",
        "best",
        "recommend",
        "recommended",
        "recommendations",
        "vibe",
        "vibes",
        "mood",
        // French (accent-folded)
        "comme",
        "similaire",
        "similaires",
        "meilleur",
        "meilleurs",
        "meilleure",
        "meilleures",
        "recommande",
        "recommandes",
        "recommandation",
        "recommandations",
        "conseille",
        "ressemble",
    )

    private val discoveryPhrases = listOf(
        // English
        "sci-fi",
        "sci fi",
        "movies about",
        "movie about",
        "shows about",
        "show about",
        "series about",
        "movies where",
        "movie where",
        "show where",
        "film where",
        "something like",
        "feel good",
        "mind bending",
        "space movie",
        "space movies",
        // French (accent-folded)
        "films sur",
        "film sur",
        "series sur",
        "serie sur",
        "films ou",
        "film ou",
        "du genre",
        "dans le genre",
        "film d espace",
        "films d espace",
        "film d'espace",
        "films d'espace",
    )

    /**
     * True when the submitted query looks like a natural-language, vibe, plot, or
     * similarity discovery prompt (4+ words or EN/FR recommendation/discovery terms).
     */
    fun isNaturalLanguageOrDiscoveryQuery(query: String): Boolean {
        val trimmed = query.trim()
        if (trimmed.length < 2) return false
        val folded = foldAccentsLower(trimmed)
        val tokens = tokenizeWords(folded)
        if (tokens.size >= 4) return true
        if (tokens.any { it in discoveryKeywords }) return true
        val normalizedSpaces = folded.replace(Regex("\\s+"), " ")
        if (discoveryPhrases.any { phrase -> normalizedSpaces.contains(phrase) }) return true
        return false
    }

    /**
     * True when TMDB/provider search returned 0 results or only weak matches that do not
     * closely resemble the submitted query (typical of misspellings like "Intrestelar").
     */
    fun areTmdbResultsWeakForQuery(query: String, results: List<MediaItem>): Boolean {
        val normQuery = compactAlphaNum(query)
        if (normQuery.length < 2) return false
        if (results.isEmpty()) return true

        val queryWords = tokenizeWords(foldAccentsLower(query)).filter { it.length >= 3 }
        var bestSimilarity = 0.0

        for (item in results.take(3)) {
            val normTitle = compactAlphaNum(item.title)
            if (normTitle.isEmpty()) continue

            // Strong direct match (exact, prefix, or substring) -> TMDB already nailed it
            if (normTitle == normQuery || normTitle.startsWith(normQuery) || normTitle.contains(normQuery)) {
                return false
            }

            // Strong word overlap on multi-word queries
            if (queryWords.isNotEmpty()) {
                val titleWords = tokenizeWords(foldAccentsLower(item.title)).toSet()
                val matchedWords = queryWords.count { qw -> titleWords.any { tw -> tw == qw || tw.startsWith(qw) } }
                if (matchedWords * 2 >= queryWords.size && matchedWords >= 1 && queryWords.size >= 2) {
                    return false
                }
            }

            val sim = normalizedLevenshteinSimilarity(normQuery, normTitle)
            if (sim > bestSimilarity) bestSimilarity = sim
        }

        // Only treat as weak if none of the top results closely match the query
        return bestSimilarity < 0.72
    }

    fun shouldTriggerAutoAiOnSubmit(query: String, tmdbResults: List<MediaItem>): Boolean {
        val trimmed = query.trim()
        if (trimmed.length !in 2..160) return false
        return isNaturalLanguageOrDiscoveryQuery(trimmed) || areTmdbResultsWeakForQuery(trimmed, tmdbResults)
    }

    internal fun foldAccentsLower(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw.lowercase()) {
            sb.append(
                when (ch) {
                    'à', 'á', 'â', 'ã', 'ä', 'å' -> 'a'
                    'ç' -> 'c'
                    'è', 'é', 'ê', 'ë' -> 'e'
                    'ì', 'í', 'î', 'ï' -> 'i'
                    'ñ' -> 'n'
                    'ò', 'ó', 'ô', 'õ', 'ö' -> 'o'
                    'ù', 'ú', 'û', 'ü' -> 'u'
                    'ý', 'ÿ' -> 'y'
                    'œ' -> {
                        sb.append('o')
                        'e'
                    }
                    'æ' -> {
                        sb.append('a')
                        'e'
                    }
                    else -> ch
                },
            )
        }
        return sb.toString()
    }

    private fun tokenizeWords(foldedLower: String): List<String> =
        foldedLower
            .split(Regex("[^a-z0-9]+"))
            .filter { it.isNotBlank() }

    private fun compactAlphaNum(raw: String): String =
        foldAccentsLower(raw).replace(Regex("[^a-z0-9]"), "")

    internal fun normalizedLevenshteinSimilarity(a: String, b: String): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1.0
        val dist = levenshteinDistance(a, b)
        return (1.0 - dist.toDouble() / maxLen.toDouble()).coerceIn(0.0, 1.0)
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost,
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}
