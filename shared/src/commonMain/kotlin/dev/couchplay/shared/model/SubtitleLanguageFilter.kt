package dev.couchplay.shared.model

enum class AllowedSubtitleLanguage(
    val sortRank: Int,
    val displayName: String,
    val canonicalCode: String,
) {
    ENGLISH(sortRank = 0, displayName = "English", canonicalCode = "en"),
    FRENCH(sortRank = 1, displayName = "French", canonicalCode = "fr"),
}

enum class StartupSubtitleMode {
    EXPLICIT_LANGUAGE,
    AUTO_FORCED_ONLY,
    EXPLICIT_OFF,
}

data class ClassifiedSubtitle(
    val language: AllowedSubtitleLanguage,
    val isCanadian: Boolean = false,
    val isForced: Boolean = false,
    val isSdh: Boolean = false,
) {
    /**
     * Required sort order within each language group:
     * - English: standard (0) -> forced (1) -> SDH (2)
     * - French:  standard (0) -> Canadian (1) -> forced (2) -> SDH (3)
     */
    val variantSortRank: Int
        get() = when (language) {
            AllowedSubtitleLanguage.ENGLISH -> when {
                isSdh -> 2
                isForced -> 1
                else -> 0
            }
            AllowedSubtitleLanguage.FRENCH -> when {
                isSdh -> 3
                isForced -> 2
                isCanadian -> 1
                else -> 0
            }
        }

    val subSortRank: Int
        get() = when {
            isForced && isSdh -> 2
            isCanadian && (isForced || isSdh) -> 1
            else -> 0
        }

    val cleanLabel: String
        get() {
            val tags = buildList {
                if (language == AllowedSubtitleLanguage.FRENCH && isCanadian) add("Canada")
                if (isForced) add("Forced")
                if (isSdh) add("SDH")
            }
            return if (tags.isEmpty()) {
                language.displayName
            } else {
                "${language.displayName} (${tags.joinToString(" · ")})"
            }
        }
}

/**
 * Single shared English & French subtitle allowlist, classifier, clean labeler,
 * deduplicator, and sorter applied across every subtitle source in Andromeda.
 */
object SubtitleLanguageFilter {
    private val UNKNOWN_LANG_CODES = setOf(
        "",
        "und",
        "unk",
        "unknown",
        "none",
        "mul",
        "zxx",
        "mis",
        "qaa",
        "n/a",
        "na",
        "null",
    )

    private val ENGLISH_EXACT_CODES = setOf("en", "eng", "en-us", "en-gb", "en-ca", "en-au")
    private val FRENCH_EXACT_CODES = setOf("fr", "fre", "fra", "fr-fr", "fr-ca", "fr-qc")
    private val CANADIAN_FRENCH_CODES = setOf("fr-ca", "fr-qc", "fre-ca", "fra-ca", "fre-qc", "fra-qc")

    // Word boundaries using ASCII alphanumeric lookaround after accent-folding so both
    // Unicode NFC/NFD accented strings ("français", "québécois") and underscore-delimited
    // release tags ("Sub_English_SDH") match cleanly without false positives.
    private val ENGLISH_LABEL_REGEX = Regex("(?<![a-z0-9])(english|anglais)(?![a-z0-9])")
    private val FRENCH_LABEL_REGEX = Regex("(?<![a-z0-9])(french|francais|quebecois|quebecoise|vff|vfq)(?![a-z0-9])")
    private val CANADIAN_FRENCH_LABEL_REGEX = Regex(
        "(?<![a-z0-9])(canada|canadian|canadien|canadienne|quebec|quebecois|quebecoise|vfq|fr-ca|fr-qc)(?![a-z0-9])",
    )
    private val FORCED_EN_REGEX = Regex("(?<![a-z0-9])forced(?![a-z0-9])")
    private val FORCED_FR_REGEX = Regex("(?<![a-z0-9])(forced|force|forces|forcee|forcees)(?![a-z0-9])")
    private val SDH_REGEX = Regex(
        "(?<![a-z0-9])(sdh|cc|closed captions?|hearing impaired|hi|sme|malentendants?|sourds?)(?![a-z0-9])",
    )

    fun isAllowedSubtitleLanguage(track: SubtitleTrackOption): Boolean =
        classifySubtitleTrack(language = track.language, label = track.label) != null

    fun isAllowedSubtitleLanguage(
        language: String?,
        label: String? = null,
        title: String? = null,
    ): Boolean = classifySubtitleTrack(language = language, label = label, title = title) != null

