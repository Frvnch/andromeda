package dev.couchplay.shared.data.sources

import dev.couchplay.shared.model.AudioLanguageFilter
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.StreamServerGroup
import dev.couchplay.shared.model.StreamSource

data class AvailableLanguagesInfo(
    val hasEnglish: Boolean = false,
    val hasFrench: Boolean = false,
    val hasVfq: Boolean = false,
) {
    val badgeLabel: String?
        get() = when {
            hasEnglish && hasFrench -> "EN • FR"
            hasFrench -> "FR"
            hasEnglish -> "EN"
            else -> null
        }
}

/**
 * Parses raw TorBox / Torrentio / Comet / Stremio Live Sports stream metadata into clean,
 * scannable UI rows (SPEC §11.1–§11.2 & §7.2):
 * - Strips raw torrent filenames, release group tags (SPARKS, YTS, NTb...), and noisy codec/container strings.
 * - Extracts clean badges: Simplified Source Name, Cached/Instant, Audio Language, Audio Channels,
 *   HDR/Dolby Vision, File Size, Seeders (only for uncached streams), Subtitles & Forced Subtitles.
 * - Deduplicates multi-resolution variants under a single Server entry so resolution switching
 *   lives cleanly inside the player's Quality tab.
 */
object StreamMetadataParser {

    private val QUALITY_ORDER = listOf("4K", "1080p", "720p", "480p", "360p")

    internal val SPACE_SERVER_NAMES = listOf(
        "Titan", "Hubble", "Europa", "Saturn", "Voyager", "Webb", "Mars", "Enceladus",
        "Kepler", "Jupiter", "Cassini", "Triton", "Neptune", "Galileo", "Ganymede", "Apollo",
        "Chandra", "Mercury", "Io", "Orion", "Venus", "Callisto", "Spitzer", "Uranus",
        "Juno", "Phobos", "Euclid", "Pluto", "Pioneer", "Rhea", "Gaia", "Ceres",
        "Rosetta", "Charon", "Artemis", "Deimos", "Huygens", "Oberon", "Sputnik", "Hyperion",
        "Vela", "Miranda", "Eris", "Ariel", "Titania", "Herschel", "Mimas", "Planck",
        "Tethys", "Gemini", "Dione", "Parker", "Iapetus", "Tess", "Umbriel", "Magellan",
        "Proteus", "Fermi", "Phoebe", "Mariner", "Vesta", "Swift", "Haumea", "Horizon",
    )

    private val SPACE_SERVER_NAME_SET = SPACE_SERVER_NAMES.map { it.lowercase() }.toHashSet()
    private val PAT_ROMAN_SUFFIX = Regex("^[A-Za-z]+(?:\\s+(?:II|III|IV|V|\\d+))?$")

    fun spaceServerName(index: Int): String {
        val safeIdx = index.coerceAtLeast(0)
        val base = SPACE_SERVER_NAMES[safeIdx % SPACE_SERVER_NAMES.size]
        val cycle = safeIdx / SPACE_SERVER_NAMES.size
        return when (cycle) {
            0 -> base
            1 -> "$base II"
            2 -> "$base III"
            else -> "$base ${cycle + 1}"
        }
    }

    internal fun stripSpaceServerPrefix(name: String): String {
        val trimmed = name.trim()
        val sepIdx = trimmed.indexOf(" · ")
        if (sepIdx <= 0) {
            val headBase = trimmed.substringBefore(' ').lowercase()
            return if (headBase in SPACE_SERVER_NAME_SET && PAT_ROMAN_SUFFIX.matches(trimmed)) "" else trimmed
        }
        val head = trimmed.substring(0, sepIdx).trim()
        val headBase = head.substringBefore(' ').lowercase()
        return if (headBase in SPACE_SERVER_NAME_SET && PAT_ROMAN_SUFFIX.matches(head)) {
            trimmed.substring(sepIdx + 3).trim()
        } else {
            trimmed
        }
    }

    private fun formatSpaceServerLabel(spaceName: String, rawDisplayName: String): String {
        val baseFamily = stripSpaceServerPrefix(rawDisplayName)
        return when {
            baseFamily.isBlank() -> spaceName
            baseFamily.startsWith("TorBox Cache", ignoreCase = true) -> spaceName
            baseFamily.startsWith("TorBox Cloud", ignoreCase = true) -> spaceName
            else -> "$spaceName · $baseFamily"
        }
    }

    /**
     * Assigns a distinct space-themed name (planet, moon/satellite, telescope, or probe) to the front
     * of every non-live stream while stripping "TorBox Cache" noise and keeping other source labels.
     * Idempotent: re-running after re-ranking replaces any previous space prefix cleanly.
     */
    fun assignSpaceServerNames(streams: List<StreamSource>): List<StreamSource> {
        if (streams.isEmpty()) return streams
        var counter = 0
        return streams.map { stream ->
            if (stream.isLive) {
                stream
            } else {
                val spaceName = spaceServerName(counter++)
                val fullName = formatSpaceServerLabel(spaceName, stream.displayServerName)
                val fullTitle = if (stream.qualityTag.isNotBlank()) "$fullName · ${stream.qualityTag}" else fullName
                stream.copy(
                    displayServerName = fullName,
                    title = fullTitle,
                )
            }
        }
    }

