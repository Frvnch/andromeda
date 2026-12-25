package dev.couchplay.shared.model

import dev.couchplay.shared.data.sources.JellyfinProvider
import dev.couchplay.shared.data.sources.StremioAddonProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SubtitleLanguageFilterTest {

    @Test
    fun allowsAllRequiredEnglishAndFrenchCodesAndLabels() {
        val allowedInputs = listOf(
            "en" to null,
            "eng" to null,
            "en-US" to null,
            "en_GB" to null,
            "en-CA" to null,
            "en-AU" to null,
            "und" to "English",
            "" to "English (SDH)",
            "und" to "Anglais (Forced)",
            "fr" to null,
            "fre" to null,
            "fra" to null,
            "fr-FR" to null,
            "fr-CA" to null,
            "fr_QC" to null,
            "und" to "French",
            "" to "Français",
            "" to "Francais",
            "" to "Québécois",
            "" to "Quebecois",
            "und" to "VFF",
            "und" to "VFQ Forced",
            "und" to "Sub_English_CC",
            // NFD decomposed Unicode strings (common on macOS)
            "und" to "Franc\u0327ais",
            "und" to "Que\u0301be\u0301cois",
        )

        for ((lang, label) in allowedInputs) {
            assertTrue(
                SubtitleLanguageFilter.isAllowedSubtitleLanguage(language = lang, label = label),
                "Expected allowed for language='$lang', label='$label'",
            )
        }
    }

    @Test
    fun rejectsNonEnglishNonFrenchAndUnknownTracksWithoutFalsePositives() {
        val rejectedInputs = listOf(
            "es" to "Spanish",
            "spa" to "Español (Latino)",
            "ko" to "Korean",
            "kor" to "한국어",
            "vi" to "Vietnamese",
            "vie" to "Tiếng Việt",
            "de" to "German",
            "deu" to "Deutsch",
            "pt" to "Portuguese",
            "pob" to "Portuguese (BR)",
            "ar" to "Arabic",
            "ja" to "Japanese",
            "zh" to "Chinese",
            "it" to "Italian",
            "ru" to "Russian",
            "fry" to "Frisian",
            "est" to "Estonian",
            "und" to "",
            "" to "",
            null to null,
            "und" to "Track 1",
            "und" to "Forced",
            // False-positive traps
            "und" to "En español",
            "spa" to "Spanish (from English)",
            "kor" to "Korean [English CC]",
            "und" to "Frenchie",
            "und" to "NonEnglish",
        )

        for ((lang, label) in rejectedInputs) {
            assertFalse(
                SubtitleLanguageFilter.isAllowedSubtitleLanguage(language = lang, label = label),
                "Expected rejected for language='$lang', label='$label'",
            )
            assertNull(SubtitleLanguageFilter.classifySubtitleTrack(language = lang, label = label))
        }
    }

    @Test
    fun formatsCleanLabelsAndSortsEnglishThenFrenchInRequiredVariantOrder() {
        val tracks = listOf(
            SubtitleTrackOption("1", "es", "Spanish", "https://subs.test/es.vtt"),
            SubtitleTrackOption("2", "kor", "Korean", "https://subs.test/ko.vtt"),
            SubtitleTrackOption("3", "vie", "Vietnamese", "https://subs.test/vi.vtt"),
            SubtitleTrackOption("4", "und", "Track 4", "https://subs.test/unk.vtt"),
            SubtitleTrackOption("5", "fra", "Français SDH", "https://subs.test/fr-sdh.vtt"),
            SubtitleTrackOption("6", "fre", "French (Forced)", "https://subs.test/fr-forced.vtt"),
            SubtitleTrackOption("7", "fr-CA", "Québécois", "https://subs.test/fr-ca.vtt"),
            SubtitleTrackOption("8", "fr", "VFF", "https://subs.test/fr.vtt"),
            SubtitleTrackOption("9", "en-GB", "English CC", "https://subs.test/en-sdh.vtt"),
            SubtitleTrackOption("10", "eng", "English Forced", "https://subs.test/en-forced.vtt"),
            SubtitleTrackOption("11", "en-US", "English", "https://subs.test/en.vtt"),
        )

        val result = SubtitleLanguageFilter.filterAndSortExternalSubtitles(tracks)
        assertEquals(
            listOf(
                "English",
                "English (Forced)",
                "English (SDH)",
                "French",
                "French (Canada)",
                "French (Forced)",
                "French (SDH)",
            ),
            result.map { it.label },
        )
    }

    @Test
    fun deduplicatesAndCapsExcessiveExternalSubtitlesWhilePreservingVariants() {
        val manyTracks = buildList {
            // 6 English standard + 1 duplicate URL + 1 Forced + 1 SDH
            for (i in 1..6) {
                add(SubtitleTrackOption("en_$i", "eng", "English", "https://subs.test/en_$i.srt"))
            }
            add(SubtitleTrackOption("en_dup", "eng", "English", "https://subs.test/en_1.srt"))
            add(SubtitleTrackOption("en_forced", "eng", "English Forced", "https://subs.test/en_forced.srt"))
            add(SubtitleTrackOption("en_sdh", "en-US", "English SDH", "https://subs.test/en_sdh.srt"))
            // Disallowed noise
            add(SubtitleTrackOption("spa_1", "spa", "Spanish", "https://subs.test/spa.srt"))
            add(SubtitleTrackOption("vie_1", "vie", "Vietnamese", "https://subs.test/vie.srt"))
            // 5 French standard + 1 VFQ
            for (i in 1..5) {
                add(SubtitleTrackOption("fr_$i", "fre", "French", "https://subs.test/fr_$i.srt"))
            }
            add(SubtitleTrackOption("fr_ca", "fre", "VFQ", "https://subs.test/fr_ca.srt"))
        }

        val filtered = SubtitleLanguageFilter.filterAndSortExternalSubtitles(manyTracks)
        assertEquals(
            listOf(
                "English",
                "English #2",
                "English #3",
                "English (Forced)",
                "English (SDH)",
                "French",
                "French #2",
                "French #3",
                "French (Canada)",
            ),
            filtered.map { it.label },
        )
        assertEquals(filtered.size, filtered.map { it.url }.distinct().size)
    }

    @Test
    fun stremioAndJellyfinParsersStrictlyFilterNonEnFrSubtitles() {
        val stremio = StremioAddonProvider("strem_sub", "OpenSubtitles v3", "https://opensubtitles-v3.strem.io")
        val subJson = """
            {
              "subtitles": [
                {"lang": "spa", "url": "https://os.test/es.srt"},
                {"lang": "kor", "url": "https://os.test/ko.srt"},
                {"lang": "vie", "url": "https://os.test/vi.srt"},
                {"lang": "fre", "label": "French (Forced)", "url": "https://os.test/fr-f.srt"},
                {"lang": "fr-CA", "url": "https://os.test/fr-ca.srt"},
                {"lang": "eng", "url": "https://os.test/en.srt"},
                {"lang": "eng", "url": "https://os.test/en.srt"}
              ]
            }
        """.trimIndent()
        val parsed = stremio.parseSubtitlesJson(subJson)
        assertEquals(listOf("English", "French (Canada)", "French (Forced)"), parsed.map { it.label })

        val jellyfin = JellyfinProvider("jf_test", "Jellyfin", "https://jf.test", "u1", "tok")
        val jfJson = """
            {
              "MediaSources": [
                {
                  "Id": "ms_1",
                  "MediaStreams": [
                    {"Type": "Subtitle", "Index": 1, "Language": "spa", "DisplayTitle": "Spanish"},
                    {"Type": "Subtitle", "Index": 2, "Language": "kor", "DisplayTitle": "Korean"},
                    {"Type": "Subtitle", "Index": 3, "Language": "eng", "DisplayTitle": "English", "IsForced": true},
                    {"Type": "Subtitle", "Index": 4, "Language": "fra", "DisplayTitle": "Français"}
                  ]
                }
              ]
            }
        """.trimIndent()
        val jfSubs = jellyfin.parsePlaybackInfoSubtitles(jfJson, "item_1")
        assertEquals(2, jfSubs.size)
        assertEquals("English (Forced)", jfSubs[0].label)
        assertEquals("Français", jfSubs[1].label)
    }

    @Test
    fun preferredTextLanguagesNeverAllowsNonEnFr() {
        assertEquals("fr", SubtitleLanguageFilter.preferredTextLanguagesFor("fre").first())
        assertEquals("fr", SubtitleLanguageFilter.preferredTextLanguagesFor("fr-CA").first())
        assertEquals("en", SubtitleLanguageFilter.preferredTextLanguagesFor("eng").first())
        assertEquals("en", SubtitleLanguageFilter.preferredTextLanguagesFor("spa").first())
        assertEquals("en", SubtitleLanguageFilter.preferredTextLanguagesFor("kor").first())
        assertEquals("en", SubtitleLanguageFilter.preferredTextLanguagesFor(null).first())
    }

    @Test
    fun mixedEmbeddedAndExternalDisambiguationKeepsCleanLabels() {
        val enStd = assertNotNull(SubtitleLanguageFilter.classifySubtitleTrack("eng"))
        val enForced = assertNotNull(SubtitleLanguageFilter.classifySubtitleTrack("eng", isForcedFlag = true))
        val frCa = assertNotNull(SubtitleLanguageFilter.classifySubtitleTrack("fr-CA"))
        val labels = SubtitleLanguageFilter.formatDisambiguatedLabels(
            listOf(
                enStd to false,
                enStd to true,
                enStd to true,
                enForced to false,
                frCa to false,
            ),
        )
        assertEquals(
            listOf(
                "English",
                "English · External",
                "English · External #2",
                "English (Forced)",
                "French (Canada)",
            ),
            labels,
        )
    }

    @Test
    fun resolveStartupSubtitleModeDistinguishesExplicitOffFromAutoForced() {
        assertEquals(StartupSubtitleMode.EXPLICIT_OFF, SubtitleLanguageFilter.resolveStartupSubtitleMode("explicit_off"))
        assertEquals(StartupSubtitleMode.AUTO_FORCED_ONLY, SubtitleLanguageFilter.resolveStartupSubtitleMode("off"))
        assertEquals(StartupSubtitleMode.AUTO_FORCED_ONLY, SubtitleLanguageFilter.resolveStartupSubtitleMode("none"))
        assertEquals(StartupSubtitleMode.AUTO_FORCED_ONLY, SubtitleLanguageFilter.resolveStartupSubtitleMode(""))
        assertEquals(StartupSubtitleMode.AUTO_FORCED_ONLY, SubtitleLanguageFilter.resolveStartupSubtitleMode(null))
        assertEquals(StartupSubtitleMode.AUTO_FORCED_ONLY, SubtitleLanguageFilter.resolveStartupSubtitleMode("auto_forced"))
        assertEquals(StartupSubtitleMode.EXPLICIT_LANGUAGE, SubtitleLanguageFilter.resolveStartupSubtitleMode("en"))
        assertEquals(StartupSubtitleMode.EXPLICIT_LANGUAGE, SubtitleLanguageFilter.resolveStartupSubtitleMode("fr-CA"))
    }

    @Test
    fun pickStartupSubtitleTrackAutoSelectsMatchingForcedAndRespectsExplicitOff() {
        data class Track(
            val id: String,
            val lang: String?,
            val label: String?,
            val forced: Boolean = false,
            val sdh: Boolean = false,
            val external: Boolean = false,
        )

        val tracksWithForced = listOf(
            Track("en_full", "eng", "English"),
            Track("en_forced_ext", "eng", "English (Forced)", forced = true, external = true),
            Track("en_forced_emb", "eng", "English (Forced)", forced = true, external = false),
            Track("fr_full", "fra", "Français"),
            Track("fr_forced", "fre", "Français Forcé"),
            Track("fr_ca_forced", "fr-CA", "Québécois (Forced)", forced = true),
        )

        // Default ("off"): auto-selects embedded EN forced over external EN forced
        assertEquals(
            "en_forced_emb",
            SubtitleLanguageFilter.pickStartupSubtitleTrack(
                tracks = tracksWithForced,
                preferredSubLang = "off",
                preferredAudioOrAppLang = "en",
                languageOf = { it.lang },
                labelOf = { it.label },
                isForcedFlagOf = { it.forced },
                isSdhFlagOf = { it.sdh },
                isExternalOf = { it.external },
            )?.id,
        )

        // French ("fr") picks French forced detected from label text
        assertEquals(
            "fr_forced",
            SubtitleLanguageFilter.pickStartupSubtitleTrack(
                tracks = tracksWithForced,
                preferredSubLang = "off",
                preferredAudioOrAppLang = "fr",
                languageOf = { it.lang },
                labelOf = { it.label },
                isForcedFlagOf = { it.forced },
                isSdhFlagOf = { it.sdh },
                isExternalOf = { it.external },
            )?.id,
        )

        // Canadian French prefers fr-CA forced track
        assertEquals(
            "fr_ca_forced",
            SubtitleLanguageFilter.pickStartupSubtitleTrack(
                tracks = tracksWithForced,
                preferredSubLang = "off",
                preferredAudioOrAppLang = "fr-CA",
                languageOf = { it.lang },
                labelOf = { it.label },
                isForcedFlagOf = { it.forced },
                isSdhFlagOf = { it.sdh },
                isExternalOf = { it.external },
            )?.id,
        )

        // Explicit manual Off never auto-enables forced subtitles
        assertNull(
            SubtitleLanguageFilter.pickStartupSubtitleTrack(
                tracks = tracksWithForced,
                preferredSubLang = "explicit_off",
                preferredAudioOrAppLang = "en",
                languageOf = { it.lang },
                labelOf = { it.label },
                isForcedFlagOf = { it.forced },
                isSdhFlagOf = { it.sdh },
                isExternalOf = { it.external },
            ),
        )

        // Explicit language ("en") selects full dialogue track over forced track
        assertEquals(
            "en_full",
            SubtitleLanguageFilter.pickStartupSubtitleTrack(
                tracks = tracksWithForced,
                preferredSubLang = "en",
                preferredAudioOrAppLang = "en",
                languageOf = { it.lang },
                labelOf = { it.label },
                isForcedFlagOf = { it.forced },
                isSdhFlagOf = { it.sdh },
                isExternalOf = { it.external },
            )?.id,
        )

        // Without any forced track, AUTO_FORCED_ONLY keeps subtitles OFF
        val fullOnly = listOf(
            Track("en_full", "eng", "English"),
            Track("en_sdh", "eng", "English (SDH)", sdh = true),
            Track("fr_full", "fra", "Français"),
        )
        assertNull(
            SubtitleLanguageFilter.pickStartupSubtitleTrack(
                tracks = fullOnly,
                preferredSubLang = "off",
                preferredAudioOrAppLang = "en",
                languageOf = { it.lang },
                labelOf = { it.label },
                isForcedFlagOf = { it.forced },
                isSdhFlagOf = { it.sdh },
                isExternalOf = { it.external },
            ),
        )
    }
}
