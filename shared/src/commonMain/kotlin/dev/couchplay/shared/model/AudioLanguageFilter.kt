package dev.couchplay.shared.model

enum class AllowedAudioLanguage(
    val displayName: String,
    val canonicalCode: String,
) {
    ENGLISH(displayName = "English", canonicalCode = "en"),
    FRENCH(displayName = "French", canonicalCode = "fr"),
}

data class ClassifiedAudioTrack(
    val language: AllowedAudioLanguage,
    val isVfq: Boolean = false,
) {
    val cleanLanguageLabel: String
        get() = when {
            language == AllowedAudioLanguage.FRENCH && isVfq -> "French (VFQ)"
            else -> language.displayName
        }
}

/**
 * Shared English & French audio track allowlist, VFQ/fr-CA classifier, sorter, and
 * auto-selection helper mirroring [SubtitleLanguageFilter].
 *
 * Rules:
 * - Only French and English audio tracks are exposed in the player audio picker.
 * - If a stream has ZERO English/French tracks, gracefully preserve the stream's default/selected
 *   audio track so playback never fails silently.
 * - When French is preferred, prioritize VFQ (`VFQ`, `fr-CA`, `fr-QC`, `Québécois`, `Canada`)
 *   ahead of standard French (`VFF`, `TRUEFRENCH`, `fr`, `fre`, `fra`), then English.
 */
object AudioLanguageFilter {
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

    private val ENGLISH_LABEL_REGEX = Regex("(?<![a-z0-9])(english|anglais|en-us|en-gb|en-ca)(?![a-z0-9])")
    private val FRENCH_LABEL_REGEX = Regex(
        "(?<![a-z0-9])(french|francais|quebecois|quebecoise|truefrench|vff|vfq|vfi|vf2|vf|fr-ca|fr-qc|fr-fr)(?![a-z0-9])",
    )
    private val VFQ_LABEL_REGEX = Regex(
        "(?<![a-z0-9])(vfq|fr-ca|fr-qc|qc|quebec|quebecois|quebecoise|canada|canadian|canadien|canadienne)(?![a-z0-9])",
    )

    // Confirmed commentary & accessibility/audio-description tracks to hide & never auto-select
    private val AUXILIARY_AUDIO_REGEX = Regex(
        "(?<![a-z0-9])(" +
            "commentary|commentaire|commentaires|director'?s?\\s+comment|cast\\s+comment|audio\\s+comment|" +
            "audio\\s*description|audiodescription|descriptive\\s+audio|descriptive|visually\\s+impaired|" +
            "visual\\s+impaired|for\\s+the\\s+blind|blind|dvs|sdh|hearing\\s+impaired|hard\\s+of\\s+hearing|" +
            "malvoyant|malvoyants|non-?voyant|sourds|malentendants|isolated\\s+score|music\\s+only|" +
            "ad" +
            ")(?![a-z0-9])",
    )

    fun isExcludedAuxiliaryAudioTrack(
        language: String?,
        label: String? = null,
        title: String? = null,
    ): Boolean {
        val combined = foldToAsciiLower(
            listOfNotNull(language, label, title)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString(" "),
        )
        if (combined.isEmpty()) return false
        return AUXILIARY_AUDIO_REGEX.containsMatchIn(combined)
    }

    fun isFrenchPreference(preferredLanguage: String?): Boolean {
        val norm = normalizeCode(preferredLanguage.orEmpty())
        if (norm.isEmpty()) return false
        return isFrenchCode(norm) || FRENCH_LABEL_REGEX.containsMatchIn(norm)
    }

    fun classifyAudioTrack(
        language: String?,
        label: String? = null,
        title: String? = null,
    ): ClassifiedAudioTrack? {
        if (isExcludedAuxiliaryAudioTrack(language, label, title)) return null
        val rawLang = language?.trim().orEmpty()
        val normalizedCode = normalizeCode(rawLang)

        val resolvedLang: AllowedAudioLanguage = if (normalizedCode !in UNKNOWN_LANG_CODES) {
            when {
                isEnglishCode(normalizedCode) -> AllowedAudioLanguage.ENGLISH
                isFrenchCode(normalizedCode) -> AllowedAudioLanguage.FRENCH
                ENGLISH_LABEL_REGEX.containsMatchIn(foldToAsciiLower(rawLang)) -> AllowedAudioLanguage.ENGLISH
                FRENCH_LABEL_REGEX.containsMatchIn(foldToAsciiLower(rawLang)) -> AllowedAudioLanguage.FRENCH
                else -> return null
            }
        } else {
            classifyFromText(label, title) ?: return null
        }

        val combinedMeta = foldToAsciiLower(
            listOfNotNull(rawLang, label, title)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString(" "),
        )

        val isVfq = resolvedLang == AllowedAudioLanguage.FRENCH && (
            isCanadianFrenchCode(normalizedCode) ||
                isCanadianFrenchCode(normalizeCode(label.orEmpty())) ||
                isCanadianFrenchCode(normalizeCode(title.orEmpty())) ||
                VFQ_LABEL_REGEX.containsMatchIn(combinedMeta)
            )

        return ClassifiedAudioTrack(language = resolvedLang, isVfq = isVfq)
    }