    private val PAT_VIDEO_EXT = Regex("(?i)\\.(?:mkv|mp4|avi|mov|m4v|webm|ts|wmv|flv|mpg|mpeg)(?=\\b|\\s|$)")
    private val PAT_EXPLICIT_CAM = Regex(
        "(?i)(?<![A-Z0-9])(HD[._\\s-]?CAM|HQ[._\\s-]?CAM|CAM[._\\s-]?HQ|NEW[._\\s-]?CAM|CLEAN[._\\s-]?CAM|CAM[._\\s-]?RIP|CAMRIP|WEB[._\\s-]?CAM|WEBCAM|HD[._\\s-]?TS|TELE[._\\s-]?SYNC|TELESYNC|TS[._\\s-]?RIP|TSRIP|HD[._\\s-]?TC|TELE[._\\s-]?CINE|TELECINE|DVD[._\\s-]?SCR|BD[._\\s-]?SCR|WEB[._\\s-]?SCR|SCREENER|WORKPRINT|PRE[._\\s-]?DVD|PREDVD|PDVD|R5[._\\s-]?LINE|DCP[._\\s-]?RIP|DCPRIP|1XBET|KORSUB|HC[._\\s-]?RIP|HCRIP)(?![A-Z0-9])",
    )
    private val PAT_HARDCODED_THEATER_TAG = Regex("(?i)(?<![A-Z0-9])HC(?![A-Z0-9])")
    private val PAT_CLEAN_RELEASE_SOURCE = Regex(
        "(?i)(?<![A-Z0-9])(WEB[._\\s-]?DL|WEBDL|WEB[._\\s-]?RIP|WEBRIP|BLU[._\\s-]?RAY|BLURAY|BD[._\\s-]?RIP|BDRIP|BR[._\\s-]?RIP|BRRIP|REMUX|DVD[._\\s-]?RIP|DVDRIP|HDTV)(?![A-Z0-9])",
    )
    private val PAT_TRUSTED_DIGITAL_SOURCE = Regex(
        "(?i)(?<![A-Z0-9])(BLU[._\\s-]?RAY|BLURAY|REMUX|AMZN|ATVP|DSNP|HMAX|NF|NETFLIX|VUDU|ITUNES|MA)(?![A-Z0-9])",
    )
    private val PAT_STANDALONE_SHORT_CAM_LINE = Regex(
        "(?i)^(?:\\[[^\\]]*\\]\\s*)?(?:TORRENTIO|COMET|TORBOX|TB\\+?|MEDIAFUSION|KNIGHTCRAWLER)?[\\s·|:-]*(?:4K|2160P|1080P|720P|480P)?[\\s·|:-]*(CAM|TS|TC|SCR)(?:\\s|$)",
    )
    private val PAT_SHORT_CAM_TOKEN = Regex(
        "(?i)(?<![A-Z0-9])(CAM|TS|TC|SCR)(?![A-Z0-9])",
    )
    private val PAT_LEADING_TITLE_CAM = Regex(
        "(?i)^\\s*(CAM|TS|TC|SCR)(?:[._\\s-]+(?:19|20)\\d{2}|[._\\s-]+\\((?:19|20)\\d{2}\\))",
    )
    private val PAT_SPAM_README_FILE = Regex(
        "(?i)(?:^|[/\\\\\\s])README\\.(?:MKV|MP4|AVI|MOV|M4V|WEBM|TS)(?:\\b|\\s|$)",
    )
    private val TRAILER_OR_CLIP_TOKENS = listOf(
        "trailer" to Regex("(?i)(?<![A-Z0-9])TRAILERS?(?![A-Z0-9])"),
        "teaser" to Regex("(?i)(?<![A-Z0-9])TEASERS?(?![A-Z0-9])"),
        "featurette" to Regex("(?i)(?<![A-Z0-9])FEATURETTES?(?![A-Z0-9])"),
        "behind" to Regex("(?i)(?<![A-Z0-9])BEHIND[._\\s-]THE[._\\s-]SCENES(?![A-Z0-9])"),
        "sneak" to Regex("(?i)(?<![A-Z0-9])SNEAK[._\\s-]PEEK(?![A-Z0-9])"),
        "promo" to Regex("(?i)(?<![A-Z0-9])PROMO(?:TIONAL)?(?![A-Z0-9])"),
        "sample" to Regex("(?i)(?<![A-Z0-9])SAMPLE(?![A-Z0-9])"),
        "bonus" to Regex("(?i)(?<![A-Z0-9])BONUS[._\\s-]?(?:CLIP|FEATURE|VIDEO)(?![A-Z0-9])"),
    )

    /**
     * Detects trailers, teasers, featurettes, promo clips, sample files, and fake `readme.mkv` spam
     * torrents while ignoring tokens that legitimately appear in [mediaTitle].
     */
    fun isTrailerOrClipText(text: String, mediaTitle: String = ""): Boolean {
        if (text.isBlank()) return false
        if (PAT_SPAM_README_FILE.containsMatchIn(text)) return true
        val titleLower = mediaTitle.lowercase()
        for ((keyword, regex) in TRAILER_OR_CLIP_TOKENS) {
            if (titleLower.contains(keyword)) continue
            if (regex.containsMatchIn(text)) return true
        }
        return false
    }

    /**
     * Returns true when raw metadata explicitly carries a legitimate digital/disc release tag
     * (WEB-DL, WEBRip, BluRay, REMUX, HDTV, etc.) and is not a CAM/TS/TC/DCPRip.
     */
    fun hasExplicitCleanReleaseSource(text: String): Boolean {
        if (text.isBlank() || isCamRipText(text)) return false
        return PAT_CLEAN_RELEASE_SOURCE.containsMatchIn(text)
    }

