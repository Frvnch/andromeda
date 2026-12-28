package dev.couchplay.shared.data.sources

/**
 * Validates VOD playback duration strictly for TorBox-backed streams so short
 * "downloading torrent" placeholder videos (~30s) or wildly mismatched clips are
 * automatically skipped in favor of the next ranked server.
 *
 * Non-TorBox servers and Live Sports streams ALWAYS pass unconditionally.
 */
object TorBoxDurationValidator {
    const val PLACEHOLDER_MAX_SEC_WITH_RUNTIME = 120.0
    const val MIN_EXPECTED_RUNTIME_FOR_SHORT_CHECK_SEC = 600
    const val PLACEHOLDER_MAX_SEC_NO_RUNTIME = 180.0
    const val MIN_RATIO = 0.55
    const val MAX_RATIO = 2.2

    enum class RejectionReason {
        PLACEHOLDER_SHORT,
        TOO_SHORT,
        TOO_LONG,
    }

    data class Result(
        val valid: Boolean,
        val reason: RejectionReason? = null,
    )

    fun validate(
        isTorBox: Boolean,
        isLive: Boolean,
        actualDurationSec: Double,
        expectedRuntimeSec: Int?,
    ): Result {
        // Strict scope guard: ONLY apply to TorBox VOD streams.
        if (!isTorBox || isLive) return Result(valid = true)
        if (!actualDurationSec.isFinite() || actualDurationSec <= 0.0) return Result(valid = true)

        val expected = expectedRuntimeSec?.takeIf { it > 0 }
        return if (expected != null) {
            when {
                expected >= MIN_EXPECTED_RUNTIME_FOR_SHORT_CHECK_SEC &&
                    actualDurationSec < PLACEHOLDER_MAX_SEC_WITH_RUNTIME ->
                    Result(valid = false, reason = RejectionReason.PLACEHOLDER_SHORT)
                actualDurationSec < expected * MIN_RATIO ->
                    Result(valid = false, reason = RejectionReason.TOO_SHORT)
                actualDurationSec > expected * MAX_RATIO ->
                    Result(valid = false, reason = RejectionReason.TOO_LONG)
                else -> Result(valid = true)
            }
        } else {
            if (actualDurationSec < PLACEHOLDER_MAX_SEC_NO_RUNTIME) {
                Result(valid = false, reason = RejectionReason.PLACEHOLDER_SHORT)
            } else {
                Result(valid = true)
            }
        }
    }

    fun failoverToastMessage(isFrench: Boolean): String = if (isFrench) {
        "Serveur TorBox trop court ou en cache cloud — essai du suivant..."
    } else {
        "TorBox clip too short or caching on cloud — trying next server..."
    }

    fun manualShortClipWarning(isFrench: Boolean, actualDurationSec: Double): String {
        val totalSec = actualDurationSec.toInt().coerceAtLeast(0)
        val mins = totalSec / 60
        val secs = totalSec % 60
        return if (isFrench) {
            "Clip TorBox court (${mins}m ${secs}s) — peut-être un extrait ou en cache cloud"
        } else {
            "Short TorBox clip (${mins}m ${secs}s) — may be a clip or still caching on TorBox cloud"
        }
    }
}
