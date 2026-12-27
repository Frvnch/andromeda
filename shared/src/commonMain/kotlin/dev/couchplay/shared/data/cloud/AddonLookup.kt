package dev.couchplay.shared.data.cloud

import dev.couchplay.shared.platform.currentTimeMillis
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** One instance per provider. Keep successful results in memory only, isolated by session and route. */
internal class AddonLookup(private val now: () -> Long = ::currentTimeMillis) {
    private val lock = Mutex()
    private class Entry(val expires: Long, val response: RelayHttpResult)
    private val cache = mutableMapOf<String, Entry>()
    private var route = ""
    private var session = ""
    private var retryAt = 0L

    suspend fun get(
        url: String,
        routeId: String,
        sessionId: String,
        fetch: suspend () -> RelayHttpResult?,
    ): RelayHttpResult? = lock.withLock {
        if (routeId != route || sessionId != session) {
            cache.clear()
            retryAt = 0L
            route = routeId
            session = sessionId
        }
        val time = now()
        cache.entries.removeAll { it.value.expires <= time }
        cache[url]?.let { return it.response }
        if (time < retryAt) return RelayHttpResult(429, "")
        val response = fetch() ?: return null
        val obj = runCatching { Json.parseToJsonElement(response.body) as? JsonObject }.getOrNull()
        val upstream = (obj?.get("upstreamStatus") as? JsonPrimitive)?.intOrNull
        val rows = obj?.get("streams") as? JsonArray
        // ElfHosted can return HTTP 200 and an informational web page as a stream.
        val available = rows?.filterIsInstance<JsonObject>()?.filterNot { row ->
            val message = listOf("name", "title", "description").joinToString(" ") {
                (row[it] as? JsonPrimitive)?.content.orEmpty()
            }
            rateLimit.containsMatchIn(message)
        }
        val limited = available != null && available.size != rows.size
        if (response.statusCode == 429 || upstream == 429 || limited) {
            retryAt = now() + 60_000L
            if (available.isNullOrEmpty()) return RelayHttpResult(429, "")
        }
        val result = if (limited) {
            RelayHttpResult(response.statusCode, JsonObject(mapOf("streams" to JsonArray(available.orEmpty()))).toString())
        } else response
        if (result.statusCode == 200 && !available.isNullOrEmpty() && result.body.length <= 512_000) {
            if (cache.size >= 12) cache.remove(cache.keys.first())
            cache[url] = Entry(now() + 120_000L, result)
        }
        result
    }

    private val rateLimit = Regex("""\brate[\s_-]*limit(?:ed|ing|s)?\b|too many requests""", RegexOption.IGNORE_CASE)
}