    fun hasTrustedDigitalReleaseSource(text: String): Boolean {
        if (text.isBlank() || isCamRipText(text)) return false
        return PAT_TRUSTED_DIGITAL_SOURCE.containsMatchIn(text)
    }

    /**
     * Checks whether a feature-film stream's file size is physically too small for its resolution and
     * runtime (e.g., a 972 MB "4K" clip for a 230-minute movie), using zero extra API requests.
     * Never rejects TV episodes, short films (< 45 min), live streams, or streams without size info.
     */
    fun isImplausiblySmallForMovie(
        stream: StreamSource,
        mediaType: dev.couchplay.shared.model.MediaType,
        runtimeMinutes: Int?,
    ): Boolean {
        if (mediaType != dev.couchplay.shared.model.MediaType.MOVIE || stream.isLive) return false
        if (runtimeMinutes != null && runtimeMinutes in 1..44) return false
        val sizeGb = TorBoxProvider.parseSizeGb(stream.sizeTag) ?: return false
        if (sizeGb <= 0.0) return false
        val sizeMb = sizeGb * 1024.0
        val mins = (runtimeMinutes?.takeIf { it >= 45 } ?: 90).toDouble()
        val minMb = if (stream.isCamRip) {
            maxOf(300.0, mins * 2.0)
        } else {
            when (normalizeQuality(stream.qualityTag)) {
                "4K" -> maxOf(1400.0, mins * 12.0)
                "1080p" -> maxOf(500.0, mins * 4.5)
                "720p" -> maxOf(280.0, mins * 2.5)
                else -> maxOf(180.0, mins * 1.5)
            }
        }
        return sizeMb < minMb
    }

    /**
     * Filters out trailers/clips and runtime-implausible tiny files for movies BEFORE CAM-fallback
     * selection so bogus 4K trailers never hide real CAM rips or masquerade as playable feature films.
     */
    fun filterPlausibleStreams(streams: List<StreamSource>, item: MediaItem): List<StreamSource> {
        if (streams.isEmpty()) return streams
        return streams.filterNot { s ->
            !s.isLive && (s.isTrailerOrClip || isImplausiblySmallForMovie(s, item.type, item.runtimeMinutes))
        }
    }

    /**
     * Detects CAM / Telesync / Telecine / Screener / Workprint tags from raw torrent, addon, or filename metadata.
     * Avoids false positives on `.ts` extensions, `DTS` audio, words like "Camera"/"Camp", or movies titled "Cam (2018)"
     * that carry legitimate WEB-DL / BluRay source tags.
     */
    fun isCamRipText(text: String): Boolean {
        if (text.isBlank()) return false
        val cleaned = PAT_VIDEO_EXT.replace(text, " ")
        if (PAT_EXPLICIT_CAM.containsMatchIn(cleaned)) return true

        // Check standalone quality lines (e.g. Torrentio's `name` = "[TB+] Torrentio\nCAM")
        val lines = cleaned.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val hasCleanSource = PAT_CLEAN_RELEASE_SOURCE.containsMatchIn(cleaned)
        if (!hasCleanSource && PAT_HARDCODED_THEATER_TAG.containsMatchIn(cleaned)) return true
        if (!hasCleanSource && lines.any { PAT_STANDALONE_SHORT_CAM_LINE.containsMatchIn(it) }) {
            return true
        }
        if (hasCleanSource) return false

        // Check short release tags (`CAM`, `TS`, `TC`, `SCR`) when not simply the leading movie title before a year
        for (line in lines) {
            val trimmedLine = if (PAT_LEADING_TITLE_CAM.containsMatchIn(line)) {
                PAT_LEADING_TITLE_CAM.replaceFirst(line, " ")
            } else {
                line
            }
            if (PAT_SHORT_CAM_TOKEN.containsMatchIn(trimmedLine)) return true
        }
        return false
    }

    private fun markStreamAsCamRip(stream: StreamSource): StreamSource {
        if (stream.isCamRip) return stream
        val newDesc = when {
            stream.description.isBlank() -> "CAM"
            stream.description.startsWith("CAM ·", ignoreCase = true) ||
                stream.description.equals("CAM", ignoreCase = true) -> stream.description
            else -> "CAM · ${stream.description}"
        }
        val newGroupKey = if (stream.serverGroupKey.contains("|clean|")) {
            stream.serverGroupKey.replace("|clean|", "|cam|")
        } else {
            stream.serverGroupKey
        }
        return stream.copy(
            isCamRip = true,
            description = newDesc,
            serverGroupKey = newGroupKey,
        )
    }

    private fun isWithinRecentTheatricalRelease(item: MediaItem?): Boolean {
        if (item == null || item.type != dev.couchplay.shared.model.MediaType.MOVIE) return false
        val rd = item.releaseDate?.take(10)?.takeIf { it.length == 10 } ?: return false
        val today = dev.couchplay.shared.platform.localDateIsoToday()
        if (today.length != 10 || rd > today) return false
        fun approxDay(iso: String): Int? {
            val y = iso.substring(0, 4).toIntOrNull() ?: return null
            val m = iso.substring(5, 7).toIntOrNull() ?: return null
            val d = iso.substring(8, 10).toIntOrNull() ?: return null
            return y * 365 + (m - 1) * 30 + d
        }
        val td = approxDay(today) ?: return false
        val rDay = approxDay(rd) ?: return false
        return (td - rDay) in 0..35
    }

