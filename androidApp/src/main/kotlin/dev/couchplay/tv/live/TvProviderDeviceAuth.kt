package dev.couchplay.tv.live

import android.content.Context
import dev.andromeda.tv.BuildConfig
import dev.couchplay.shared.model.LiveSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DeviceAuthChallenge(
    val platform: String,
    val deviceCode: String,
    val userCode: String,
    val qrUrl: String,
    val displayUrl: String,
    val intervalSec: Int,
    val expiresAtMs: Long,
)

sealed interface DevicePollResult {
    data class Pending(val nextIntervalSec: Int) : DevicePollResult
    data class Approved(val displayName: String, val login: String? = null) : DevicePollResult
    data class Failed(val reason: String) : DevicePollResult
}

data class TvProviderAccountSummary(
    val platform: String,
    val displayName: String,
    val login: String? = null,
)

data class ImportedCreatorChannel(
    val name: String,
    val source: LiveSource,
)

/**
 * Strictly on-device storage for official Twitch (`twitch.tv/activate`) and
 * Google/YouTube (`google.com/device`) OAuth tokens & optional app Client IDs.
 *
 * Privacy guarantee: stored in private SharedPreferences on this TV only,
 * NEVER synced to Andromeda Cloud, and preserved automatically across app updates.
 */
class TvProviderAuthStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getTwitchClientId(): String =
        prefs.getString(KEY_TWITCH_CLIENT_ID, "")?.trim().orEmpty()
            .ifBlank { BuildConfig.TWITCH_CLIENT_ID.trim() }

    fun setTwitchClientId(clientId: String) {
        prefs.edit().putString(KEY_TWITCH_CLIENT_ID, clientId.trim()).apply()
    }

    fun getGoogleClientId(): String =
        prefs.getString(KEY_GOOGLE_CLIENT_ID, "")?.trim().orEmpty()
            .ifBlank { BuildConfig.GOOGLE_TV_CLIENT_ID.trim() }

    fun getGoogleClientSecret(): String =
        prefs.getString(KEY_GOOGLE_CLIENT_SECRET, "")?.trim().orEmpty()
            .ifBlank { BuildConfig.GOOGLE_TV_CLIENT_SECRET.trim() }

    fun setGoogleCredentials(clientId: String, clientSecret: String) {
        prefs.edit()
            .putString(KEY_GOOGLE_CLIENT_ID, clientId.trim())
            .putString(KEY_GOOGLE_CLIENT_SECRET, clientSecret.trim())
            .apply()
    }

    fun saveTwitchSession(
        accessToken: String,
        refreshToken: String,
        expiresAtMs: Long,
        userId: String,
        login: String,
        displayName: String,
    ) {
        prefs.edit()
            .putString(KEY_TWITCH_ACCESS, accessToken)
            .putString(KEY_TWITCH_REFRESH, refreshToken)
            .putLong(KEY_TWITCH_EXPIRES, expiresAtMs)
            .putString(KEY_TWITCH_USER_ID, userId)
            .putString(KEY_TWITCH_LOGIN, login)
            .putString(KEY_TWITCH_NAME, displayName)
            .apply()
    }

    fun clearTwitchSession() {
        prefs.edit()
            .remove(KEY_TWITCH_ACCESS)
            .remove(KEY_TWITCH_REFRESH)
            .remove(KEY_TWITCH_EXPIRES)
            .remove(KEY_TWITCH_USER_ID)
            .remove(KEY_TWITCH_LOGIN)
            .remove(KEY_TWITCH_NAME)
            .apply()
    }

    fun getTwitchSummary(): TvProviderAccountSummary? {
        val token = prefs.getString(KEY_TWITCH_ACCESS, null) ?: return null
        if (token.isBlank()) return null
        val name = prefs.getString(KEY_TWITCH_NAME, null)?.takeIf { it.isNotBlank() }
            ?: prefs.getString(KEY_TWITCH_LOGIN, null)?.takeIf { it.isNotBlank() }
            ?: return null
        return TvProviderAccountSummary("twitch", name, prefs.getString(KEY_TWITCH_LOGIN, null))
    }

    fun getTwitchAccessToken(): String? = prefs.getString(KEY_TWITCH_ACCESS, null)?.takeIf { it.isNotBlank() }
    fun getTwitchRefreshToken(): String? = prefs.getString(KEY_TWITCH_REFRESH, null)?.takeIf { it.isNotBlank() }
    fun getTwitchUserId(): String? = prefs.getString(KEY_TWITCH_USER_ID, null)?.takeIf { it.isNotBlank() }
    fun getTwitchLogin(): String? = prefs.getString(KEY_TWITCH_LOGIN, null)?.takeIf { it.isNotBlank() }
    fun getTwitchExpiresAtMs(): Long = prefs.getLong(KEY_TWITCH_EXPIRES, 0L)

    fun saveGoogleSession(
        accessToken: String,
        refreshToken: String,
        expiresAtMs: Long,
        displayName: String,
    ) {
        prefs.edit()
            .putString(KEY_GOOGLE_ACCESS, accessToken)
            .apply {
                if (refreshToken.isNotBlank()) putString(KEY_GOOGLE_REFRESH, refreshToken)
            }
            .putLong(KEY_GOOGLE_EXPIRES, expiresAtMs)
            .putString(KEY_GOOGLE_NAME, displayName)
            .apply()
    }

    fun clearGoogleSession() {
        prefs.edit()
            .remove(KEY_GOOGLE_ACCESS)
            .remove(KEY_GOOGLE_REFRESH)
            .remove(KEY_GOOGLE_EXPIRES)
            .remove(KEY_GOOGLE_NAME)
            .apply()
    }

    fun getGoogleSummary(): TvProviderAccountSummary? {
        val token = prefs.getString(KEY_GOOGLE_ACCESS, null) ?: return null
        if (token.isBlank()) return null
        val name = prefs.getString(KEY_GOOGLE_NAME, null)?.takeIf { it.isNotBlank() } ?: "YouTube"
        return TvProviderAccountSummary("youtube", name)
    }

    fun getGoogleAccessToken(): String? = prefs.getString(KEY_GOOGLE_ACCESS, null)?.takeIf { it.isNotBlank() }
    fun getGoogleRefreshToken(): String? = prefs.getString(KEY_GOOGLE_REFRESH, null)?.takeIf { it.isNotBlank() }
    fun getGoogleExpiresAtMs(): Long = prefs.getLong(KEY_GOOGLE_EXPIRES, 0L)

    companion object {
        private const val PREFS_NAME = "andromeda_tv_live_oauth"
        private const val KEY_TWITCH_CLIENT_ID = "twitch_client_id"
        private const val KEY_TWITCH_ACCESS = "twitch_access"
        private const val KEY_TWITCH_REFRESH = "twitch_refresh"
        private const val KEY_TWITCH_EXPIRES = "twitch_expires"
        private const val KEY_TWITCH_USER_ID = "twitch_user_id"
        private const val KEY_TWITCH_LOGIN = "twitch_login"
        private const val KEY_TWITCH_NAME = "twitch_name"

        private const val KEY_GOOGLE_CLIENT_ID = "google_client_id"
        private const val KEY_GOOGLE_CLIENT_SECRET = "google_client_secret"
        private const val KEY_GOOGLE_ACCESS = "google_access"
        private const val KEY_GOOGLE_REFRESH = "google_refresh"
        private const val KEY_GOOGLE_EXPIRES = "google_expires"
        private const val KEY_GOOGLE_NAME = "google_name"
    }
}