    fun classifySubtitleTrack(
        language: String?,
        label: String? = null,
        title: String? = null,
        isForcedFlag: Boolean = false,
        isSdhFlag: Boolean = false,
    ): ClassifiedSubtitle? {
        val rawLang = language?.trim().orEmpty()
        val normalizedCode = normalizeCode(rawLang)

        val resolvedLang: AllowedSubtitleLanguage = if (normalizedCode !in UNKNOWN_LANG_CODES) {
            when {
                isEnglishCode(normalizedCode) -> AllowedSubtitleLanguage.ENGLISH
                isFrenchCode(normalizedCode) -> AllowedSubtitleLanguage.FRENCH
                // Some add-ons put the full language name ("English", "Français", "VFQ") in `lang`.
                ENGLISH_LABEL_REGEX.containsMatchIn(foldToAsciiLower(rawLang)) -> AllowedSubtitleLanguage.ENGLISH
                FRENCH_LABEL_REGEX.containsMatchIn(foldToAsciiLower(rawLang)) -> AllowedSubtitleLanguage.FRENCH
                // Explicit non-English / non-French language code (es, spa, kor, vie, de, pt, etc.)
                else -> return null
            }
        } else {
            // Language code missing or undetermined ("und"): inspect label / title only.
            classifyFromText(label, title) ?: return null
        }

        val combinedMeta = foldToAsciiLower(
            listOfNotNull(label, title)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString(" "),
        )

        val isCanadian = resolvedLang == AllowedSubtitleLanguage.FRENCH && (
            isCanadianFrenchCode(normalizedCode) ||
                isCanadianFrenchCode(normalizeCode(label.orEmpty())) ||
                isCanadianFrenchCode(normalizeCode(title.orEmpty())) ||
                CANADIAN_FRENCH_LABEL_REGEX.containsMatchIn(combinedMeta)
            )

        val isForced = isForcedFlag || when (resolvedLang) {
            AllowedSubtitleLanguage.ENGLISH -> FORCED_EN_REGEX.containsMatchIn(combinedMeta)
            AllowedSubtitleLanguage.FRENCH -> FORCED_FR_REGEX.containsMatchIn(combinedMeta)
        }

        val isSdh = isSdhFlag || SDH_REGEX.containsMatchIn(combinedMeta)

        return ClassifiedSubtitle(
            language = resolvedLang,
            isCanadian = isCanadian,
            isForced = isForced,
            isSdh = isSdh,
        )
    }

    /**
     * Filters external subtitles to English & French only, deduplicates identical entries,
     * sorts them as English (standard -> forced -> SDH) then French (standard -> Canadian -> forced -> SDH),
     * caps excessive duplicates per variant/language so TV D-pad scrolling stays short,
     * and assigns clean readable labels.
     */
    fun filterAndSortExternalSubtitles(
        tracks: List<SubtitleTrackOption>,
        maxStandardPerLanguage: Int = 3,
        maxVariantPerType: Int = 2,
        maxPerLanguage: Int = 6,
    ): List<SubtitleTrackOption> {
        if (tracks.isEmpty()) return emptyList()

        data class IndexedCandidate(
            val originalIndex: Int,
            val track: SubtitleTrackOption,
            val classified: ClassifiedSubtitle,
        )

        val seenUrls = HashSet<String>()
        val candidates = ArrayList<IndexedCandidate>()
        tracks.forEachIndexed { idx, track ->
            val trimmedUrl = track.url.trim()
            if (trimmedUrl.isEmpty()) return@forEachIndexed
            if (!seenUrls.add(trimmedUrl)) return@forEachIndexed
            val classified = classifySubtitleTrack(
                language = track.language,
                label = track.label,
            ) ?: return@forEachIndexed
            candidates.add(IndexedCandidate(idx, track.copy(url = trimmedUrl), classified))
        }

        val sorted = candidates.sortedWith(
            compareBy<IndexedCandidate>(
                { it.classified.language.sortRank },
                { it.classified.variantSortRank },
                { it.classified.subSortRank },
                { it.originalIndex },
            ),
        )

        // Cap per language while ensuring rare variants (Canadian / Forced / SDH) are never starved
        // by excessive standard tracks.
        val kept = ArrayList<IndexedCandidate>()
        for (lang in AllowedSubtitleLanguage.entries) {
            val langGroup = sorted.filter { it.classified.language == lang }
            if (langGroup.isEmpty()) continue

            val byVariant = LinkedHashMap<String, MutableList<IndexedCandidate>>()
            for (cand in langGroup) {
                val variantKey = cand.classified.cleanLabel
                val bucket = byVariant.getOrPut(variantKey) { ArrayList() }
                val cap = if (cand.classified.variantSortRank == 0) maxStandardPerLanguage else maxVariantPerType
                if (bucket.size < cap) {
                    bucket.add(cand)
                }
            }

            // Round-robin pass 1: keep at least 1 of every available variant first so Forced/SDH/Canada survive.
            val selectedForLang = ArrayList<IndexedCandidate>()
            val remaining = ArrayList<IndexedCandidate>()
            for ((_, bucket) in byVariant) {
                if (bucket.isNotEmpty() && selectedForLang.size < maxPerLanguage) {
                    selectedForLang.add(bucket[0])
                    if (bucket.size > 1) remaining.addAll(bucket.subList(1, bucket.size))
                }
            }
            for (extra in remaining) {
                if (selectedForLang.size >= maxPerLanguage) break
                selectedForLang.add(extra)
            }

            // Re-sort after selection to guarantee strict variant ordering.
            selectedForLang.sortWith(
                compareBy<IndexedCandidate>(
                    { it.classified.variantSortRank },
                    { it.classified.subSortRank },
                    { it.originalIndex },
                ),
            )
            kept.addAll(selectedForLang)
        }

        val labels = formatDisambiguatedLabels(kept.map { it.classified to false })
        return kept.mapIndexed { idx, cand ->
            val canonicalLang = if (cand.classified.language == AllowedSubtitleLanguage.FRENCH && cand.classified.isCanadian) {
                "fr-CA"
            } else {
                cand.classified.language.canonicalCode
            }
            cand.track.copy(
                language = canonicalLang,
                label = labels[idx],
            )
        }
    }