    /**
     * Reconciles stealth/untagged CAM rips (e.g., `Movie (2026) (1080P)` with no `WEB-DL`/`BluRay` tag)
     * in a CAM-dominated theatrical pool so they don't hide real CAM tags or suppress the `CAM` badge.
     */
    fun reconcileStealthCamStreams(
        streams: List<StreamSource>,
        item: MediaItem? = null,
    ): List<StreamSource> {
        val playableVod = streams.filter { !it.isLive && it.isDirectPlayable }
        if (playableVod.isEmpty()) return streams
        val explicitCamCount = playableVod.count { it.isCamRip }
        if (explicitCamCount == 0) return streams

        val explicitCleanCount = playableVod.count { !it.isCamRip && it.hasExplicitCleanSource }
        val promoteAllUntagged = explicitCleanCount == 0
        val promoteTheatricalCamPool = isWithinRecentTheatricalRelease(item) &&
            explicitCamCount >= 3 &&
            explicitCamCount >= explicitCleanCount * 4 &&
            playableVod.none { !it.isCamRip && it.hasTrustedDigitalSource }

        if (!promoteAllUntagged && !promoteTheatricalCamPool) return streams
        return streams.map { s ->
            when {
                s.isLive || s.isCamRip -> s
                promoteTheatricalCamPool -> markStreamAsCamRip(s)
                !s.hasExplicitCleanSource -> markStreamAsCamRip(s)
                else -> s
            }
        }
    }

    /**
     * When TMDB confirms a movie is still theatrical-only (no Digital/Streaming [type 4],
     * Physical/Blu-Ray [type 5], or TV [type 6] release yet), marks all playable streams as CAM
     * unless a stream explicitly carries a trusted disc/streaming provider tag (BluRay/REMUX/AMZN/ATVP/etc.).
     */
    fun applyTheatricalOnlyCamFallback(
        streams: List<StreamSource>,
        isTheatricalOnly: Boolean,
    ): List<StreamSource> {
        if (!isTheatricalOnly || streams.isEmpty()) return streams
        val playableVod = streams.filter { !it.isLive && it.isDirectPlayable }
        if (playableVod.isEmpty()) return streams
        if (playableVod.any { !it.isCamRip && it.hasTrustedDigitalSource }) return streams
        return streams.map { s ->
            if (s.isLive || s.isCamRip) s else markStreamAsCamRip(s)
        }
    }

    /**
     * Keeps CAM/TS/SCR streams ONLY when no clean non-camrip playable stream is available.
     * Live streams are never filtered.
     */
    fun filterCamRipStreams(streams: List<StreamSource>): List<StreamSource> {
        if (streams.isEmpty()) return streams
        val hasCleanPlayable = streams.any { !it.isLive && it.isDirectPlayable && !it.isCamRip }
        return if (hasCleanPlayable) {
            streams.filterNot { !it.isLive && it.isCamRip }
        } else {
            streams
        }
    }

    /**
     * Returns true when a title has at least one playable VOD stream and every playable VOD stream is a camrip.
     */
    fun isCamOnlyStreamList(streams: List<StreamSource>): Boolean {
        val playableVod = streams.filter { !it.isLive && it.isDirectPlayable }
        return playableVod.isNotEmpty() && playableVod.all { it.isCamRip }
    }

    fun enrichStream(raw: StreamSource, index: Int, mediaTitle: String = ""): StreamSource {
        if (raw.isLive) return enrichLiveSportStream(raw, index)

        val combined = "${raw.providerName} ${raw.title} ${raw.description}"
        val lower = combined.lowercase()
        val rawMeta = "${raw.title}\n${raw.description}"
        val isCamRip = raw.isCamRip || isCamRipText(rawMeta)
        val isTrailerOrClip = raw.isTrailerOrClip || isTrailerOrClipText(rawMeta, mediaTitle)
        val hasExplicitCleanSource = !isCamRip && (raw.hasExplicitCleanSource || hasExplicitCleanReleaseSource(rawMeta))
        val hasTrustedDigitalSource = !isCamRip && (raw.hasTrustedDigitalSource || hasTrustedDigitalReleaseSource(rawMeta))

        val isTorBox = !raw.isLive && (raw.isTorBox || TorBoxProvider.isTorBoxStream(raw))
        val isUncachedTb = isTorBox && TorBoxProvider.isUncachedOrDownloadingTorBoxStream(raw)
        val isCached = if (isUncachedTb) {
            false
        } else {
            raw.isCached ||
                raw.providerName.contains("Cloud", ignoreCase = true) ||
                combined.contains("⚡") ||
                combined.contains("[TB+]") ||
                combined.contains("TB+", ignoreCase = true) ||
                combined.contains("TorBox+", ignoreCase = true) ||
                lower.contains("cached") ||
                lower.contains("instant")
        }

        val quality = normalizeQuality(raw.qualityTag.ifBlank { extractQuality(combined) })
        val size = raw.sizeTag.ifBlank { extractFileSize(combined) }
        val hdr = raw.hdrTag.ifBlank { extractHdrTag(combined) }
        val channels = raw.audioChannels.ifBlank { extractAudioChannels(combined) }
        val audioLang = raw.audioLanguage.ifBlank { extractAudioLanguage(combined) }
        val seeders = if (!isCached) raw.seeders ?: extractSeeders(combined) else null
        val (hasSubs, forcedLabel) = extractSubtitleFlags(combined, raw.externalSubtitles.isNotEmpty())

        val sourceFamily = when {
            raw.providerName.contains("Cloud", ignoreCase = true) -> "TorBox Cloud"
            raw.providerName.contains("Torrentio", ignoreCase = true) -> if (isCached) "TorBox Cache" else "Torrentio"
            raw.providerName.contains("Comet", ignoreCase = true) -> if (isCached) "TorBox Cache · Comet" else "Comet"
            raw.providerName.contains("Jellyfin", ignoreCase = true) -> "Jellyfin"
            else -> "Server ${index + 1}"
        }

        // Group streams from the same server family + audio profile so 4K HDR, 1080p SDR, and 720p SDR
        // stay together in the Quality tab instead of stranding 4K in a separate single-variant group.
        val groupKey = listOf(
            sourceFamily.lowercase(),
            if (isCached) "cached" else "uncached",
            if (isCamRip) "cam" else "clean",
            audioLang.lowercase().ifBlank { "en" },
            forcedLabel.lowercase(),
        ).joinToString("|")

        val cleanBadgeParts = buildList {
            if (isCamRip) add("CAM")
            if (isCached) add("Instant") else seeders?.let { add("$it seeders") }
            if (audioLang.isNotBlank()) add(audioLang)
            if (channels.isNotBlank()) add(channels)
            if (hdr.isNotBlank()) add(hdr)
            if (size.isNotBlank()) add(size)
            if (forcedLabel.isNotBlank()) add(forcedLabel)
            else if (hasSubs) add("Subtitles")
        }

        return raw.copy(
            qualityTag = quality,
            sizeTag = size,
            codecTag = "", // Strip noisy codec strings (x265, HEVC, REMUX, WEB-DL) from UI display
            displayServerName = sourceFamily,
            serverGroupKey = groupKey,
            isCached = isCached,
            isTorBox = isTorBox,
            isCamRip = isCamRip,
            isTrailerOrClip = isTrailerOrClip,
            hasExplicitCleanSource = hasExplicitCleanSource,
            hasTrustedDigitalSource = hasTrustedDigitalSource,
            audioLanguage = audioLang,
            audioChannels = channels,
            hdrTag = hdr,
            seeders = seeders,
            hasSubtitles = hasSubs || forcedLabel.isNotBlank(),
            forcedSubtitlesLabel = forcedLabel,
            title = if (quality.isNotBlank()) "$sourceFamily · $quality" else sourceFamily,
            description = cleanBadgeParts.joinToString(" · "),
        )
    }

