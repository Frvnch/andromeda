package dev.couchplay.shared.data.sources

import dev.couchplay.shared.model.StreamServerGroup
import dev.couchplay.shared.model.StreamSource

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

    fun enrichStream(raw: StreamSource, index: Int): StreamSource {
        if (raw.isLive) return enrichLiveSportStream(raw, index)

        val combined = "${raw.providerName} ${raw.title} ${raw.description}"
        val lower = combined.lowercase()

        val isCached = raw.isCached ||
            raw.providerName.contains("Cloud", ignoreCase = true) ||
            combined.contains("⚡") ||
            combined.contains("[TB+]") ||
            combined.contains("TB+", ignoreCase = true) ||
            combined.contains("TorBox+", ignoreCase = true) ||
            lower.contains("cached") ||
            lower.contains("instant")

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
            audioLang.lowercase().ifBlank { "en" },
            forcedLabel.lowercase(),
        ).joinToString("|")

        val cleanBadgeParts = buildList {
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
        val displayName = "Stream ${index + 1} — $lang"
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
     * (4K, 1080p, 720p, 480p, 360p) into clean `StreamServerGroup` entries for the Servers tab.
     */
    fun groupStreamsByServer(streams: List<StreamSource>): List<StreamServerGroup> {
        val enriched = streams.mapIndexed { idx, s ->
            if (s.displayServerName.isBlank()) enrichStream(s, idx) else s
        }
        val buckets = LinkedHashMap<String, MutableList<StreamSource>>()
        for (s in enriched) {
            val key = s.serverGroupKey.ifBlank { s.id }
            buckets.getOrPut(key) { ArrayList() }.add(s)
        }

        var serverCounter = 1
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
            val label = when {
                rep.isLive -> rep.displayServerName
                rep.displayServerName.startsWith("TorBox Cloud") -> "TorBox Cloud"
                rep.displayServerName.startsWith("TorBox Cache") -> "Server ${serverCounter++} · TorBox Cache"
                else -> "Server ${serverCounter++} · ${rep.displayServerName}"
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
                variants = orderedVariants,
            )
        }
    }

    fun pickBestStreamForPreferredQuality(
        streams: List<StreamSource>,
        preferredQuality: String,
    ): StreamSource? {
        if (streams.isEmpty()) return null
        val enriched = streams.mapIndexed { idx, s ->
            if (s.displayServerName.isBlank()) enrichStream(s, idx) else s
        }
        val cached = enriched.filter { it.isCached || TorBoxProvider.isInstantCachedStream(it) }.ifEmpty { enriched }
        val ranked = TorBoxProvider.rankStreams(cached)

        val pref = preferredQuality.trim()
        if (pref.isEmpty() || pref.equals("Auto", ignoreCase = true) || pref.startsWith("Auto", ignoreCase = true)) {
            return ranked.firstOrNull() ?: streams.first()
        }

        val normalizedPref = normalizeQuality(pref).ifBlank { pref }
        val targetIdx = QUALITY_ORDER.indexOfFirst { it.equals(normalizedPref, ignoreCase = true) }
        if (targetIdx >= 0) {
            ranked.firstOrNull { normalizeQuality(it.qualityTag).equals(normalizedPref, ignoreCase = true) }
                ?.let { return it }
            // Fallback to next lower resolution first (better for slower internet), then higher
            for (i in (targetIdx + 1) until QUALITY_ORDER.size) {
                val q = QUALITY_ORDER[i]
                ranked.firstOrNull { normalizeQuality(it.qualityTag).equals(q, ignoreCase = true) }?.let { return it }
            }
            for (i in (targetIdx - 1) downTo 0) {
                val q = QUALITY_ORDER[i]
                ranked.firstOrNull { normalizeQuality(it.qualityTag).equals(q, ignoreCase = true) }?.let { return it }
            }
        }
        return ranked.firstOrNull() ?: streams.first()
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
            Regex("\\b(2160P?|4K|UHD)\\b").containsMatchIn(u) -> "4K"
            Regex("\\b(1080P?|FHD)\\b").containsMatchIn(u) -> "1080p"
            Regex("\\b720P?\\b").containsMatchIn(u) -> "720p"
            Regex("\\b480P?\\b").containsMatchIn(u) -> "480p"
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
        val u = text.uppercase()
        val hasMulti = Regex("\\b(MULTI|DUAL[ ._-]?AUDIO)\\b").containsMatchIn(u)
        val hasFr = text.contains("🇫🇷") || text.contains("🇨🇦") ||
            Regex("\\b(FRENCH|TRUEFRENCH|VFF|VFQ|VFI|VOSTFR|FR)\\b").containsMatchIn(u)
        val hasEn = text.contains("🇺🇸") || text.contains("🇬🇧") ||
            Regex("\\b(ENGLISH|ENG|EN)\\b").containsMatchIn(u)
        val hasEs = text.contains("🇪🇸") || text.contains("🇲🇽") ||
            Regex("\\b(SPANISH|LATINO|ESP)\\b").containsMatchIn(u)
        val hasJa = text.contains("🇯🇵") || Regex("\\b(JAPANESE|JPN|JP)\\b").containsMatchIn(u)

        return when {
            hasMulti || (hasEn && hasFr) -> "Multi"
            hasFr -> "FR"
            hasEn -> "EN"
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
        val m = Regex("\\b(60|50|30)\\s*fps\\b", RegexOption.IGNORE_CASE).find(text)
        return m?.let { "${it.groupValues[1]}fps" }.orEmpty()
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