    fun sortRankFor(classified: ClassifiedAudioTrack, preferFrench: Boolean): Int = if (preferFrench) {
        when {
            classified.language == AllowedAudioLanguage.FRENCH && classified.isVfq -> 0
            classified.language == AllowedAudioLanguage.FRENCH -> 1
            else -> 2
        }
    } else {
        when {
            classified.language == AllowedAudioLanguage.ENGLISH -> 0
            classified.language == AllowedAudioLanguage.FRENCH && classified.isVfq -> 1
            else -> 2
        }
    }

    /**
     * Filters arbitrary audio track objects to English & French only, sorted by user preference
     * (VFQ first when French is preferred). If zero tracks match EN/FR, gracefully falls back
     * to preserving the currently selected or first default track so playback never fails silently.
     */
    fun <T> filterAndSortAudioTracks(
        tracks: List<T>,
        preferredLanguage: String?,
        languageOf: (T) -> String?,
        labelOf: (T) -> String? = { null },
        titleOf: (T) -> String? = { null },
        isSelected: (T) -> Boolean = { false },
    ): List<T> {
        if (tracks.isEmpty()) return emptyList()
        val preferFrench = isFrenchPreference(preferredLanguage)

        data class IndexedMatch<T>(
            val index: Int,
            val track: T,
            val classified: ClassifiedAudioTrack,
        )

        val matched = tracks.mapIndexedNotNull { idx, tr ->
            val cls = classifyAudioTrack(
                language = languageOf(tr),
                label = labelOf(tr),
                title = titleOf(tr),
            ) ?: return@mapIndexedNotNull null
            IndexedMatch(idx, tr, cls)
        }

        if (matched.isEmpty()) {
            // Graceful fallback: keep the stream's default/active audio track when zero EN/FR tracks exist.
            val active = tracks.firstOrNull { isSelected(it) } ?: tracks.first()
            return listOf(active)
        }

        return matched
            .sortedWith(
                compareBy<IndexedMatch<T>>(
                    { sortRankFor(it.classified, preferFrench) },
                    { it.index },
                ),
            )
            .map { it.track }
    }

    /**
     * Picks the best auto-selected audio track for playback start matching [preferredLanguage]:
     * - French preferred -> VFQ (`fr-CA` / `VFQ` / `Québécois`) first, then any other French track.
     * - English preferred -> English track first.
     * Returns `null` when no track matches the preferred language (caller keeps stream default).
     */
    fun <T> pickPreferredAudioTrack(
        tracks: List<T>,
        preferredLanguage: String?,
        languageOf: (T) -> String?,
        labelOf: (T) -> String? = { null },
        titleOf: (T) -> String? = { null },
    ): T? {
        if (tracks.isEmpty()) return null
        val preferFrench = isFrenchPreference(preferredLanguage)
        val desiredLang = if (preferFrench) AllowedAudioLanguage.FRENCH else AllowedAudioLanguage.ENGLISH

        val candidates = tracks.mapIndexedNotNull { idx, tr ->
            val cls = classifyAudioTrack(
                language = languageOf(tr),
                label = labelOf(tr),
                title = titleOf(tr),
            ) ?: return@mapIndexedNotNull null
            if (cls.language != desiredLang) return@mapIndexedNotNull null
            Triple(idx, tr, cls)
        }
        if (candidates.isEmpty()) return null
        return candidates
            .sortedWith(
                compareBy<Triple<Int, T, ClassifiedAudioTrack>>(
                    { sortRankFor(it.third, preferFrench) },
                    { it.first },
                ),
            )
            .first()
            .second
    }

    fun preferredAudioLanguageCodes(preferredLanguage: String?): List<String> =
        if (isFrenchPreference(preferredLanguage)) {
            listOf("fr-CA", "fr-QC", "fr", "fre", "fra", "fr-FR", "en", "eng")
        } else {
            listOf("en", "eng", "en-US", "en-GB", "en-CA", "fr", "fre", "fra")
        }

    fun mpvAlangOption(preferredLanguage: String?): String =
        if (isFrenchPreference(preferredLanguage)) {
            "fr-ca,fr-CA,fr-qc,fr,fre,fra,en,eng"
        } else {
            "en,eng,fr,fre,fra"
        }

    private fun classifyFromText(label: String?, title: String?): AllowedAudioLanguage? {
        val parts = listOfNotNull(label, title).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null

        for (part in parts) {
            val code = normalizeCode(part)
            if (isEnglishCode(code)) return AllowedAudioLanguage.ENGLISH
            if (isFrenchCode(code)) return AllowedAudioLanguage.FRENCH
        }

        val combined = foldToAsciiLower(parts.joinToString(" "))
        if (FRENCH_LABEL_REGEX.containsMatchIn(combined)) return AllowedAudioLanguage.FRENCH
        if (ENGLISH_LABEL_REGEX.containsMatchIn(combined)) return AllowedAudioLanguage.ENGLISH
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