    fun enrichLiveSportStream(raw: StreamSource, index: Int): StreamSource {
        val combined = "${raw.title} ${raw.description}"
        val lang = raw.audioLanguage.ifBlank { extractAudioLanguage(combined).ifBlank { "EN" } }
        val quality = normalizeQuality(raw.qualityTag.ifBlank { extractQuality(combined) }).ifBlank { "HD" }
        val fps = raw.fpsTag.ifBlank { extractFps(combined) }
        val sourceLabel = raw.providerName.trim()
            .takeIf { it.isNotBlank() && !it.equals("Live Sports", ignoreCase = true) }
        val displayName = if (sourceLabel != null) {
            "$sourceLabel · Stream ${index + 1} — $lang"
        } else {
            "Stream ${index + 1} — $lang"
        }
        val cleanDesc = listOfNotNull(
            lang.takeIf { it.isNotBlank() },
            quality.takeIf { it.isNotBlank() },
            fps.takeIf { it.isNotBlank() },
            "LIVE",
        ).joinToString(" · ")

        return raw.copy(
            isLive = true,
            isHls = raw.isHls || raw.url.contains(".m3u8", ignoreCase = true),
            qualityTag = quality,
            audioLanguage = lang,
            fpsTag = fps,
            displayServerName = displayName,
            serverGroupKey = "live_${raw.providerId}_${index}",
            title = displayName,
            description = cleanDesc,
        )
    }

    /**
     * Groups enriched streams by server family/profile and deduplicates quality variants
     * (4K, 1080p, 720p, 480p, 360p) into clean `StreamServerGroup` entries for the Servers tab,
     * sorted so servers matching [preferredLanguage] (VFQ -> French -> Multi when French is preferred)
     * appear at the top.
     */
    fun groupStreamsByServer(
        streams: List<StreamSource>,
        preferredLanguage: String = "en",
    ): List<StreamServerGroup> {
        val enriched = streams.mapIndexed { idx, s ->
            if (s.displayServerName.isBlank()) enrichStream(s, idx) else s
        }
        val ranked = TorBoxProvider.rankStreams(enriched, preferredLanguage = preferredLanguage)
        val buckets = LinkedHashMap<String, MutableList<StreamSource>>()
        for (s in ranked) {
            val key = s.serverGroupKey.ifBlank { s.id }
            buckets.getOrPut(key) { ArrayList() }.add(s)
        }

        var serverCounter = 0
        return buckets.entries.map { (key, list) ->
            // Keep the highest-scoring / cleanest variant per resolution within each server group
            val dedupedByQuality = LinkedHashMap<String, StreamSource>()
            for (item in list) {
                val q = item.qualityTag.ifBlank { "Auto" }
                if (!dedupedByQuality.containsKey(q)) {
                    dedupedByQuality[q] = item
                }
            }
            val orderedVariants = dedupedByQuality.values.sortedBy { v ->
                val idx = QUALITY_ORDER.indexOfFirst { it.equals(v.qualityTag, ignoreCase = true) }
                if (idx >= 0) idx else QUALITY_ORDER.size
            }
            val rep = orderedVariants.first()
            val label = if (rep.isLive) {
                rep.displayServerName
            } else {
                formatSpaceServerLabel(spaceServerName(serverCounter++), rep.displayServerName)
            }
            StreamServerGroup(
                groupKey = key,
                displayName = label,
                isCached = rep.isCached,
                audioLanguage = rep.audioLanguage,
                audioChannels = rep.audioChannels,
                hdrTag = rep.hdrTag,
                fpsTag = rep.fpsTag,
                seeders = if (rep.isCached) null else rep.seeders,
                hasSubtitles = orderedVariants.any { it.hasSubtitles },
                forcedSubtitlesLabel = orderedVariants.firstOrNull { it.forcedSubtitlesLabel.isNotBlank() }?.forcedSubtitlesLabel.orEmpty(),
                isCamRip = orderedVariants.all { it.isCamRip },
                variants = orderedVariants,
            )
        }
    }

