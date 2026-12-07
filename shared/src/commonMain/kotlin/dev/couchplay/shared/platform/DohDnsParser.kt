package dev.couchplay.shared.platform

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class DohAnswerSet(
    val ipv4Addresses: List<String>,
    val minTtlSeconds: Long,
)

/**
 * Pure DNS-over-HTTPS (RFC 8484 JSON) response parser & hostname classifier shared across
 * Android TV, macOS, and Windows resilient DNS resolvers.
 */
object DohDnsParser {
    private val json = Json { ignoreUnknownKeys = true }
    private val ipv4Regex = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")

    fun isPublicDomainForDoh(hostname: String): Boolean {
        val h = hostname.trim().trimEnd('.').lowercase()
        if (h.isEmpty()) return false
        if (h == "localhost" || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".internal")) return false
        if (!h.contains('.')) return false
        if (isValidIpv4Literal(h)) return false
        if (h.contains(':')) return false // IPv6 literal
        return true
    }

    fun isValidIpv4Literal(ip: String): Boolean {
        val match = ipv4Regex.matchEntire(ip.trim()) ?: return false
        val octets = (1..4).map { match.groupValues[it].toIntOrNull() ?: return false }
        return octets.all { it in 0..255 }
    }

    fun isBlockedOrSinkholeIpv4(ip: String): Boolean {
        val clean = ip.trim()
        return clean == "0.0.0.0" || clean.startsWith("127.")
    }

    fun parseIpv4Answers(rawJson: String): DohAnswerSet {
        if (rawJson.isBlank()) return DohAnswerSet(emptyList(), 60L)
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val status = root["Status"]?.jsonPrimitive?.intOrNull ?: -1
            if (status != 0) return DohAnswerSet(emptyList(), 60L)
            val answers = root["Answer"]?.jsonArray ?: return DohAnswerSet(emptyList(), 60L)
            val ips = LinkedHashSet<String>()
            var minTtl = 300L
            for (el in answers) {
                val obj = el.jsonObject
                val type = obj["type"]?.jsonPrimitive?.intOrNull ?: continue
                if (type != 1) continue // IPv4 A record
                val data = obj["data"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
                if (!isValidIpv4Literal(data) || isBlockedOrSinkholeIpv4(data)) continue
                ips.add(data)
                val ttl = obj["TTL"]?.jsonPrimitive?.intOrNull?.toLong()
                if (ttl != null && ttl > 0L) {
                    minTtl = minOf(minTtl, ttl)
                }
            }
            DohAnswerSet(
                ipv4Addresses = ips.toList(),
                minTtlSeconds = minTtl.coerceIn(60L, 300L),
            )
        } catch (_: Throwable) {
            DohAnswerSet(emptyList(), 60L)
        }
    }
}
