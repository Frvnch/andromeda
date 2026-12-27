package dev.couchplay.shared.data.cloud

import dev.couchplay.shared.data.sources.TorBoxProvider
import dev.couchplay.shared.model.StreamSource

internal data class PlaybackRoutes(val selected: StreamSource, val servers: List<StreamSource>)

/** Native players can switch servers themselves. Never give them an unsigned protected alternative. */
internal suspend fun protectedPlayback(
    selected: StreamSource,
    alternatives: List<StreamSource>,
    config: IpRelayConfig,
    signBatch: suspend (List<String>) -> List<String?>,
    signOne: suspend (StreamSource) -> String?,
): PlaybackRoutes? {
    if (!config.enabled || selected.isLive) return PlaybackRoutes(selected, alternatives)
    val candidates = listOf(selected) + alternatives.filter { it.id != selected.id }
    val pending = candidates.filter {
        it.isDirectPlayable && TorBoxProvider.isTorBoxStream(it) &&
            !IpRelayClient.isTrustedStream(it.url, config.workerBaseUrl) && it.headers.isEmpty()
    }.map { it.url }.distinct()
    val byUrl = mutableMapOf<String, String>()
    if (config.isActive) {
        // The Worker accepts up to 30 URLs per request. Keep each response aligned with its batch.
        for (batch in pending.chunked(30)) {
            val signed = signBatch(batch)
            batch.forEachIndexed { index, url ->
                signed.getOrNull(index)?.let { byUrl[url] = it }
            }
        }
    }
    val safe = mutableListOf<StreamSource>()
    for ((index, source) in candidates.withIndex()) {
        if (!TorBoxProvider.isTorBoxStream(source)) {
            safe += source
            continue
        }
        fun trusted(url: String?) = config.isActive && url != null &&
            IpRelayClient.isTrustedStream(url, config.workerBaseUrl)
        var url = if (trusted(source.url)) source.url else byUrl[source.url]
        if (!trusted(url) && index == 0 && config.isActive) url = signOne(source)
        if (!trusted(url)) {
            if (index == 0) {
                println("[IP] video=blocked reason=no_signed_route")
                return null
            }
            continue
        }
        safe += source.copy(url = requireNotNull(url), headers = emptyMap())
    }
    val route = if (IpRelayClient.isTrustedStream(safe.first().url, config.workerBaseUrl)) "worker" else "other_source"
    println("[IP] video=$route servers=${safe.size} omitted=${candidates.size - safe.size}")
    return PlaybackRoutes(safe.first(), safe)
}