    fun pickBestStreamForPreferredQuality(
        streams: List<StreamSource>,
        preferredQuality: String,
        preferredLanguage: String = "en",
    ): StreamSource? {
        if (streams.isEmpty()) return null
        val enriched = streams.mapIndexed { idx, s ->
            if (s.displayServerName.isBlank()) enrichStream(s, idx) else s
        }
        val nonDownloading = enriched.filterNot { TorBoxProvider.isUncachedOrDownloadingTorBoxStream(it) }
            .ifEmpty { enriched }
        val cached = nonDownloading.filter { it.isCached || TorBoxProvider.isInstantCachedStream(it) }
            .ifEmpty { nonDownloading }
        val ranked = TorBoxProvider.rankStreams(cached, preferredLanguage = preferredLanguage)
        if (ranked.isEmpty()) return streams.first()

        // Always honor the best available preferred-language tier first (e.g., VFQ -> French -> Multi -> EN
        // when French is preferred), then choose the best matching quality inside that tier.
        val bestLangTier = ranked.minOf { languagePreferenceRank(it, preferredLanguage) }
        val langTierPool = ranked.filter { languagePreferenceRank(it, preferredLanguage) == bestLangTier }
            .ifEmpty { ranked }

        val pref = preferredQuality.trim()
        if (pref.isEmpty() || pref.equals("Auto", ignoreCase = true) || pref.startsWith("Auto", ignoreCase = true)) {
            return langTierPool.firstOrNull() ?: ranked.first()
        }

        val normalizedPref = normalizeQuality(pref).ifBlank { pref }
        val targetIdx = QUALITY_ORDER.indexOfFirst { it.equals(normalizedPref, ignoreCase = true) }
        if (targetIdx >= 0) {
            langTierPool.firstOrNull { normalizeQuality(it.qualityTag).equals(normalizedPref, ignoreCase = true) }
                ?.let { return it }
            // Fallback to next lower resolution first (better for slower internet), then higher
            for (i in (targetIdx + 1) until QUALITY_ORDER.size) {
                val q = QUALITY_ORDER[i]
                langTierPool.firstOrNull { normalizeQuality(it.qualityTag).equals(q, ignoreCase = true) }?.let { return it }
            }
            for (i in (targetIdx - 1) downTo 0) {
                val q = QUALITY_ORDER[i]
                langTierPool.firstOrNull { normalizeQuality(it.qualityTag).equals(q, ignoreCase = true) }?.let { return it }
            }
        }
        return langTierPool.firstOrNull() ?: ranked.first()
    }

    private data class ParsedAudioSignals(
        val isVfq: Boolean = false,
        val isFrench: Boolean = false,
        val isMulti: Boolean = false,
        val isEnglish: Boolean = false,
        val isOtherExplicit: Boolean = false,
    )

    private fun parseAudioSignals(text: String): ParsedAudioSignals {
        val u = text.uppercase()
        // Strip VOSTFR before checking French audio tags because VOSTFR means original audio + French subtitles.
        val audioText = u.replace(Regex("\\bVOSTFR\\b"), " ")
        val isMulti = Regex("\\b(MULTI|DUAL[ ._-]?AUDIO)\\b").containsMatchIn(audioText)
        val isVfq = text.contains("🇨🇦") ||
            Regex("(?<![A-Z0-9])(VFQ|FR[._-]?CA|FR[._-]?QC|QC|QUEBEC|QUEBECOIS|QUEBECOISE)(?![A-Z0-9])")
                .containsMatchIn(audioText)
        val isFrench = isVfq || text.contains("🇫🇷") ||
            Regex("(?<![A-Z0-9])(TRUEFRENCH|VFF|VFI|VF2|VF|FRENCH|FRANCAIS|FR[._-]?FR|FR)(?![A-Z0-9])")
                .containsMatchIn(audioText)
        val isEnglish = text.contains("🇺🇸") || text.contains("🇬🇧") ||
            Regex("(?<![A-Z0-9])(ENGLISH|ENG|EN)(?![A-Z0-9])").containsMatchIn(audioText)
        val isOtherExplicit = text.contains("🇪🇸") || text.contains("🇲🇽") || text.contains("🇯🇵") ||
            Regex("(?<![A-Z0-9])(SPANISH|LATINO|ESP|JAPANESE|JPN|JP|GERMAN|ITALIAN|RUSSIAN|HINDI|KOREAN)(?![A-Z0-9])")
                .containsMatchIn(audioText)
        return ParsedAudioSignals(
            isVfq = isVfq,
            isFrench = isFrench,
            isMulti = isMulti,
            isEnglish = isEnglish,
            isOtherExplicit = isOtherExplicit && !isEnglish && !isFrench && !isMulti,
        )
    }

