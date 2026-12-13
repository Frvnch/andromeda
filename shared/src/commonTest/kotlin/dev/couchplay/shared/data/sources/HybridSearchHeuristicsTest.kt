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

        // Missing letters in "Interstellar" returning unrelated lookalike movies -> MUST trigger AI
        assertTrue(
            HybridSearchHeuristics.areTmdbResultsWeakForQuery(
                "Interstlar",
                listOf(
                    movie("Interstate", "tmdb:101"),
                    movie("Interstate 60", "tmdb:102"),
                    movie("Interstella 5555", "tmdb:103"),
                ),
            ),
        )
        assertTrue(
            HybridSearchHeuristics.areTmdbResultsWeakForQuery(
                "Interselar",
                listOf(
                    movie("Internal Affairs", "tmdb:104"),
                    movie("Interstate", "tmdb:101"),
                ),
            ),
        )
        assertTrue(
            HybridSearchHeuristics.areTmdbResultsWeakForQuery(
                "Incption",
                listOf(movie("Inaction", "tmdb:105")),
            ),
        )

        // Missing letters when the intended movie IS already in the top 3 -> DO NOT waste an AI call
        assertFalse(
            HybridSearchHeuristics.areTmdbResultsWeakForQuery(
                "Interstlar",
                listOf(movie("Interstellar", "tmdb:157336")),
            ),
        )
        assertFalse(
            HybridSearchHeuristics.areTmdbResultsWeakForQuery(
                "Interstelar",
                listOf(movie("Interstellar", "tmdb:157336")),
            ),
        )

        // Two-word typo where only 1 word matches an unrelated movie -> MUST trigger AI
        assertTrue(
            HybridSearchHeuristics.areTmdbResultsWeakForQuery(
                "Dark Knigt",
                listOf(
                    movie("Dark Shadows", "tmdb:201"),
                    movie("Dark Matter", "tmdb:202"),
                ),
            ),
        )
        assertTrue(
            HybridSearchHeuristics.areTmdbResultsWeakForQuery(
                "Breaking Bda",
                listOf(movie("Breaking In", "tmdb:203")),
            ),
        )

        // Two-word typo when the intended movie IS already in the top 3 -> DO NOT trigger AI
        assertFalse(
            HybridSearchHeuristics.areTmdbResultsWeakForQuery(
                "Dark Knigt",
                listOf(movie("The Dark Knight", "tmdb:155")),
            ),
        )

        // Exact / prefix / word-boundary hits -> strong match, DO NOT trigger AI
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
        // French localized titles (with or without accents) -> strong match, DO NOT trigger AI
        assertFalse(
            HybridSearchHeuristics.areTmdbResultsWeakForQuery(
                "Interstellaire",
                listOf(movie("Interstellaire", "tmdb:157336")),
            ),
        )
        assertFalse(
            HybridSearchHeuristics.areTmdbResultsWeakForQuery(
                "Les Evades",
                listOf(movie("Les Évadés", "tmdb:278")),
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

        // Idle post-typing auto-AI never fires on 2-char prefixes, but fires on >= 3 char typos
        assertFalse(
            HybridSearchHeuristics.shouldAutoTriggerAiAfterTyping("In", emptyList()),
        )
        assertTrue(
            HybridSearchHeuristics.shouldAutoTriggerAiAfterTyping(
                "Interstlar",
                listOf(movie("Interstate 60", "tmdb:102")),
            ),
        )
        assertFalse(
            HybridSearchHeuristics.shouldAutoTriggerAiAfterTyping(
                "Interstellar",
                listOf(movie("Interstellar", "tmdb:157336")),
            ),
        )
    }
}