    /**
     * Generates clean, disambiguated labels for an already-sorted list of `(classified, isExternal)` items.
     */
    fun formatDisambiguatedLabels(items: List<Pair<ClassifiedSubtitle, Boolean>>): List<String> {
        val hasEmbedded = items.any { !it.second }
        val baseCounts = HashMap<String, Int>()
        return items.map { (classified, isExternal) ->
            val base = if (isExternal && hasEmbedded) {
                "${classified.cleanLabel} · External"
            } else {
                classified.cleanLabel
            }
            val n = (baseCounts[base] ?: 0) + 1
            baseCounts[base] = n
            if (n > 1) "$base #$n" else base
        }
    }

    /**
     * Resolves how playback should choose a subtitle track on startup:
     * - `"explicit_off"` -> never auto-enable subtitles (respects user's manual Off choice, Live, Watch Party guest).
     * - blank / `"off"` / `"none"` / `"auto_forced"` -> auto-enable matching Forced subtitle track only.
     * - any language code/name -> explicitly restore that subtitle language.
     */
    fun resolveStartupSubtitleMode(preferredSubLang: String?): StartupSubtitleMode {
        val norm = preferredSubLang?.trim()?.lowercase().orEmpty()
        return when (norm) {
            "explicit_off" -> StartupSubtitleMode.EXPLICIT_OFF
            "", "off", "none", "auto_forced" -> StartupSubtitleMode.AUTO_FORCED_ONLY
            else -> StartupSubtitleMode.EXPLICIT_LANGUAGE
        }
    }

    /**
     * Picks the single best subtitle track to auto-enable on playback start, or `null` to keep subtitles OFF.
     * - In [StartupSubtitleMode.EXPLICIT_OFF]: always returns `null`.
     * - In [StartupSubtitleMode.EXPLICIT_LANGUAGE]: matches the requested EN/FR language (standard before SDH before forced; embedded before external).
     * - In [StartupSubtitleMode.AUTO_FORCED_ONLY]: matches strictly a Forced subtitle track in the preferred audio/app language (embedded before external).
     */
    fun <T> pickStartupSubtitleTrack(
        tracks: List<T>,
        preferredSubLang: String?,
        preferredAudioOrAppLang: String?,
        languageOf: (T) -> String?,
        labelOf: (T) -> String? = { null },
        titleOf: (T) -> String? = { null },
        isForcedFlagOf: (T) -> Boolean = { false },
        isSdhFlagOf: (T) -> Boolean = { false },
        isExternalOf: (T) -> Boolean = { false },
    ): T? {
        if (tracks.isEmpty()) return null
        val mode = resolveStartupSubtitleMode(preferredSubLang)
        if (mode == StartupSubtitleMode.EXPLICIT_OFF) return null

        data class Candidate(
            val index: Int,
            val track: T,
            val classified: ClassifiedSubtitle,
            val isExternal: Boolean,
        )

        val classifiedTracks = tracks.mapIndexedNotNull { idx, tr ->
            val cls = classifySubtitleTrack(
                language = languageOf(tr),
                label = labelOf(tr),
                title = titleOf(tr),
                isForcedFlag = isForcedFlagOf(tr),
                isSdhFlag = isSdhFlagOf(tr),
            ) ?: return@mapIndexedNotNull null
            Candidate(idx, tr, cls, isExternalOf(tr))
        }
        if (classifiedTracks.isEmpty()) return null

        return when (mode) {
            StartupSubtitleMode.EXPLICIT_OFF -> null
            StartupSubtitleMode.EXPLICIT_LANGUAGE -> {
                val rawPref = preferredSubLang?.trim().orEmpty()
                val desiredLang = classifySubtitleTrack(language = rawPref, label = rawPref)?.language
                    ?: if (foldToAsciiLower(rawPref).let { it.startsWith("fr") || it.contains("french") || it.contains("francais") }) {
                        AllowedSubtitleLanguage.FRENCH
                    } else {
                        AllowedSubtitleLanguage.ENGLISH
                    }
                classifiedTracks
                    .filter { it.classified.language == desiredLang }
                    .minWithOrNull(
                        compareBy(
                            { it.classified.isForced },
                            { it.classified.isSdh },
                            { it.isExternal },
                            { it.index },
                        ),
                    )?.track
            }
            StartupSubtitleMode.AUTO_FORCED_ONLY -> {
                val rawAudio = preferredAudioOrAppLang?.trim().orEmpty()
                val normAudio = normalizeCode(rawAudio)
                val audioFolded = foldToAsciiLower(rawAudio)
                val desiredLang = when {
                    isFrenchCode(normAudio) || FRENCH_LABEL_REGEX.containsMatchIn(audioFolded) -> AllowedSubtitleLanguage.FRENCH
                    else -> AllowedSubtitleLanguage.ENGLISH
                }
                val preferCanadian = desiredLang == AllowedSubtitleLanguage.FRENCH && (
                    isCanadianFrenchCode(normAudio) || CANADIAN_FRENCH_LABEL_REGEX.containsMatchIn(audioFolded)
                    )
                classifiedTracks
                    .filter { it.classified.language == desiredLang && it.classified.isForced }
                    .minWithOrNull(
                        compareBy(
                            { it.isExternal },
                            { it.classified.isSdh },
                            { if (preferCanadian) !it.classified.isCanadian else false },
                            { it.index },
                        ),
                    )?.track
            }
        }
    }