/**
 * Official RFC 8628 Device Authorization Grant client for:
 *  - Twitch (`https://www.twitch.tv/activate`) — Following import + authenticated IRC chat
 *  - Google / YouTube (`https://www.google.com/device`) — YouTube Subscriptions import
 */
class TvProviderDeviceAuthClient(
    private val store: TvProviderAuthStore,
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    // -------------------------------------------------------------------------
    // Twitch (twitch.tv/activate)
    // -------------------------------------------------------------------------

    suspend fun startTwitchDeviceAuth(): Result<DeviceAuthChallenge> = withContext(Dispatchers.IO) {
        val clientId = store.getTwitchClientId()
        if (!TWITCH_CLIENT_ID_REGEX.matches(clientId)) {
            return@withContext Result.failure(IllegalStateException("missing_client_id"))
        }
        runCatching {
            val body = FormBody.Builder()
                .add("client_id", clientId)
                .add("scopes", TWITCH_SCOPES)
                .build()
            val req = Request.Builder()
                .url("https://id.twitch.tv/oauth2/device")
                .post(body)
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = JSONObject(raw)
                if (!resp.isSuccessful || !json.has("device_code")) {
                    error(json.optString("message").ifBlank { "HTTP ${resp.code}" })
                }
                val deviceCode = json.getString("device_code")
                val userCode = json.getString("user_code")
                val verificationUri = json.getString("verification_uri")
                val interval = json.optInt("interval", 5).coerceAtLeast(5)
                val expiresIn = json.optLong("expires_in", 1800L)
                DeviceAuthChallenge(
                    platform = "twitch",
                    deviceCode = deviceCode,
                    userCode = userCode,
                    qrUrl = verificationUri,
                    displayUrl = "twitch.tv/activate",
                    intervalSec = interval,
                    expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L,
                )
            }
        }
    }

    suspend fun pollTwitchDeviceAuth(challenge: DeviceAuthChallenge): DevicePollResult = withContext(Dispatchers.IO) {
        val clientId = store.getTwitchClientId()
        if (clientId.isBlank()) return@withContext DevicePollResult.Failed("missing_client_id")
        if (System.currentTimeMillis() >= challenge.expiresAtMs) {
            return@withContext DevicePollResult.Failed("expired")
        }
        try {
            val body = FormBody.Builder()
                .add("client_id", clientId)
                .add("device_code", challenge.deviceCode)
                .add("scopes", TWITCH_SCOPES)
                .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                .build()
            val req = Request.Builder()
                .url("https://id.twitch.tv/oauth2/token")
                .post(body)
                .build()
            val tokenJson = http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject()
                if (!resp.isSuccessful) {
                    val msg = json.optString("message").lowercase()
                    return@withContext when {
                        msg.contains("authorization_pending") -> DevicePollResult.Pending(challenge.intervalSec)
                        msg.contains("slow_down") -> DevicePollResult.Pending(challenge.intervalSec + 5)
                        msg.contains("expired") -> DevicePollResult.Failed("expired")
                        msg.contains("denied") -> DevicePollResult.Failed("denied")
                        else -> DevicePollResult.Failed(msg.ifBlank { "HTTP ${resp.code}" })
                    }
                }
                json
            }

            val accessToken = tokenJson.optString("access_token")
            val refreshToken = tokenJson.optString("refresh_token")
            val expiresIn = tokenJson.optLong("expires_in", 14400L)
            if (accessToken.isBlank()) return@withContext DevicePollResult.Failed("no_token")

            val userReq = Request.Builder()
                .url("https://api.twitch.tv/helix/users")
                .header("Authorization", "Bearer $accessToken")
                .header("Client-Id", clientId)
                .build()
            val (userId, login, displayName) = http.newCall(userReq).execute().use { resp ->
                val json = JSONObject(resp.body?.string().orEmpty())
                val first = json.optJSONArray("data")?.optJSONObject(0)
                Triple(
                    first?.optString("id").orEmpty(),
                    first?.optString("login").orEmpty(),
                    first?.optString("display_name").orEmpty().ifBlank { first?.optString("login").orEmpty() },
                )
            }
            if (userId.isBlank()) return@withContext DevicePollResult.Failed("user_lookup_failed")

            store.saveTwitchSession(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L,
                userId = userId,
                login = login,
                displayName = displayName,
            )
            DevicePollResult.Approved(displayName = displayName, login = login)
        } catch (t: Throwable) {
            DevicePollResult.Failed(t.message ?: "network_error")
        }
    }

    private suspend fun ensureFreshTwitchToken(): String? = withContext(Dispatchers.IO) {
        val current = store.getTwitchAccessToken() ?: return@withContext null
        val expiresAt = store.getTwitchExpiresAtMs()
        if (expiresAt > System.currentTimeMillis() + 120_000L) return@withContext current

        val refresh = store.getTwitchRefreshToken() ?: return@withContext current
        val clientId = store.getTwitchClientId()
        if (clientId.isBlank()) return@withContext current
        runCatching {
            val body = FormBody.Builder()
                .add("client_id", clientId)
                .add("refresh_token", refresh)
                .add("grant_type", "refresh_token")
                .build()
            val req = Request.Builder()
                .url("https://id.twitch.tv/oauth2/token")
                .post(body)
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use current
                val json = JSONObject(resp.body?.string().orEmpty())
                val newAccess = json.optString("access_token")
                if (newAccess.isBlank()) return@use current
                val newRefresh = json.optString("refresh_token").ifBlank { refresh }
                val expiresIn = json.optLong("expires_in", 14400L)
                store.saveTwitchSession(
                    accessToken = newAccess,
                    refreshToken = newRefresh,
                    expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L,
                    userId = store.getTwitchUserId().orEmpty(),
                    login = store.getTwitchLogin().orEmpty(),
                    displayName = store.getTwitchSummary()?.displayName.orEmpty(),
                )
                newAccess
            }
        }.getOrDefault(current)
    }

    suspend fun importTwitchFollowing(): Result<List<ImportedCreatorChannel>> = withContext(Dispatchers.IO) {
        val clientId = store.getTwitchClientId()
        val userId = store.getTwitchUserId()
        val token = ensureFreshTwitchToken()
        if (clientId.isBlank() || userId.isNullOrBlank() || token.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("not_connected"))
        }
        runCatching {
            val found = mutableListOf<ImportedCreatorChannel>()
            var cursor: String? = null
            for (page in 0 until 15) {
                val url = buildString {
                    append("https://api.twitch.tv/helix/channels/followed?user_id=")
                    append(URLEncoder.encode(userId, "UTF-8"))
                    append("&first=100")
                    if (!cursor.isNullOrBlank()) {
                        append("&after=")
                        append(URLEncoder.encode(cursor, "UTF-8"))
                    }
                }
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $token")
                    .header("Client-Id", clientId)
                    .build()
                val nextCursor = http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val arr = json.optJSONArray("data")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            val login = item.optString("broadcaster_login").trim().lowercase()
                            val name = item.optString("broadcaster_name").trim().ifBlank { login }
                            val id = item.optString("broadcaster_id").trim().takeIf { it.isNotEmpty() }
                            if (login.isNotEmpty()) {
                                found += ImportedCreatorChannel(
                                    name = name,
                                    source = LiveSource(platform = "twitch", channel = login, channelId = id),
                                )
                            }
                        }
                    }
                    json.optJSONObject("pagination")?.optString("cursor")?.takeIf { it.isNotBlank() }
                }
                if (nextCursor == null || nextCursor == cursor) break
                cursor = nextCursor
            }
            found
        }
    }

    // -------------------------------------------------------------------------
    // Google / YouTube (google.com/device)
    // -------------------------------------------------------------------------

    suspend fun startGoogleDeviceAuth(): Result<DeviceAuthChallenge> = withContext(Dispatchers.IO) {
        val clientId = store.getGoogleClientId()
        val clientSecret = store.getGoogleClientSecret()
        if (clientId.isBlank() || clientSecret.isBlank()) {
            return@withContext Result.failure(IllegalStateException("missing_client_id"))
        }
        runCatching {
            val body = FormBody.Builder()
                .add("client_id", clientId)
                .add("scope", YOUTUBE_SCOPE)
                .build()
            val req = Request.Builder()
                .url("https://oauth2.googleapis.com/device/code")
                .post(body)
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = JSONObject(raw)
                if (!resp.isSuccessful || !json.has("device_code")) {
                    error(json.optString("error_description").ifBlank { json.optString("error").ifBlank { "HTTP ${resp.code}" } })
                }
                val deviceCode = json.getString("device_code")
                val userCode = json.getString("user_code")
                val verificationUrl = json.optString("verification_url").ifBlank { "https://www.google.com/device" }
                val qrUrl = json.optString("verification_url_complete").ifBlank { verificationUrl }
                val interval = json.optInt("interval", 5).coerceAtLeast(5)
                val expiresIn = json.optLong("expires_in", 1800L)
                DeviceAuthChallenge(
                    platform = "youtube",
                    deviceCode = deviceCode,
                    userCode = userCode,
                    qrUrl = qrUrl,
                    displayUrl = verificationUrl.removePrefix("https://").removePrefix("www."),
                    intervalSec = interval,
                    expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L,
                )
            }
        }
    }

    suspend fun pollGoogleDeviceAuth(challenge: DeviceAuthChallenge): DevicePollResult = withContext(Dispatchers.IO) {
        val clientId = store.getGoogleClientId()
        val clientSecret = store.getGoogleClientSecret()
        if (clientId.isBlank() || clientSecret.isBlank()) {
            return@withContext DevicePollResult.Failed("missing_client_id")
        }
        if (System.currentTimeMillis() >= challenge.expiresAtMs) {
            return@withContext DevicePollResult.Failed("expired")
        }
        try {
            val body = FormBody.Builder()
                .add("client_id", clientId)
                .add("client_secret", clientSecret)
                .add("device_code", challenge.deviceCode)
                .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                .build()
            val req = Request.Builder()
                .url("https://oauth2.googleapis.com/token")
                .post(body)
                .build()
            val tokenJson = http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject()
                if (!resp.isSuccessful) {
                    val err = json.optString("error").lowercase()
                    return@withContext when (err) {
                        "authorization_pending" -> DevicePollResult.Pending(challenge.intervalSec)
                        "slow_down" -> DevicePollResult.Pending(challenge.intervalSec + 5)
                        "expired_token" -> DevicePollResult.Failed("expired")
                        "access_denied" -> DevicePollResult.Failed("denied")
                        else -> DevicePollResult.Failed(json.optString("error_description").ifBlank { err.ifBlank { "HTTP ${resp.code}" } })
                    }
                }
                json
            }

            val accessToken = tokenJson.optString("access_token")
            val refreshToken = tokenJson.optString("refresh_token")
            val expiresIn = tokenJson.optLong("expires_in", 3600L)
            if (accessToken.isBlank()) return@withContext DevicePollResult.Failed("no_token")

            val displayName = runCatching {
                val meReq = Request.Builder()
                    .url("https://www.googleapis.com/youtube/v3/channels?part=snippet&mine=true")
                    .header("Authorization", "Bearer $accessToken")
                    .build()
                http.newCall(meReq).execute().use { resp ->
                    val json = JSONObject(resp.body?.string().orEmpty())
                    json.optJSONArray("items")?.optJSONObject(0)
                        ?.optJSONObject("snippet")?.optString("title")
                }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "YouTube Account"

            store.saveGoogleSession(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L,
                displayName = displayName,
            )
            DevicePollResult.Approved(displayName = displayName)
        } catch (t: Throwable) {
            DevicePollResult.Failed(t.message ?: "network_error")
        }
    }

    private suspend fun ensureFreshGoogleToken(): String? = withContext(Dispatchers.IO) {
        val current = store.getGoogleAccessToken() ?: return@withContext null
        val expiresAt = store.getGoogleExpiresAtMs()
        if (expiresAt > System.currentTimeMillis() + 120_000L) return@withContext current

        val refresh = store.getGoogleRefreshToken() ?: return@withContext current
        val clientId = store.getGoogleClientId()
        val clientSecret = store.getGoogleClientSecret()
        if (clientId.isBlank() || clientSecret.isBlank()) return@withContext current
        runCatching {
            val body = FormBody.Builder()
                .add("client_id", clientId)
                .add("client_secret", clientSecret)
                .add("refresh_token", refresh)
                .add("grant_type", "refresh_token")
                .build()
            val req = Request.Builder()
                .url("https://oauth2.googleapis.com/token")
                .post(body)
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use current
                val json = JSONObject(resp.body?.string().orEmpty())
                val newAccess = json.optString("access_token")
                if (newAccess.isBlank()) return@use current
                val expiresIn = json.optLong("expires_in", 3600L)
                store.saveGoogleSession(
                    accessToken = newAccess,
                    refreshToken = refresh,
                    expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L,
                    displayName = store.getGoogleSummary()?.displayName ?: "YouTube",
                )
                newAccess
            }
        }.getOrDefault(current)
    }

    suspend fun importYouTubeSubscriptions(): Result<List<ImportedCreatorChannel>> = withContext(Dispatchers.IO) {
        val token = ensureFreshGoogleToken()
        if (token.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("not_connected"))
        }
        runCatching {
            val found = mutableListOf<ImportedCreatorChannel>()
            var pageToken: String? = null
            for (page in 0 until 12) {
                val url = buildString {
                    append("https://www.googleapis.com/youtube/v3/subscriptions?part=snippet&mine=true&maxResults=50")
                    if (!pageToken.isNullOrBlank()) {
                        append("&pageToken=")
                        append(URLEncoder.encode(pageToken, "UTF-8"))
                    }
                }
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $token")
                    .build()
                val next = http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val items = json.optJSONArray("items")
                    if (items != null) {
                        for (i in 0 until items.length()) {
                            val snippet = items.optJSONObject(i)?.optJSONObject("snippet") ?: continue
                            val title = snippet.optString("title").trim()
                            val channelId = snippet.optJSONObject("resourceId")?.optString("channelId")?.trim().orEmpty()
                            if (channelId.startsWith("UC")) {
                                found += ImportedCreatorChannel(
                                    name = title.ifBlank { channelId },
                                    source = LiveSource(platform = "youtube", channel = "channel/$channelId"),
                                )
                            }
                        }
                    }
                    json.optString("nextPageToken").takeIf { it.isNotBlank() }
                }
                if (next == null || next == pageToken) break
                pageToken = next
            }
            found
        }
    }

    companion object {
        private val TWITCH_CLIENT_ID_REGEX = Regex("^[a-zA-Z0-9]{20,64}$")
        private const val TWITCH_SCOPES = "user:read:follows chat:read"
        private const val YOUTUBE_SCOPE = "https://www.googleapis.com/auth/youtube.readonly"
    }
}
