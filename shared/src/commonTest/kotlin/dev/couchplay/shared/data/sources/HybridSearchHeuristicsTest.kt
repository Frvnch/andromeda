package dev.couchplay.shared.data.sources

import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HybridSearchHeuristicsTest {

    private fun movie(title: String, id: String = "tmdb:1") = MediaItem(
        id = id,
        sourceId = "src_tmdb",
        type = MediaType.MOVIE,
        title = title,
    )

    @Test
    fun detectsNaturalLanguageAndDiscoveryQueriesInEnglishAndFrench() {
        assertTrue(HybridSearchHeuristics.isNaturalLanguageOrDiscoveryQuery("sci-fi movies like Interstellar"))
        assertTrue(HybridSearchHeuristics.isNaturalLanguageOrDiscoveryQuery("film d'espace comme Dune"))
        assertTrue(HybridSearchHeuristics.isNaturalLanguageOrDiscoveryQuery("movie where guy is stuck on Mars"))
        assertTrue(HybridSearchHeuristics.isNaturalLanguageOrDiscoveryQuery("films sur les voyages spatiaux"))
        assertTrue(HybridSearchHeuristics.isNaturalLanguageOrDiscoveryQuery("best sci-fi"))
        assertTrue(HybridSearchHeuristics.isNaturalLanguageOrDiscoveryQuery("meilleurs films"))
        assertTrue(HybridSearchHeuristics.isNaturalLanguageOrDiscoveryQuery("recommande un thriller"))

        // Short exact titles must NOT be treated as natural language
        assertFalse(HybridSearchHeuristics.isNaturalLanguageOrDiscoveryQuery("Dune"))
        assertFalse(HybridSearchHeuristics.isNaturalLanguageOrDiscoveryQuery("Interstellar"))
        assertFalse(HybridSearchHeuristics.isNaturalLanguageOrDiscoveryQuery("Breaking Bad"))
        assertFalse(HybridSearchHeuristics.isNaturalLanguageOrDiscoveryQuery("The Dark Knight"))
    }

    @Test
    fun detectsEmptyOrWeakTmdbMatchesForTypoRecoveryWithoutOvertriggering() {
        // Zero results -> trigger AI typo recovery
        assertTrue(HybridSearchHeuristics.areTmdbResultsWeakForQuery("Intrestelar", emptyList()))

        // Unrelated weak hit -> trigger AI typo recovery
        assertTrue(
            HybridSearchHeuristics.areTmdbResultsWeakForQuery(
                "Intrestelar",
                listOf(movie("Interest Rate Wars", "tmdb:99")),
            ),
        )

        // Exact / prefix / contains hits -> strong match, DO NOT trigger AI
        assertFalse(
            HybridSearchHeuristics.areTmdbResultsWeakForQuery(
                "Interstellar",
                listOf(movie("Interstellar", "tmdb:157336")),
            ),
        )
        assertFalse(
            HybridSearchHeuristics.areTmdbResultsWeakForQuery(
                "Dune",
                listOf(movie("Dune: Part Two", "tmdb:693134")),
            ),
        )
        assertFalse(
            HybridSearchHeuristics.areTmdbResultsWeakForQuery(
                "Breaking Bad",
                listOf(movie("Breaking Bad", "tmdb:1396")),
            ),
        )
    }

    @Test
    fun shouldTriggerAutoAiCombinesRulesCleanly() {
        assertTrue(
            HybridSearchHeuristics.shouldTriggerAutoAiOnSubmit(
                "Intrestelar",
                emptyList(),
            ),
        )
        assertTrue(
            HybridSearchHeuristics.shouldTriggerAutoAiOnSubmit(
                "movies like Interstellar",
                listOf(movie("Interstellar")),
            ),
        )
        assertFalse(
            HybridSearchHeuristics.shouldTriggerAutoAiOnSubmit(
                "Interstellar",
                listOf(movie("Interstellar")),
            ),
        )
    }
}