    /**
     * Ranks a stream's audio compatibility with the user's preferred content language (lower = better).
     * - French preferred:
     *   0 = VFQ (`VFQ`, `FR-CA`, `QC`, including `MULTI · VFQ`)
     *   1 = Other French (`TRUEFRENCH`, `VFF`, `FRENCH`, `FR`, including `MULTI · FR`)
     *   2 = `MULTI` / `DUAL AUDIO`
     *   3 = English / untagged default
     *   4 = Other non-EN/FR
     * - English preferred:
     *   0 = English / `MULTI` / untagged
     *   1 = French-only dub
     *   2 = Other non-EN/FR
     */
    fun languagePreferenceRank(stream: StreamSource, preferredLanguage: String?): Int {
        val raw = listOf(stream.audioLanguage, stream.title, stream.description)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val sig = parseAudioSignals(raw)
        val preferFrench = AudioLanguageFilter.isFrenchPreference(preferredLanguage)
        return if (preferFrench) {
            when {
                sig.isVfq -> 0
                sig.isFrench -> 1
                sig.isMulti -> 2
                sig.isOtherExplicit -> 4
                else -> 3
            }
        } else {
            when {
                sig.isMulti || sig.isEnglish -> 0
                sig.isFrench -> 1
                sig.isOtherExplicit -> 2
                else -> 0
            }
        }
    }

    /**
     * Detects available EN / FR (and VFQ) audio languages across fetched streams so Details pages
     * can display crisp `EN`, `FR`, or `EN • FR` badges before playback starts.
     */
    fun detectAvailableLanguages(
        streams: List<StreamSource>,
        item: MediaItem? = null,
    ): AvailableLanguagesInfo {
        val pool = streams.filter { it.isDirectPlayable }.ifEmpty { streams }
        if (pool.isEmpty()) return AvailableLanguagesInfo()

        var hasEn = false
        var hasFr = false
        var hasVfq = false

        for (s in pool) {
            val raw = listOf(s.audioLanguage, s.title, s.description)
                .filter { it.isNotBlank() }
                .joinToString(" ")
            val sig = parseAudioSignals(raw)
            if (sig.isVfq) {
                hasVfq = true
                hasFr = true
            }
            if (sig.isFrench) {
                hasFr = true
            }
            if (sig.isMulti) {
                hasEn = true
                // MULTI releases on French/North American debrid trackers carry French alongside English
                // (unless it's explicitly marked Japanese-only anime without French tags).
                if (sig.isFrench || item?.isAnime != true) {
                    hasFr = true
                }
            }
            if (sig.isEnglish) {
                hasEn = true
            }
            if (!sig.isFrench && !sig.isMulti && !sig.isOtherExplicit) {
                // Standard untagged release defaults to original language (English unless explicitly French-original)
                if (item?.originalLanguage.equals("fr", ignoreCase = true)) {
                    hasFr = true
                } else {
                    hasEn = true
                }
            }
        }
        return AvailableLanguagesInfo(hasEnglish = hasEn, hasFrench = hasFr, hasVfq = hasVfq)
    }

    /**
     * Builds the in-player Quality picker options: one best native cached stream per available
     * resolution tier (`4K`, `1080p`, `720p`, `480p`), preserving the currently playing stream
     * for its own tier and preferring the active audio/server family before falling back across
     * all playable cached streams so 1080p and 720p are NEVER hidden behind a 4K-only group.
     */
    fun buildQualityTierOptions(
        streams: List<StreamSource>,
        currentStream: StreamSource? = null,
    ): List<StreamSource> {
        val playable = streams.filter { it.isDirectPlayable }
        if (playable.isEmpty()) return emptyList()
        val enriched = playable.mapIndexed { idx, s ->
            if (s.displayServerName.isBlank()) enrichStream(s, idx) else s
        }
        val ranked = TorBoxProvider.rankStreams(enriched)
        val curEnriched = currentStream?.let { cur ->
            enriched.firstOrNull { it.id == cur.id } ?: enrichStream(cur, 0)
        }
        val curTier = curEnriched?.let { normalizeQuality(it.qualityTag) }.orEmpty()
        val curLang = curEnriched?.audioLanguage.orEmpty()

        val options = ArrayList<StreamSource>(QUALITY_ORDER.size)
        for (tier in QUALITY_ORDER) {
            if (curEnriched != null && curTier.equals(tier, ignoreCase = true)) {
                options.add(curEnriched)
                continue
            }
            val tierMatches = ranked.filter { normalizeQuality(it.qualityTag).equals(tier, ignoreCase = true) }
            if (tierMatches.isEmpty()) continue
            val best = tierMatches.firstOrNull {
                it.isCached && (curLang.isBlank() || it.audioLanguage.equals(curLang, ignoreCase = true))
            } ?: tierMatches.firstOrNull { it.isCached } ?: tierMatches.first()
            options.add(best)
        }
        if (options.isEmpty()) {
            return ranked.distinctBy { it.qualityTag.ifBlank { "Auto" } }
        }
        return options
    }