    /**
     * Returns a strict English-or-French preferred text language list for native player auto-selection.
     */
    fun preferredTextLanguagesFor(preferredSubLang: String?): List<String> {
        val classified = classifySubtitleTrack(language = preferredSubLang)
        return if (classified?.language == AllowedSubtitleLanguage.FRENCH) {
            listOf("fr", "fre", "fra", "fr-CA", "fr-FR", "fr-QC")
        } else {
            listOf("en", "eng", "en-US", "en-GB", "en-CA", "en-AU")
        }
    }

    private fun classifyFromText(label: String?, title: String?): AllowedSubtitleLanguage? {
        val parts = listOfNotNull(label, title).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null

        for (part in parts) {
            val code = normalizeCode(part)
            if (isEnglishCode(code)) return AllowedSubtitleLanguage.ENGLISH
            if (isFrenchCode(code)) return AllowedSubtitleLanguage.FRENCH
        }

        val combined = foldToAsciiLower(parts.joinToString(" "))
        if (ENGLISH_LABEL_REGEX.containsMatchIn(combined)) return AllowedSubtitleLanguage.ENGLISH
        if (FRENCH_LABEL_REGEX.containsMatchIn(combined)) return AllowedSubtitleLanguage.FRENCH
        return null
    }

    private fun isEnglishCode(code: String): Boolean =
        code in ENGLISH_EXACT_CODES || code.startsWith("en-") || code.startsWith("eng-")

    private fun isFrenchCode(code: String): Boolean =
        code in FRENCH_EXACT_CODES || code.startsWith("fr-") || code.startsWith("fre-") || code.startsWith("fra-")

    private fun isCanadianFrenchCode(code: String): Boolean =
        code in CANADIAN_FRENCH_CODES ||
            code.startsWith("fr-ca-") ||
            code.startsWith("fr-qc-") ||
            code.startsWith("fre-ca-") ||
            code.startsWith("fra-ca-") ||
            code.startsWith("fre-qc-") ||
            code.startsWith("fra-qc-")

    private fun normalizeCode(raw: String): String =
        foldToAsciiLower(raw).trim().replace('_', '-')

    private fun foldToAsciiLower(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input.lowercase()) {
            // Strip Unicode combining diacritical marks (handles macOS NFD strings like e + \u0301 or c + \u0327)
            if (ch in '\u0300'..'\u036F') continue
            when (ch) {
                'à', 'á', 'â', 'ã', 'ä', 'å' -> sb.append('a')
                'ç' -> sb.append('c')
                'è', 'é', 'ê', 'ë' -> sb.append('e')
                'ì', 'í', 'î', 'ï' -> sb.append('i')
                'ñ' -> sb.append('n')
                'ò', 'ó', 'ô', 'õ', 'ö' -> sb.append('o')
                'ù', 'ú', 'û', 'ü' -> sb.append('u')
                'ý', 'ÿ' -> sb.append('y')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
