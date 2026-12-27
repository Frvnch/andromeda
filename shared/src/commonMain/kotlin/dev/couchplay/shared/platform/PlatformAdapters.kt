package dev.couchplay.shared.platform

import io.ktor.client.HttpClient
import io.ktor.http.encodeURLParameter
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.random.Random

expect fun createPlatformHttpClient(allowRedirects: Boolean = true): HttpClient
expect val supportsLocalFilePicker: Boolean
expect val platformDeviceLabel: String
expect val platformFeedbackKey: String
expect suspend fun pickLocalProfileImage(profileId: String): String?
expect fun showNativeDesktopNotification(title: String, body: String)

interface TextFileStore {
    fun readText(): String?
    fun writeText(content: String)
}

interface KeyValueSecretStore {
    fun putSecret(key: String, value: String)
    fun getSecret(key: String): String
    fun removeSecret(key: String)
}

class InMemoryFileStore : TextFileStore {
    private var text: String? = null
    override fun readText(): String? = text
    override fun writeText(content: String) {
        text = content
    }
}

class InMemorySecretStore : KeyValueSecretStore {
    private val map = mutableMapOf<String, String>()
    override fun putSecret(key: String, value: String) {
        if (value.isBlank()) map.remove(key) else map[key] = value.trim()
    }

    override fun getSecret(key: String): String = map[key] ?: ""
    override fun removeSecret(key: String) {
        map.remove(key)
    }
}

fun currentTimeMillis(): Long = Clock.System.now().toEpochMilliseconds()

fun isoUtcNow(): String {
    val dt = Clock.System.now().toLocalDateTime(TimeZone.UTC)
    fun Int.p2() = toString().padStart(2, '0')
    return "${dt.year}-${dt.monthNumber.p2()}-${dt.dayOfMonth.p2()}T${dt.hour.p2()}:${dt.minute.p2()}:${dt.second.p2()}Z"
}

fun isoUtcFromEpochMs(epochMs: Long): String {
    if (epochMs <= 0L) return isoUtcNow()
    val dt = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.UTC)
    fun Int.p2() = toString().padStart(2, '0')
    return "${dt.year}-${dt.monthNumber.p2()}-${dt.dayOfMonth.p2()}T${dt.hour.p2()}:${dt.minute.p2()}:${dt.second.p2()}Z"
}

fun localDateIsoToday(): String {
    val dt = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
    fun Int.p2() = toString().padStart(2, '0')
    return "${dt.year}-${dt.monthNumber.p2()}-${dt.dayOfMonth.p2()}"
}

fun formatEpochDateTime(epochMs: Long?, isFrench: Boolean = false): String {
    if (epochMs == null || epochMs <= 0L) return if (isFrench) "Jamais" else "Never"
    val dt = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.currentSystemDefault())
    val minPad = dt.minute.toString().padStart(2, '0')
    if (isFrench) {
        val monthsFr = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")
        val monFr = monthsFr.getOrElse(dt.monthNumber - 1) { "janv." }
        val hour24 = dt.hour.toString().padStart(2, '0')
        return "${dt.dayOfMonth} $monFr ${dt.year} · ${hour24}h$minPad"
    }
    val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val mon = months.getOrElse(dt.monthNumber - 1) { "Jan" }
    val hour12 = when {
        dt.hour == 0 -> 12
        dt.hour > 12 -> dt.hour - 12
        else -> dt.hour
    }
    val amPm = if (dt.hour >= 12) "PM" else "AM"
    return "$mon ${dt.dayOfMonth}, ${dt.year} · $hour12:$minPad $amPm"
}

fun formatOneDecimal(value: Double): String {
    val tenths = (value * 10.0).roundToInt()
    val whole = tenths / 10
    val frac = kotlin.math.abs(tenths % 10)
    return "$whole.$frac"
}

fun formatTimeMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    val mPad = m.toString().padStart(2, '0')
    val sPad = s.toString().padStart(2, '0')
    return if (h > 0L) "$h:$mPad:$sPad" else "$m:$sPad"
}

fun urlEncode(value: String): String = value.encodeURLParameter()

fun randomShortId(len: Int = 8): String {
    val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
    return buildString(len) {
        repeat(len) { append(chars[Random.nextInt(chars.length)]) }
    }
}