    fun formatQualityLabel(stream: StreamSource): String {
        val q = normalizeQuality(stream.qualityTag).ifBlank { stream.qualityTag.ifBlank { "Auto" } }
        return listOfNotNull(
            q,
            stream.hdrTag.takeIf { it.isNotBlank() && q == "4K" },
            stream.sizeTag.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
    }

    fun normalizeQuality(raw: String): String {
        val u = raw.uppercase()
        return when {
            u.contains("2160") || u.contains("4K") || u.contains("UHD") -> "4K"
            u.contains("1080") || u.contains("FHD") -> "1080p"
            u.contains("720") -> "720p"
            u.contains("480") || u.contains("SD") -> "480p"
            u.contains("360") -> "360p"
            u.contains("HD") -> "720p"
            else -> ""
        }
    }

    private fun extractQuality(text: String): String {
        val u = text.uppercase()
        return when {
            Regex("\\b(2160P?|4K|UHD|3840X2160)\\b").containsMatchIn(u) -> "4K"
            Regex("\\b(1080P?|FHD|1920X1080)\\b").containsMatchIn(u) -> "1080p"
            Regex("\\b(720P?|1280X720)\\b").containsMatchIn(u) -> "720p"
            Regex("\\b(480P?|854X480|640X480)\\b").containsMatchIn(u) -> "480p"
            Regex("\\b360P?\\b").containsMatchIn(u) -> "360p"
            else -> ""
        }
    }

    private fun extractFileSize(text: String): String {
        val m = Regex("(\\d+(?:\\.\\d+)?)\\s*(GB|MB|GiB|MiB)", RegexOption.IGNORE_CASE).find(text)
            ?: return ""
        val unit = if (m.groupValues[2].startsWith("G", ignoreCase = true)) "GB" else "MB"
        return "${m.groupValues[1]} $unit"
    }

    private fun extractHdrTag(text: String): String {
        val u = text.uppercase()
        return when {
            Regex("\\b(DV|DOLBY[ ._-]?VISION|DOVI)\\b").containsMatchIn(u) &&
                u.contains("HDR10+") -> "DV · HDR10+"
            Regex("\\b(DV|DOLBY[ ._-]?VISION|DOVI)\\b").containsMatchIn(u) -> "DV"
            u.contains("HDR10+") -> "HDR10+"
            Regex("\\bHDR10\\b").containsMatchIn(u) -> "HDR10"
            Regex("\\bHDR\\b").containsMatchIn(u) -> "HDR"
            else -> ""
        }
    }

    private fun extractAudioChannels(text: String): String {
        val u = text.uppercase()
        return when {
            Regex("\\bATMOS\\b").containsMatchIn(u) -> "Atmos"
            Regex("\\b7\\.1\\b").containsMatchIn(u) -> "7.1"
            Regex("\\b5\\.1\\b").containsMatchIn(u) -> "5.1"
            Regex("\\b2\\.0\\b").containsMatchIn(u) -> "2.0"
            else -> ""
        }
    }

    private fun extractAudioLanguage(text: String): String {
        val sig = parseAudioSignals(text)
        val u = text.uppercase()
        val hasEs = text.contains("🇪🇸") || text.contains("🇲🇽") ||
            Regex("\\b(SPANISH|LATINO|ESP)\\b").containsMatchIn(u)
        val hasJa = text.contains("🇯🇵") || Regex("\\b(JAPANESE|JPN|JP)\\b").containsMatchIn(u)

        val hasFrSportsNetwork = Regex("\\b(TVA\\s*SPORTS?|RDS\\d?|BEIN\\s*SPORTS?\\s*FR|CANAL\\+\\s*SPORT)\\b").containsMatchIn(u)

        return when {
            sig.isVfq && (sig.isMulti || sig.isEnglish) -> "Multi · VFQ"
            sig.isVfq -> "VFQ"
            sig.isMulti && sig.isFrench && !sig.isEnglish -> "Multi · FR"
            sig.isMulti || (sig.isEnglish && sig.isFrench) -> "Multi"
            sig.isFrench || hasFrSportsNetwork -> "FR"
            sig.isEnglish -> "EN"
            hasEs -> "ES"
            hasJa -> "JA"
            else -> "EN"
        }
    }

    private fun extractSeeders(text: String): Int? {
        val emojiMatch = Regex("👤\\s*(\\d+)").find(text)
        if (emojiMatch != null) return emojiMatch.groupValues[1].toIntOrNull()
        val labelMatch = Regex("\\b(?:seeders?|S)\\s*[:=]\\s*(\\d+)", RegexOption.IGNORE_CASE).find(text)
        return labelMatch?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun extractFps(text: String): String {
        val m = Regex("\\b(60|59\\.94|50|30|29\\.97)\\s*fps\\b", RegexOption.IGNORE_CASE).find(text)
            ?: return ""
        val normalized = when (m.groupValues[1]) {
            "59.94" -> "60"
            "29.97" -> "30"
            else -> m.groupValues[1]
        }
        return "${normalized}fps"
    }

    private fun extractSubtitleFlags(text: String, hasExternal: Boolean): Pair<Boolean, String> {
        val u = text.uppercase()
        val hasForced = Regex("\\b(FORCED|FOREIGN[ ._-]?PARTS|NON[ ._-]?ENGLISH|SUBFORCED)\\b").containsMatchIn(u)
        val forcedLabel = when {
            !hasForced -> ""
            Regex("\\b(FR|FRENCH|VFF|VFQ)\\b").containsMatchIn(u) &&
                Regex("\\b(EN|ENG|ENGLISH)\\b").containsMatchIn(u) -> "Forced EN/FR"
            Regex("\\b(FR|FRENCH|VFF|VFQ)\\b").containsMatchIn(u) -> "Forced FR"
            else -> "Forced EN"
        }
        val hasSubs = hasExternal || hasForced ||
            Regex("\\b(SUBS?|SUBTITLES?|MULTI[ ._-]?SUB|VOSTFR|CC|SDH)\\b").containsMatchIn(u)
        return hasSubs to forcedLabel
    }
}
