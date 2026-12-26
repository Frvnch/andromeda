package dev.couchplay.shared.model

/**
 * Centralized TMDB image URL builder and resolution capper.
 *
 * Enforces right-sized CDN variants across all platforms (NEVER `original`):
 * - Poster cards: `w342`
 * - Episode stills / landscape cards: `w300` or `w500`
 * - Hero / detail backdrops: `w780` or `w1280` max
 */
object TmdbImageUrls {
    private val TMDB_SIZE_REGEX = Regex("""(https?://image\.tmdb\.org/t/p/)(original|w\d+)(/)""")

    const val POSTER_SIZE = "w342"
    const val SMALL_STILL_SIZE = "w300"
    const val STILL_SIZE = "w500"
    const val BACKDROP_MEDIUM_SIZE = "w780"
    const val BACKDROP_MAX_SIZE = "w1280"

    fun posterUrl(path: String): String = "https://image.tmdb.org/t/p/$POSTER_SIZE$path"

    fun backdropUrl(path: String): String = "https://image.tmdb.org/t/p/$BACKDROP_MAX_SIZE$path"

    /**
     * Rewrites oversized TMDB CDN image URLs (`original`, `w1280`, etc.) to appropriately sized
     * variants up to `w1280` max (NEVER `original`), without upscaling smaller existing variants.
     */
    fun capTmdbUrl(url: String, maxWidthPx: Int): String {
        if (!url.contains("image.tmdb.org/t/p/")) return url
        val targetBucket = when {
            maxWidthPx <= 200 -> "w185"
            maxWidthPx <= 300 -> SMALL_STILL_SIZE
            maxWidthPx <= 360 -> POSTER_SIZE
            maxWidthPx <= 540 -> STILL_SIZE
            maxWidthPx <= 1080 -> BACKDROP_MEDIUM_SIZE
            else -> BACKDROP_MAX_SIZE
        }
        val targetPx = targetBucket.removePrefix("w").toIntOrNull() ?: 780
        return TMDB_SIZE_REGEX.replace(url) { match ->
            val current = match.groupValues[2]
            val currentPx = current.removePrefix("w").toIntOrNull()
            if (currentPx != null && currentPx <= targetPx) {
                match.value
            } else {
                "${match.groupValues[1]}$targetBucket${match.groupValues[3]}"
            }
        }
    }

    fun capPosterUrl(url: String?): String? = url?.let { capTmdbUrl(it, 342) }

    fun capBackdropUrl(url: String?): String? = url?.let { capTmdbUrl(it, 1280) }

    fun capStillUrl(url: String?): String? = url?.let { capTmdbUrl(it, 500) }

    /**
     * Resolves a full-screen hero backdrop URL for large displays (`targetWidthPx > 1280`).
     * TMDB CDN has no `w1920` tier above `w1280` (720p), only `original`; upgrade `>= w500`
     * variants to `original` when requested at >1280px so Retina/1080p hero banners stay sharp,
     * while Coil still bounds the decoded bitmap dimensions. Never upscales small thumbnails.
     */
    fun resolveHeroBackdropUrl(url: String, targetWidthPx: Int): String {
        if (targetWidthPx > 1280 && url.contains("image.tmdb.org/t/p/")) {
            return TMDB_SIZE_REGEX.replace(url) { match ->
                val current = match.groupValues[2]
                val currentPx = current.removePrefix("w").toIntOrNull()
                if (current == "original" || (currentPx != null && currentPx >= 500)) {
                    "${match.groupValues[1]}original${match.groupValues[3]}"
                } else {
                    match.value
                }
            }
        }
        return capTmdbUrl(url, targetWidthPx)
    }

    /**
     * Upgrades a poster fallback URL (often `w342`) when a title genuinely has no 16:9 backdrop
     * so full-screen detail views never stretch a blurry 342px thumbnail across a desktop display.
     */
    fun upgradeFallbackHeroUrl(url: String, targetWidthPx: Int): String {
        if (!url.contains("image.tmdb.org/t/p/")) return url
        val targetBucket = if (targetWidthPx > 1280) "original" else BACKDROP_MAX_SIZE
        return TMDB_SIZE_REGEX.replace(url) { match ->
            "${match.groupValues[1]}$targetBucket${match.groupValues[3]}"
        }
    }
}
