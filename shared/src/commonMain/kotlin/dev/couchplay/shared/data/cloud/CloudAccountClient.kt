package dev.couchplay.shared.data.cloud

import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaSegment
import dev.couchplay.shared.model.MediaSegmentType
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.MultiSourceRatings
import dev.couchplay.shared.model.ProfileAvatarCatalog
import dev.couchplay.shared.model.HiddenCatalogRule
import dev.couchplay.shared.platform.createPlatformHttpClient
import dev.couchplay.shared.platform.urlEncode
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

class CloudAccountClient(
    private val http: HttpClient = createPlatformHttpClient(),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun adminLogin(
        rawBaseUrl: String,
        passcode: String,
        deviceName: String,
    ): AdminLoginResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank()) return@withContext AdminLoginResult(false, error = "Enter your Andromeda Cloud server URL.")
        if (passcode.isBlank()) return@withContext AdminLoginResult(false, error = "Enter your Admin passcode.")

        try {
            val payload = buildJsonObject {
                put("passcode", passcode.trim())
                put("deviceName", deviceName)
            }
            val resp = http.post("$base/v1/admin/login") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminLoginResult(
                    success = false,
                    error = extractError(obj, "Admin login failed (HTTP ${resp.status.value})"),
                )
            }
            AdminLoginResult(
                success = true,
                adminToken = obj["adminToken"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                hasTorboxKey = obj["hasTorboxKey"]?.jsonPrimitive?.booleanOrNull ?: false,
                torboxUpdatedAt = obj["torboxUpdatedAt"]?.jsonPrimitive?.longOrNull,
            )
        } catch (t: Throwable) {
            AdminLoginResult(false, error = "Could not reach Andromeda Cloud: ${t.message ?: "connection failed"}")
        }
    }

    suspend fun fetchAdminOverview(
        rawBaseUrl: String,
        adminToken: String,
    ): AdminOverviewResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext AdminOverviewResult(false, unauthorized = true, error = "Admin sign-in required.")
        }
        try {
            val resp = http.get("$base/v1/admin/overview") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
            }
            val obj = parseObject(resp.bodyAsText())
            if (resp.status.value == 401 || resp.status.value == 403) {
                return@withContext AdminOverviewResult(
                    success = false,
                    unauthorized = true,
                    error = extractError(obj, "Admin session expired. Please sign in again."),
                )
            }
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminOverviewResult(
                    success = false,
                    error = extractError(obj, "Failed to load managed accounts (HTTP ${resp.status.value})"),
                )
            }
            val users = obj["users"]?.jsonArray?.mapNotNull { el ->
                runCatching { json.decodeFromJsonElement<AdminManagedUser>(el) }.getOrNull()
            }.orEmpty()
            val pendingRequests = obj["pendingRequests"]?.jsonArray?.mapNotNull { el ->
                runCatching { json.decodeFromJsonElement<CodeRequestItem>(el) }.getOrNull()
            }.orEmpty()
            val notifConfig = obj["notifications"]?.let { el ->
                runCatching { json.decodeFromJsonElement<NotificationConfigDto>(el) }.getOrNull()
            } ?: NotificationConfigDto()
            val sportsAddons = obj["sportsAddons"]?.jsonArray?.mapNotNull { el ->
                runCatching { json.decodeFromJsonElement<SportsAddonDto>(el) }.getOrNull()
            }.orEmpty()
            val announcements = obj["announcements"]?.jsonArray?.mapNotNull { el ->
                runCatching { json.decodeFromJsonElement<AdminAnnouncementDto>(el) }.getOrNull()
            }.orEmpty()
            val hiddenTitles = obj["hiddenTitles"]?.jsonArray?.mapNotNull { el ->
                runCatching { json.decodeFromJsonElement<HiddenCatalogRule>(el) }.getOrNull()
            }.orEmpty()
            AdminOverviewResult(
                success = true,
                hasTorboxKey = obj["hasTorboxKey"]?.jsonPrimitive?.booleanOrNull ?: false,
                torboxUpdatedAt = obj["torboxUpdatedAt"]?.jsonPrimitive?.longOrNull,
                hasTmdbKey = obj["hasTmdbKey"]?.jsonPrimitive?.booleanOrNull ?: false,
                streamRoutingMode = obj["streamRoutingMode"]?.jsonPrimitive?.contentOrNull ?: "direct",
                sportsAddons = sportsAddons,
                imdbRatingsLastSync = obj["imdbRatingsLastSync"]?.jsonPrimitive?.longOrNull,
                notifications = notifConfig,
                pendingRequests = pendingRequests,
                users = users,
                announcements = announcements,
                hiddenTitles = hiddenTitles,
                feedbackUnreadCount = obj["feedbackUnreadCount"]?.jsonPrimitive?.intOrNull ?: 0,
                feedbackOpenCount = obj["feedbackOpenCount"]?.jsonPrimitive?.intOrNull ?: 0,
            )
        } catch (t: Throwable) {
            AdminOverviewResult(false, error = "Could not reach Andromeda Cloud: ${t.message ?: "connection failed"}")
        }
    }

    suspend fun saveVaultTorBoxKey(
        rawBaseUrl: String,
        adminToken: String,
        torBoxApiKey: String,
    ): CloudActionResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext CloudActionResult(false, error = "Admin sign-in required.")
        }
        try {
            val payload = buildJsonObject { put("apiKey", torBoxApiKey.trim()) }
            val resp = http.post("$base/v1/admin/torbox-key") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext CloudActionResult(
                    success = false,
                    error = extractError(obj, "Failed to save streaming key to cloud vault."),
                )
            }
            CloudActionResult(
                success = true,
                timestampMs = obj["torboxUpdatedAt"]?.jsonPrimitive?.longOrNull,
            )
        } catch (t: Throwable) {
            CloudActionResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun createManagedUser(
        rawBaseUrl: String,
        adminToken: String,
        username: String,
        avatarColorHex: String,
    ): AdminCreateUserResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext AdminCreateUserResult(false, error = "Admin sign-in required.")
        }
        try {
            val payload = buildJsonObject {
                put("username", username.trim())
                put("avatarColorHex", avatarColorHex)
            }
            val resp = http.post("$base/v1/admin/users") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminCreateUserResult(
                    success = false,
                    error = extractError(obj, "Could not create user (HTTP ${resp.status.value})"),
                )
            }
            val user = obj["user"]?.let { runCatching { json.decodeFromJsonElement<AdminManagedUser>(it) }.getOrNull() }
            AdminCreateUserResult(
                success = true,
                code = obj["code"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                user = user,
            )
        } catch (t: Throwable) {
            AdminCreateUserResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun generateNewUserCode(
        rawBaseUrl: String,
        adminToken: String,
        userId: String,
    ): AdminGenerateCodeResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext AdminGenerateCodeResult(false, error = "Admin sign-in required.")
        }
        try {
            val resp = http.post("$base/v1/admin/users/${urlEncode(userId)}/generate-code") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                setBody("{}")
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminGenerateCodeResult(
                    success = false,
                    error = extractError(obj, "Failed to generate new one-time code."),
                )
            }
            val user = obj["user"]?.let { runCatching { json.decodeFromJsonElement<AdminManagedUser>(it) }.getOrNull() }
            AdminGenerateCodeResult(
                success = true,
                code = obj["code"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                lastCodeGeneratedAt = obj["lastCodeGeneratedAt"]?.jsonPrimitive?.longOrNull,
                user = user,
            )
        } catch (t: Throwable) {
            AdminGenerateCodeResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun setUserRevoked(
        rawBaseUrl: String,
        adminToken: String,
        userId: String,
        revoked: Boolean,
    ): CloudActionResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext CloudActionResult(false, error = "Admin sign-in required.")
        }
        val action = if (revoked) "revoke" else "restore"
        try {
            val resp = http.post("$base/v1/admin/users/${urlEncode(userId)}/$action") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                setBody("{}")
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext CloudActionResult(false, error = extractError(obj, "Action failed."))
            }
            CloudActionResult(true)
        } catch (t: Throwable) {
            CloudActionResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun deleteManagedUser(
        rawBaseUrl: String,
        adminToken: String,
        userId: String,
    ): CloudActionResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext CloudActionResult(false, error = "Admin sign-in required.")
        }
        try {
            val resp = http.delete("$base/v1/admin/users/${urlEncode(userId)}") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext CloudActionResult(false, error = extractError(obj, "Could not delete user."))
            }
            CloudActionResult(true)
        } catch (t: Throwable) {
            CloudActionResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun submitCodeRequest(
        rawBaseUrl: String,
        realName: String,
        requestType: String,
        note: String,
        deviceName: String,
    ): SubmitCodeRequestResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank()) {
            return@withContext SubmitCodeRequestResult(
                success = false,
                error = "Cloud server URL is not configured.",
            )
        }
        try {
            val payload = buildJsonObject {
                put("name", realName.trim())
                put("requestType", requestType)
                put("note", note.trim())
                put("deviceName", deviceName)
            }
            val resp = http.post("$base/v1/requests/code") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext SubmitCodeRequestResult(
                    success = false,
                    error = extractError(obj, "Could not submit request (HTTP ${resp.status.value})"),
                )
            }
            SubmitCodeRequestResult(
                success = true,
                requestId = obj["requestId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                notifiedPhone = obj["notifiedPhone"]?.jsonPrimitive?.booleanOrNull ?: false,
                message = obj["message"]?.jsonPrimitive?.contentOrNull
                    ?: "Request sent. Your Admin will review it and send you a one-time code.",
            )
        } catch (t: Throwable) {
            SubmitCodeRequestResult(false, error = "Could not connect to Andromeda Cloud: ${t.message ?: "offline"}")
        }
    }

    suspend fun approveCodeRequest(
        rawBaseUrl: String,
        adminToken: String,
        requestId: String,
        overrideUsername: String? = null,
    ): AdminApproveRequestResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext AdminApproveRequestResult(false, error = "Admin sign-in required.")
        }
        try {
            val payload = buildJsonObject {
                if (!overrideUsername.isNullOrBlank()) put("username", overrideUsername.trim())
            }
            val resp = http.post("$base/v1/admin/requests/${urlEncode(requestId)}/approve") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminApproveRequestResult(
                    success = false,
                    error = extractError(obj, "Could not approve request."),
                )
            }
            val user = obj["user"]?.let { runCatching { json.decodeFromJsonElement<AdminManagedUser>(it) }.getOrNull() }
            AdminApproveRequestResult(
                success = true,
                code = obj["code"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                user = user,
                isExistingUser = obj["isExistingUser"]?.jsonPrimitive?.booleanOrNull ?: false,
            )
        } catch (t: Throwable) {
            AdminApproveRequestResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun declineCodeRequest(
        rawBaseUrl: String,
        adminToken: String,
        requestId: String,
    ): CloudActionResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext CloudActionResult(false, error = "Admin sign-in required.")
        }
        try {
            val resp = http.post("$base/v1/admin/requests/${urlEncode(requestId)}/decline") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                setBody("{}")
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext CloudActionResult(false, error = extractError(obj, "Could not decline request."))
            }
            CloudActionResult(true)
        } catch (t: Throwable) {
            CloudActionResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun setupPhoneNotifications(
        rawBaseUrl: String,
        adminToken: String,
        enabled: Boolean,
        ntfyTopic: String = "",
    ): AdminNotificationSetupResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext AdminNotificationSetupResult(false, error = "Admin sign-in required.")
        }
        try {
            val payload = buildJsonObject {
                put("enabled", enabled)
                if (ntfyTopic.isNotBlank()) put("ntfyTopic", ntfyTopic.trim())
            }
            val resp = http.post("$base/v1/admin/notifications/setup") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminNotificationSetupResult(
                    success = false,
                    error = extractError(obj, "Failed to update phone notifications."),
                )
            }
            val cfg = obj["notifications"]?.let {
                runCatching { json.decodeFromJsonElement<NotificationConfigDto>(it) }.getOrNull()
            } ?: NotificationConfigDto()
            AdminNotificationSetupResult(success = true, notifications = cfg)
        } catch (t: Throwable) {
            AdminNotificationSetupResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun sendTestPhoneNotification(
        rawBaseUrl: String,
        adminToken: String,
    ): CloudActionResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext CloudActionResult(false, error = "Admin sign-in required.")
        }
        try {
            val resp = http.post("$base/v1/admin/notifications/test") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                setBody("{}")
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext CloudActionResult(false, error = extractError(obj, "Could not send test alert."))
            }
            CloudActionResult(true)
        } catch (t: Throwable) {
            CloudActionResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun redeemOneTimeCode(
        rawBaseUrl: String,
        code: String,
        mode: String? = null,
        deviceName: String,
    ): RedeemInviteResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank()) {
            return@withContext RedeemInviteResult(
                success = false,
                errorCode = "missing_server",
                error = "Cloud server URL is not configured yet. Please contact your Admin.",
            )
        }
        try {
            val payload = buildJsonObject {
                put("code", code.trim())
                if (mode != null) put("mode", mode)
                put("deviceName", deviceName)
            }
            val resp = http.post("$base/v1/auth/redeem") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext RedeemInviteResult(
                    success = false,
                    errorCode = obj["code"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    error = extractError(obj, "Could not verify access code (HTTP ${resp.status.value})"),
                )
            }
            val user = obj["user"]?.let {
                runCatching { json.decodeFromJsonElement<CloudRedeemedUserInfo>(it) }.getOrNull()
            }
            val snapshot = obj["profileState"]?.let {
                runCatching { json.decodeFromJsonElement<CloudProfileSnapshot>(it) }.getOrNull()
            } ?: CloudProfileSnapshot()
            val simklSecrets = obj["simklSecrets"]?.let {
                runCatching { json.decodeFromJsonElement<CloudSimklSecrets>(it) }.getOrNull()
            } ?: CloudSimklSecrets()

            RedeemInviteResult(
                success = true,
                sessionToken = obj["sessionToken"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                isReturningUser = obj["isReturningUser"]?.jsonPrimitive?.booleanOrNull ?: false,
                user = user,
                torboxApiKey = obj["torboxApiKey"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                profileState = snapshot,
                simklSecrets = simklSecrets,
            )
        } catch (t: Throwable) {
            RedeemInviteResult(
                success = false,
                errorCode = "network_error",
                error = "Could not connect to Andromeda Cloud: ${t.message ?: "check internet connection"}",
            )
        }
    }

    suspend fun pullProfileState(
        rawBaseUrl: String,
        sessionToken: String,
    ): PullCloudStateResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || sessionToken.isBlank()) {
            return@withContext PullCloudStateResult(false)
        }
        try {
            val resp = http.get("$base/v1/me/state") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $sessionToken")
            }
            val obj = parseObject(resp.bodyAsText())
            if (resp.status.value == 401 || resp.status.value == 403) {
                return@withContext PullCloudStateResult(
                    success = false,
                    sessionRevoked = true,
                    error = extractError(obj, "Session revoked by Admin."),
                )
            }
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext PullCloudStateResult(false, error = extractError(obj, "Sync failed."))
            }
            val user = obj["user"]?.let {
                runCatching { json.decodeFromJsonElement<CloudRedeemedUserInfo>(it) }.getOrNull()
            }
            val snapshot = obj["profileState"]?.let {
                runCatching { json.decodeFromJsonElement<CloudProfileSnapshot>(it) }.getOrNull()
            } ?: CloudProfileSnapshot()
            val simklSecrets = obj["simklSecrets"]?.let {
                runCatching { json.decodeFromJsonElement<CloudSimklSecrets>(it) }.getOrNull()
            } ?: CloudSimklSecrets()

            PullCloudStateResult(
                success = true,
                user = user,
                torboxApiKey = obj["torboxApiKey"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                profileState = snapshot,
                simklSecrets = simklSecrets,
            )
        } catch (t: Throwable) {
            PullCloudStateResult(false, error = t.message ?: "Offline")
        }
    }

    suspend fun pushProfileState(
        rawBaseUrl: String,
        sessionToken: String,
        avatarColorHex: String,
        avatarImageUrl: String?,
        snapshot: CloudProfileSnapshot,
        simklSecrets: CloudSimklSecrets,
        username: String? = null,
        avatarId: String? = null,
    ): CloudActionResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || sessionToken.isBlank()) {
            return@withContext CloudActionResult(false)
        }
        try {
            val cleanAvatarId = ProfileAvatarCatalog.sanitizeAvatarId(avatarId)
            val payload = buildJsonObject {
                if (!username.isNullOrBlank()) put("username", username.trim())
                if (cleanAvatarId != null) put("avatarId", cleanAvatarId)
                put("avatarColorHex", avatarColorHex)
                if (avatarImageUrl != null &&
                    (avatarImageUrl.startsWith("http://", true) || avatarImageUrl.startsWith("https://", true))
                ) {
                    put("avatarImageUrl", avatarImageUrl)
                }
                put("profileState", json.encodeToJsonElement(snapshot))
                put("simklSecrets", json.encodeToJsonElement(simklSecrets))
            }
            val resp = http.put("$base/v1/me/state") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $sessionToken")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext CloudActionResult(false, error = extractError(obj, "Cloud backup failed."))
            }
            CloudActionResult(
                success = true,
                timestampMs = obj["lastSyncedAt"]?.jsonPrimitive?.longOrNull,
            )
        } catch (t: Throwable) {
            CloudActionResult(false, error = t.message ?: "Offline")
        }
    }

    private suspend fun fetchSportsManifestDirect(rawUrl: String): JsonObject? {
        var clean = rawUrl.trim()
        if (clean.isBlank()) return null
        if (clean.startsWith("stremio://", ignoreCase = true)) {
            clean = "https://" + clean.substring("stremio://".length)
        }
        if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
            clean = "https://$clean"
        }
        clean = clean.trimEnd('/')
        if (!clean.endsWith("/manifest.json", ignoreCase = true)) {
            clean = "$clean/manifest.json"
        }
        return runCatching {
            val resp = http.get(clean) {
                header("Accept", "application/json")
                header("User-Agent", "Andromeda/2.0")
            }
            if (!resp.status.isSuccess()) return@runCatching null
            json.parseToJsonElement(resp.bodyAsText()).jsonObject
        }.getOrNull()
    }

    suspend fun verifySportsAddon(
        rawBaseUrl: String,
        adminToken: String,
        manifestUrl: String,
    ): AdminSportsAddonsResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) return@withContext AdminSportsAddonsResult(false, error = "Admin sign-in required.")
        try {
            val directManifest = fetchSportsManifestDirect(manifestUrl)
            val payload = buildJsonObject {
                put("manifestUrl", manifestUrl.trim())
                if (directManifest != null) put("manifestJson", directManifest)
            }
            val resp = http.post("$base/v1/admin/sports-addons/verify") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminSportsAddonsResult(false, error = extractError(obj, "Manifest validation failed."))
            }
            val preview = obj["manifest"]?.let {
                runCatching { json.decodeFromJsonElement<SportsManifestPreview>(it) }.getOrNull()
            }
            AdminSportsAddonsResult(success = true, manifest = preview)
        } catch (t: Throwable) {
            AdminSportsAddonsResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun addSportsAddon(
        rawBaseUrl: String,
        adminToken: String,
        manifestUrl: String,
    ): AdminSportsAddonsResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) return@withContext AdminSportsAddonsResult(false, error = "Admin sign-in required.")
        try {
            val directManifest = fetchSportsManifestDirect(manifestUrl)
            val payload = buildJsonObject {
                put("manifestUrl", manifestUrl.trim())
                if (directManifest != null) put("manifestJson", directManifest)
            }
            val resp = http.post("$base/v1/admin/sports-addons") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminSportsAddonsResult(false, error = extractError(obj, "Failed to install add-on."))
            }
            val preview = obj["manifest"]?.let {
                runCatching { json.decodeFromJsonElement<SportsManifestPreview>(it) }.getOrNull()
            }
            val addons = obj["sportsAddons"]?.jsonArray?.mapNotNull {
                runCatching { json.decodeFromJsonElement<SportsAddonDto>(it) }.getOrNull()
            }.orEmpty()
            AdminSportsAddonsResult(success = true, manifest = preview, sportsAddons = addons)
        } catch (t: Throwable) {
            AdminSportsAddonsResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun updateSportsAddon(
        rawBaseUrl: String,
        adminToken: String,
        addonId: String,
        enabled: Boolean? = null,
        refresh: Boolean = false,
    ): AdminSportsAddonsResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) return@withContext AdminSportsAddonsResult(false, error = "Admin sign-in required.")
        try {
            val payload = buildJsonObject {
                if (enabled != null) put("enabled", enabled)
                if (refresh) put("refresh", true)
            }
            val resp = http.patch("$base/v1/admin/sports-addons/${urlEncode(addonId)}") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminSportsAddonsResult(false, error = extractError(obj, "Failed to update add-on."))
            }
            val addons = obj["sportsAddons"]?.jsonArray?.mapNotNull {
                runCatching { json.decodeFromJsonElement<SportsAddonDto>(it) }.getOrNull()
            }.orEmpty()
            AdminSportsAddonsResult(success = true, sportsAddons = addons)
        } catch (t: Throwable) {
            AdminSportsAddonsResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun deleteSportsAddon(
        rawBaseUrl: String,
        adminToken: String,
        addonId: String,
    ): AdminSportsAddonsResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) return@withContext AdminSportsAddonsResult(false, error = "Admin sign-in required.")
        try {
            val resp = http.delete("$base/v1/admin/sports-addons/${urlEncode(addonId)}") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminSportsAddonsResult(false, error = extractError(obj, "Failed to remove add-on."))
            }
            val addons = obj["sportsAddons"]?.jsonArray?.mapNotNull {
                runCatching { json.decodeFromJsonElement<SportsAddonDto>(it) }.getOrNull()
            }.orEmpty()
            AdminSportsAddonsResult(success = true, sportsAddons = addons)
        } catch (t: Throwable) {
            AdminSportsAddonsResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun setStreamRoutingMode(
        rawBaseUrl: String,
        adminToken: String,
        mode: String,
    ): CloudActionResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) return@withContext CloudActionResult(false, error = "Admin sign-in required.")
        try {
            val payload = buildJsonObject { put("mode", mode) }
            val resp = http.put("$base/v1/admin/stream-routing") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext CloudActionResult(false, error = extractError(obj, "Failed to update stream routing mode."))
            }
            CloudActionResult(success = true, timestampMs = obj["updatedAt"]?.jsonPrimitive?.longOrNull)
        } catch (t: Throwable) {
            CloudActionResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun saveVaultTmdbKey(
        rawBaseUrl: String,
        adminToken: String,
        apiKey: String,
    ): CloudActionResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) return@withContext CloudActionResult(false, error = "Admin sign-in required.")
        try {
            val payload = buildJsonObject { put("apiKey", apiKey.trim()) }
            val resp = http.post("$base/v1/admin/tmdb-key") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext CloudActionResult(false, error = extractError(obj, "Failed to save TMDB API key."))
            }
            CloudActionResult(success = true, timestampMs = obj["updatedAt"]?.jsonPrimitive?.longOrNull)
        } catch (t: Throwable) {
            CloudActionResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun fetchRuntimeConfig(
        rawBaseUrl: String,
        sessionToken: String,
    ): RuntimeConfigResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || sessionToken.isBlank()) return@withContext RuntimeConfigResult(false)
        try {
            val resp = http.get("$base/v1/config/runtime") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $sessionToken")
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext RuntimeConfigResult(false, error = extractError(obj, "Could not load runtime config."))
            }
            val addons = obj["sportsAddons"]?.jsonArray?.mapNotNull {
                runCatching { json.decodeFromJsonElement<SportsAddonDto>(it) }.getOrNull()
            }.orEmpty()
            RuntimeConfigResult(
                success = true,
                streamRoutingMode = obj["streamRoutingMode"]?.jsonPrimitive?.contentOrNull ?: "direct",
                hasTmdbKey = obj["hasTmdbKey"]?.jsonPrimitive?.booleanOrNull ?: false,
                sportsAddons = addons,
            )
        } catch (t: Throwable) {
            RuntimeConfigResult(false, error = t.message ?: "Offline")
        }
    }

    suspend fun signProxiedStreamUrl(
        rawBaseUrl: String,
        sessionToken: String,
        streamUrl: String,
        kind: String,
        headers: Map<String, String> = emptyMap(),
    ): SignStreamResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || sessionToken.isBlank()) return@withContext SignStreamResult(false)
        try {
            val payload = buildJsonObject {
                put("url", streamUrl)
                put("kind", kind)
                if (headers.isNotEmpty()) {
                    put("headers", buildJsonObject {
                        headers.forEach { (k, v) -> put(k, v) }
                    })
                }
            }
            val resp = http.post("$base/v1/stream/sign") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $sessionToken")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext SignStreamResult(
                    success = false,
                    error = extractError(obj, "Could not sign stream proxy URL."),
                    statusCode = resp.status.value,
                )
            }
            SignStreamResult(
                success = true,
                proxiedUrl = obj["proxiedUrl"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                expiresInSec = obj["expiresInSec"]?.jsonPrimitive?.intOrNull ?: 14400,
                statusCode = resp.status.value,
            )
        } catch (t: Throwable) {
            SignStreamResult(false, error = t.message ?: "Offline")
        }
    }

    suspend fun signProxiedStreamUrlsBatch(
        rawBaseUrl: String,
        sessionToken: String,
        streamUrls: List<String>,
        headers: Map<String, String> = emptyMap(),
    ): BatchSignStreamsResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || sessionToken.isBlank() || streamUrls.isEmpty()) {
            return@withContext BatchSignStreamsResult(false)
        }
        try {
            val payload = buildJsonObject {
                put("urls", buildJsonArray {
                    streamUrls.take(30).forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
                })
                if (headers.isNotEmpty()) {
                    put("headers", buildJsonObject {
                        headers.forEach { (k, v) -> put(k, v) }
                    })
                }
            }
            val resp = http.post("$base/v1/stream/sign-batch") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $sessionToken")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext BatchSignStreamsResult(
                    success = false,
                    error = extractError(obj, "Could not sign stream relay URLs."),
                    statusCode = resp.status.value,
                )
            }
            val urls = obj["proxiedUrls"]?.jsonArray?.map { el ->
                runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()
            }.orEmpty()
            BatchSignStreamsResult(
                success = true,
                proxiedUrls = urls,
                expiresInSec = obj["expiresInSec"]?.jsonPrimitive?.intOrNull ?: 14400,
                statusCode = resp.status.value,
            )
        } catch (t: Throwable) {
            BatchSignStreamsResult(false, error = t.message ?: "Offline")
        }
    }

    suspend fun lookupImdbRatings(
        rawBaseUrl: String,
        imdbIds: List<String>,
    ): Map<String, ImdbRatingDto> = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        val clean = imdbIds.filter { it.startsWith("tt") }.distinct().take(150)
        if (base.isBlank() || clean.isEmpty()) return@withContext emptyMap()
        try {
            val payload = buildJsonObject {
                put("ids", buildJsonArray { clean.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
            }
            val resp = http.post("$base/v1/ratings/imdb") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext emptyMap()
            }
            val ratingsObj = obj["ratings"]?.jsonObject ?: return@withContext emptyMap()
            val out = LinkedHashMap<String, ImdbRatingDto>()
            for ((k, v) in ratingsObj) {
                val rObj = v.jsonObject
                val r = rObj["rating"]?.jsonPrimitive?.doubleOrNull ?: continue
                val votes = rObj["votes"]?.jsonPrimitive?.intOrNull ?: 0
                out[k] = ImdbRatingDto(rating = r, votes = votes)
            }
            out
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    suspend fun fetchSeriesGraphRatings(
        rawBaseUrl: String,
        idParam: String,
    ): SeriesGraphShowRatings = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl).ifBlank { DEFAULT_CLOUD_BASE_URL }
        val cleanId = idParam.trim().removePrefix("tmdb:")
        if (base.isBlank() || cleanId.isBlank()) {
            return@withContext SeriesGraphShowRatings(notFound = true)
        }
        try {
            val resp = http.get("$base/ratings/tv/$cleanId") {
                header("Accept", "application/json")
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext SeriesGraphShowRatings(notFound = true)
            }
            val episodes = obj["episodes"]?.jsonArray?.mapNotNull { el ->
                val epObj = el as? JsonObject ?: return@mapNotNull null
                val season = epObj["season"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                val episode = epObj["episode"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                val rating = epObj["rating"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                val votes = epObj["votes"]?.jsonPrimitive?.intOrNull ?: 0
                if (season <= 0 || episode <= 0 || rating <= 0.0) return@mapNotNull null
                SeriesGraphEpisodeRating(
                    season = season,
                    episode = episode,
                    rating = rating,
                    votes = votes.coerceAtLeast(0),
                )
            }.orEmpty()
            val attrObj = obj["attribution"] as? JsonObject
            val attribution = attrObj?.let { a ->
                val url = a["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val icon = a["icon"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val text = a["text"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "Series Graph"
                val required = a["required"]?.jsonPrimitive?.booleanOrNull ?: true
                if (url.isNotBlank() || icon.isNotBlank()) {
                    SeriesGraphAttribution(text = text, icon = icon, url = url, required = required)
                } else {
                    null
                }
            }
            SeriesGraphShowRatings(
                tmdbId = obj["tmdbId"]?.jsonPrimitive?.intOrNull,
                notFound = obj["notFound"]?.jsonPrimitive?.booleanOrNull ?: episodes.isEmpty(),
                showRating = obj["showRating"]?.jsonPrimitive?.doubleOrNull,
                showVotes = obj["showVotes"]?.jsonPrimitive?.intOrNull ?: 0,
                episodes = episodes,
                attribution = attribution,
            )
        } catch (_: Throwable) {
            SeriesGraphShowRatings(notFound = true)
        }
    }

    suspend fun searchAi(
        rawBaseUrl: String,
        query: String,
        lang: String = "en",
    ): AiSearchResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl).ifBlank { DEFAULT_CLOUD_BASE_URL }
        val cleanQuery = query.trim().take(160)
        if (base.isBlank() || cleanQuery.length < 2) {
            return@withContext AiSearchResult(fallback = true)
        }
        val cleanLang = if (lang.trim().startsWith("fr", ignoreCase = true)) "fr" else "en"
        try {
            val resp = http.get("$base/search/ai?q=${urlEncode(cleanQuery)}&lang=$cleanLang") {
                header("Accept", "application/json")
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AiSearchResult(fallback = true)
            }
            val fallback = obj["fallback"]?.jsonPrimitive?.booleanOrNull ?: false
            val modeRaw = obj["mode"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val mode = if (modeRaw.equals("typo_fix", ignoreCase = true)) {
                AiSearchMode.TYPO_FIX
            } else {
                AiSearchMode.RECOMMENDATIONS
            }
            val correctedQuery = obj["correctedQuery"]?.jsonPrimitive?.contentOrNull
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            val items = obj["results"]?.jsonArray?.mapNotNull { el ->
                val card = el as? JsonObject ?: return@mapNotNull null
                val title = card["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                val rawType = card["type"]?.jsonPrimitive?.contentOrNull
                    ?: card["mediaType"]?.jsonPrimitive?.contentOrNull
                    ?: "movie"
                val mediaType = if (
                    rawType.equals("series", ignoreCase = true) ||
                    rawType.equals("tv", ignoreCase = true)
                ) {
                    MediaType.SERIES
                } else {
                    MediaType.MOVIE
                }
                val tmdbId = card["tmdbId"]?.jsonPrimitive?.contentOrNull
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() && it != "null" }
                val imdbId = card["imdbId"]?.jsonPrimitive?.contentOrNull
                    ?.trim()
                    ?.takeIf { it.startsWith("tt", ignoreCase = true) }
                val id = card["id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                    ?: tmdbId?.let { "tmdb:$it" }
                    ?: imdbId
                    ?: return@mapNotNull null
                val year = card["year"]?.jsonPrimitive?.intOrNull
                    ?: card["year"]?.jsonPrimitive?.contentOrNull?.take(4)?.toIntOrNull()
                val rating = card["rating"]?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
                val posterUrl = card["posterUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val backdropUrl = card["backdropUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val overview = card["overview"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val releaseDate = card["releaseDate"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val genres = card["genres"]?.jsonArray
                    ?.mapNotNull { g -> g.jsonPrimitive.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } }
                    .orEmpty()
                val origLang = card["originalLanguage"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

                MediaItem(
                    id = id,
                    sourceId = "src_tmdb",
                    type = mediaType,
                    title = title,
                    year = year,
                    rating = rating,
                    posterUrl = posterUrl,
                    backdropUrl = backdropUrl,
                    overview = overview,
                    genres = genres,
                    imdbId = imdbId,
                    tmdbId = tmdbId,
                    releaseDate = releaseDate,
                    isLiveEvent = false,
                    originalLanguage = origLang,
                )
            }.orEmpty()

            AiSearchResult(
                mode = mode,
                correctedQuery = correctedQuery,
                results = items,
                fallback = fallback,
            )
        } catch (_: Throwable) {
            AiSearchResult(fallback = true)
        }
    }

    suspend fun submitFeedback(
        rawBaseUrl: String,
        sessionToken: String,
        category: String,
        subject: String,
        message: String,
        profileName: String,
        platform: String,
        appVersion: String,
        appLanguage: String,
    ): SubmitFeedbackResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl).ifBlank { DEFAULT_CLOUD_BASE_URL }
        if (base.isBlank() || sessionToken.isBlank()) {
            return@withContext SubmitFeedbackResult(
                success = false,
                error = "Sign in to Andromeda Cloud before sending feedback.",
            )
        }
        try {
            val payload = buildJsonObject {
                put("category", category.trim().lowercase())
                put("subject", subject.trim().take(140))
                put("message", message.trim().take(2000))
                put("profileName", profileName.trim().take(60))
                put("platform", platform.trim().lowercase())
                put("appVersion", appVersion.trim().take(40))
                put("appLanguage", if (appLanguage.startsWith("fr", ignoreCase = true)) "fr" else "en")
            }
            val resp = http.post("$base/feedback") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $sessionToken")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (resp.status.value == 429 || obj["code"]?.jsonPrimitive?.contentOrNull == "rate_limited") {
                return@withContext SubmitFeedbackResult(
                    success = false,
                    rateLimited = true,
                    error = extractError(obj, "Too many reports submitted recently. Please wait a few minutes."),
                )
            }
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext SubmitFeedbackResult(
                    success = false,
                    error = extractError(obj, "Could not send report (HTTP ${resp.status.value})"),
                )
            }
            val report = obj["report"]?.let { el ->
                runCatching { json.decodeFromJsonElement<FeedbackReportDto>(el) }.getOrNull()
            }
            SubmitFeedbackResult(success = true, report = report)
        } catch (t: Throwable) {
            SubmitFeedbackResult(
                success = false,
                error = "Could not connect to Andromeda Cloud: ${t.message ?: "offline"}",
            )
        }
    }

    suspend fun fetchAdminFeedbackUnreadCount(
        rawBaseUrl: String,
        adminToken: String,
    ): AdminFeedbackUnreadResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext AdminFeedbackUnreadResult(false, unauthorized = true, error = "Admin sign-in required.")
        }
        try {
            val resp = http.get("$base/admin/feedback/unread-count") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
            }
            val obj = parseObject(resp.bodyAsText())
            if (resp.status.value == 401 || resp.status.value == 403) {
                return@withContext AdminFeedbackUnreadResult(
                    success = false,
                    unauthorized = true,
                    error = extractError(obj, "Admin access required."),
                )
            }
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminFeedbackUnreadResult(
                    success = false,
                    error = extractError(obj, "Could not check unread reports (HTTP ${resp.status.value})"),
                )
            }
            val latest = obj["latestReport"]?.takeIf { it is JsonObject }?.let { el ->
                runCatching { json.decodeFromJsonElement<FeedbackLatestSummaryDto>(el) }.getOrNull()
            }
            AdminFeedbackUnreadResult(
                success = true,
                unreadCount = obj["unreadCount"]?.jsonPrimitive?.intOrNull ?: 0,
                openCount = obj["openCount"]?.jsonPrimitive?.intOrNull ?: 0,
                latestReport = latest,
            )
        } catch (t: Throwable) {
            AdminFeedbackUnreadResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun fetchAdminFeedback(
        rawBaseUrl: String,
        adminToken: String,
        status: String = "all",
        unreadOnly: Boolean = false,
    ): AdminFeedbackListResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext AdminFeedbackListResult(false, unauthorized = true, error = "Admin sign-in required.")
        }
        try {
            val queryParts = buildList {
                if (status.isNotBlank() && !status.equals("all", ignoreCase = true)) {
                    add("status=${urlEncode(status.trim().lowercase())}")
                }
                if (unreadOnly) add("unreadOnly=1")
            }
            val qs = if (queryParts.isEmpty()) "" else "?" + queryParts.joinToString("&")
            val resp = http.get("$base/admin/feedback$qs") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
            }
            val obj = parseObject(resp.bodyAsText())
            if (resp.status.value == 401 || resp.status.value == 403) {
                return@withContext AdminFeedbackListResult(
                    success = false,
                    unauthorized = true,
                    error = extractError(obj, "Admin access required."),
                )
            }
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminFeedbackListResult(
                    success = false,
                    error = extractError(obj, "Could not load feedback reports (HTTP ${resp.status.value})"),
                )
            }
            val reports = obj["reports"]?.jsonArray?.mapNotNull { el ->
                runCatching { json.decodeFromJsonElement<FeedbackReportDto>(el) }.getOrNull()
            }.orEmpty()
            AdminFeedbackListResult(
                success = true,
                reports = reports,
                unreadCount = obj["unreadCount"]?.jsonPrimitive?.intOrNull ?: 0,
                openCount = obj["openCount"]?.jsonPrimitive?.intOrNull ?: 0,
                activeCount = obj["activeCount"]?.jsonPrimitive?.intOrNull ?: -1,
                resolvedCount = obj["resolvedCount"]?.jsonPrimitive?.intOrNull ?: -1,
                totalCount = obj["totalCount"]?.jsonPrimitive?.intOrNull ?: reports.size,
            )
        } catch (t: Throwable) {
            AdminFeedbackListResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun updateAdminFeedback(
        rawBaseUrl: String,
        adminToken: String,
        reportId: String,
        isRead: Boolean? = null,
        status: String? = null,
        adminNote: String? = null,
    ): AdminFeedbackMutateResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext AdminFeedbackMutateResult(false, unauthorized = true, error = "Admin sign-in required.")
        }
        try {
            val payload = buildJsonObject {
                if (isRead != null) put("isRead", isRead)
                if (status != null) put("status", status.trim().lowercase())
                if (adminNote != null) put("adminNote", adminNote.trim().take(1000))
            }
            val resp = http.patch("$base/admin/feedback/${urlEncode(reportId)}") {
                contentType(ContentType.Application.Json)
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                setBody(json.encodeToString(payload))
            }
            val obj = parseObject(resp.bodyAsText())
            if (resp.status.value == 401 || resp.status.value == 403) {
                return@withContext AdminFeedbackMutateResult(
                    success = false,
                    unauthorized = true,
                    error = extractError(obj, "Admin access required."),
                )
            }
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminFeedbackMutateResult(
                    success = false,
                    error = extractError(obj, "Could not update feedback report."),
                )
            }
            val report = obj["report"]?.let { el ->
                runCatching { json.decodeFromJsonElement<FeedbackReportDto>(el) }.getOrNull()
            }
            AdminFeedbackMutateResult(
                success = true,
                report = report,
                unreadCount = obj["unreadCount"]?.jsonPrimitive?.intOrNull ?: 0,
                openCount = obj["openCount"]?.jsonPrimitive?.intOrNull ?: 0,
                activeCount = obj["activeCount"]?.jsonPrimitive?.intOrNull ?: -1,
                resolvedCount = obj["resolvedCount"]?.jsonPrimitive?.intOrNull ?: -1,
            )
        } catch (t: Throwable) {
            AdminFeedbackMutateResult(false, error = t.message ?: "Connection failed")
        }
    }

    suspend fun deleteAdminFeedback(
        rawBaseUrl: String,
        adminToken: String,
        reportId: String,
    ): AdminFeedbackMutateResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext AdminFeedbackMutateResult(false, unauthorized = true, error = "Admin sign-in required.")
        }
        try {
            val resp = http.delete("$base/admin/feedback/${urlEncode(reportId)}") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
            }
            val obj = parseObject(resp.bodyAsText())
            if (resp.status.value == 401 || resp.status.value == 403) {
                return@withContext AdminFeedbackMutateResult(
                    success = false,
                    unauthorized = true,
                    error = extractError(obj, "Admin access required."),
                )
            }
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminFeedbackMutateResult(
                    success = false,
                    error = extractError(obj, "Could not delete feedback report."),
                )
            }
            AdminFeedbackMutateResult(
                success = true,
                unreadCount = obj["unreadCount"]?.jsonPrimitive?.intOrNull ?: 0,
                openCount = obj["openCount"]?.jsonPrimitive?.intOrNull ?: 0,
                activeCount = obj["activeCount"]?.jsonPrimitive?.intOrNull ?: -1,
                resolvedCount = obj["resolvedCount"]?.jsonPrimitive?.intOrNull ?: -1,
            )
        } catch (t: Throwable) {
            AdminFeedbackMutateResult(false, error = t.message ?: "Connection failed")
        }
    }

    /**
     * Fetches skip-intro / recap / credits timestamps from the Worker's edge-cached
     * TheIntroDB API v4 proxy. Never throws or blocks video playback.
     */
    suspend fun fetchMediaSegments(
        rawBaseUrl: String,
        mediaType: MediaType,
        tmdbId: String,
        season: Int = 0,
        episode: Int = 0,
    ): List<MediaSegment> = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        val cleanTmdb = tmdbId.trim().removePrefix("tmdb:")
        if (base.isBlank() || cleanTmdb.isBlank() || !cleanTmdb.all { it.isDigit() }) {
            return@withContext emptyList()
        }
        val pathType = if (mediaType == MediaType.SERIES) "tv" else "movie"
        val query = if (mediaType == MediaType.SERIES && season > 0 && episode > 0) {
            "?season=$season&episode=$episode"
        } else {
            ""
        }
        try {
            val resp = http.get("$base/v1/segments/$pathType/$cleanTmdb$query") {
                header("Accept", "application/json")
            }
            if (!resp.status.isSuccess()) return@withContext emptyList()
            val obj = parseObject(resp.bodyAsText())
            obj["segments"]?.jsonArray?.mapNotNull { el ->
                val segObj = el as? JsonObject ?: return@mapNotNull null
                val typeStr = segObj["type"]?.jsonPrimitive?.contentOrNull?.lowercase()?.trim() ?: return@mapNotNull null
                val segType = when (typeStr) {
                    "recap" -> MediaSegmentType.RECAP
                    "intro" -> MediaSegmentType.INTRO
                    "credits" -> MediaSegmentType.CREDITS
                    "preview" -> MediaSegmentType.PREVIEW
                    else -> return@mapNotNull null
                }
                val startMs = segObj["startMs"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                val endMs = segObj["endMs"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                if (endMs <= startMs) return@mapNotNull null
                MediaSegment(type = segType, startMs = startMs, endMs = endMs)
            }.orEmpty()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Self-service username change with server-enforced 14-day cooldown (`PATCH /v1/profile/username`).
     */
    suspend fun updateMyUsername(
        rawBaseUrl: String,
        sessionToken: String,
        newUsername: String,
    ): UpdateUsernameResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || sessionToken.isBlank()) {
            return@withContext UpdateUsernameResult(false, error = "Cloud session required.")
        }
        try {
            val payload = buildJsonObject { put("username", newUsername.trim()) }
            val resp = http.patch("$base/v1/profile/username") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $sessionToken")
                contentType(ContentType.Application.Json)
                setBody(payload.toString())
            }
            val obj = parseObject(resp.bodyAsText())
            if (resp.status.value == 429) {
                return@withContext UpdateUsernameResult(
                    success = false,
                    nextAllowedAt = obj["nextAllowedAt"]?.jsonPrimitive?.longOrNull,
                    remainingDays = obj["remainingDays"]?.jsonPrimitive?.intOrNull ?: 1,
                    cooldownActive = true,
                    error = extractError(obj, "Username change is on cooldown."),
                )
            }
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext UpdateUsernameResult(
                    success = false,
                    error = extractError(obj, "Could not update username (HTTP ${resp.status.value})"),
                )
            }
            UpdateUsernameResult(
                success = true,
                username = obj["username"]?.jsonPrimitive?.contentOrNull ?: newUsername.trim(),
                usernameChangedAt = obj["usernameChangedAt"]?.jsonPrimitive?.longOrNull,
                nextAllowedAt = obj["nextAllowedAt"]?.jsonPrimitive?.longOrNull,
            )
        } catch (t: Throwable) {
            UpdateUsernameResult(false, error = "Could not reach Andromeda Cloud: ${t.message ?: "connection failed"}")
        }
    }

    /**
     * Admin rename any user directly (`PATCH /v1/admin/users/:id/username`), bypassing cooldown.
     */
    suspend fun adminRenameUser(
        rawBaseUrl: String,
        adminToken: String,
        userId: String,
        newUsername: String,
    ): AdminUpdateUserResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext AdminUpdateUserResult(false, error = "Admin sign-in required.")
        }
        try {
            val payload = buildJsonObject { put("username", newUsername.trim()) }
            val resp = http.patch("$base/v1/admin/users/${urlEncode(userId)}/username") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                contentType(ContentType.Application.Json)
                setBody(payload.toString())
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminUpdateUserResult(
                    false,
                    error = extractError(obj, "Failed to rename user (HTTP ${resp.status.value})"),
                )
            }
            val user = obj["user"]?.let { runCatching { json.decodeFromJsonElement<AdminManagedUser>(it) }.getOrNull() }
            AdminUpdateUserResult(true, user = user)
        } catch (t: Throwable) {
            AdminUpdateUserResult(false, error = "Could not reach Andromeda Cloud: ${t.message ?: "connection failed"}")
        }
    }

    /**
     * Admin toggle per-user permissions such as `canHostWatchParty` (`PATCH /v1/admin/users/:id/permissions`).
     */
    suspend fun adminUpdateUserPermissions(
        rawBaseUrl: String,
        adminToken: String,
        userId: String,
        canHostWatchParty: Boolean,
    ): AdminUpdateUserResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext AdminUpdateUserResult(false, error = "Admin sign-in required.")
        }
        try {
            val payload = buildJsonObject { put("canHostWatchParty", canHostWatchParty) }
            val resp = http.patch("$base/v1/admin/users/${urlEncode(userId)}/permissions") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                contentType(ContentType.Application.Json)
                setBody(payload.toString())
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminUpdateUserResult(
                    false,
                    error = extractError(obj, "Failed to update permissions (HTTP ${resp.status.value})"),
                )
            }
            val user = obj["user"]?.let { runCatching { json.decodeFromJsonElement<AdminManagedUser>(it) }.getOrNull() }
            AdminUpdateUserResult(true, user = user)
        } catch (t: Throwable) {
            AdminUpdateUserResult(false, error = "Could not reach Andromeda Cloud: ${t.message ?: "connection failed"}")
        }
    }

    /**
     * Fetches active Admin broadcast announcements for the signed-in user (`GET /v1/announcements`).
     */
    suspend fun fetchAnnouncements(
        rawBaseUrl: String,
        sessionToken: String,
    ): List<AdminAnnouncementDto> = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || sessionToken.isBlank()) return@withContext emptyList()
        try {
            val resp = http.get("$base/v1/announcements") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $sessionToken")
            }
            if (!resp.status.isSuccess()) return@withContext emptyList()
            val obj = parseObject(resp.bodyAsText())
            if (obj["ok"]?.jsonPrimitive?.booleanOrNull != true) return@withContext emptyList()
            obj["announcements"]?.jsonArray?.mapNotNull { el ->
                runCatching { json.decodeFromJsonElement<AdminAnnouncementDto>(el) }.getOrNull()
            }.orEmpty()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Admin creates a broadcast announcement (`POST /v1/admin/announcements`) wired to users' 'From Admin' inbox.
     */
    suspend fun adminCreateAnnouncement(
        rawBaseUrl: String,
        adminToken: String,
        title: String,
        message: String,
    ): AdminAnnouncementCreateResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext AdminAnnouncementCreateResult(false, error = "Admin sign-in required.")
        }
        try {
            val payload = buildJsonObject {
                put("title", title.trim())
                put("message", message.trim())
            }
            val resp = http.post("$base/v1/admin/announcements") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                contentType(ContentType.Application.Json)
                setBody(payload.toString())
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext AdminAnnouncementCreateResult(
                    false,
                    error = extractError(obj, "Failed to send announcement (HTTP ${resp.status.value})"),
                )
            }
            val ann = obj["announcement"]?.let {
                runCatching { json.decodeFromJsonElement<AdminAnnouncementDto>(it) }.getOrNull()
            }
            AdminAnnouncementCreateResult(true, announcement = ann)
        } catch (t: Throwable) {
            AdminAnnouncementCreateResult(false, error = "Could not reach Andromeda Cloud: ${t.message ?: "connection failed"}")
        }
    }

    /**
     * Admin deletes a broadcast announcement (`DELETE /v1/admin/announcements/:id`).
     */
    suspend fun adminDeleteAnnouncement(
        rawBaseUrl: String,
        adminToken: String,
        announcementId: String,
    ): CloudActionResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext CloudActionResult(false, error = "Admin sign-in required.")
        }
        try {
            val resp = http.delete("$base/v1/admin/announcements/${urlEncode(announcementId)}") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext CloudActionResult(
                    false,
                    error = extractError(obj, "Failed to delete announcement (HTTP ${resp.status.value})"),
                )
            }
            CloudActionResult(true)
        } catch (t: Throwable) {
            CloudActionResult(false, error = "Could not reach Andromeda Cloud: ${t.message ?: "connection failed"}")
        }
    }

    /**
     * Fetches server-managed hidden catalog rules (`GET /v1/catalog/hidden-titles`) so
     * unwanted or broken titles can be removed globally without shipping a client update.
     */
    suspend fun fetchHiddenCatalogTitles(rawBaseUrl: String): List<HiddenCatalogRule> = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank()) return@withContext emptyList()
        try {
            val resp = http.get("$base/v1/catalog/hidden-titles") {
                header("Accept", "application/json")
            }
            if (!resp.status.isSuccess()) return@withContext emptyList()
            val obj = parseObject(resp.bodyAsText())
            obj["rules"]?.jsonArray?.mapNotNull { el ->
                runCatching { json.decodeFromJsonElement<HiddenCatalogRule>(el) }.getOrNull()
            }.orEmpty()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Admin adds a hidden catalog rule (`POST /v1/admin/hidden-titles`) that immediately
     * hides the title across all users without a client update.
     */
    suspend fun adminCreateHiddenCatalogTitle(
        rawBaseUrl: String,
        adminToken: String,
        title: String,
        tmdbId: String = "",
        imdbId: String = "",
        mediaType: String = "",
        reason: String = "",
    ): Pair<Boolean, Pair<HiddenCatalogRule?, String>> = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext false to (null to "Admin sign-in required.")
        }
        try {
            val payload = buildJsonObject {
                put("title", title.trim())
                put("tmdbId", tmdbId.trim())
                put("imdbId", imdbId.trim())
                put("mediaType", mediaType.trim())
                put("reason", reason.trim())
            }
            val resp = http.post("$base/v1/admin/hidden-titles") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
                contentType(ContentType.Application.Json)
                setBody(payload.toString())
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext false to (null to extractError(obj, "Failed to hide title (HTTP ${resp.status.value})"))
            }
            val rule = obj["rule"]?.let {
                runCatching { json.decodeFromJsonElement<HiddenCatalogRule>(it) }.getOrNull()
            }
            true to (rule to "")
        } catch (t: Throwable) {
            false to (null to "Could not reach Andromeda Cloud: ${t.message ?: "connection failed"}")
        }
    }

    /**
     * Admin removes a hidden catalog rule (`DELETE /v1/admin/hidden-titles/:id`).
     */
    suspend fun adminDeleteHiddenCatalogTitle(
        rawBaseUrl: String,
        adminToken: String,
        ruleId: String,
    ): CloudActionResult = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || adminToken.isBlank()) {
            return@withContext CloudActionResult(false, error = "Admin sign-in required.")
        }
        try {
            val resp = http.delete("$base/v1/admin/hidden-titles/${urlEncode(ruleId)}") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $adminToken")
            }
            val obj = parseObject(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext CloudActionResult(
                    false,
                    error = extractError(obj, "Failed to remove hidden title (HTTP ${resp.status.value})"),
                )
            }
            CloudActionResult(true)
        } catch (t: Throwable) {
            CloudActionResult(false, error = "Could not reach Andromeda Cloud: ${t.message ?: "connection failed"}")
        }
    }

    /**
     * Fetches multi-source ratings (IMDb, Rotten Tomatoes, Metacritic, TMDB) from the Worker's
     * edge-cached MDBList proxy (with D1 IMDb fallback). Never throws or blocks Details loading.
     */
    suspend fun fetchMultiSourceRatings(
        rawBaseUrl: String,
        mediaType: MediaType,
        tmdbId: String,
        imdbIdHint: String? = null,
    ): MultiSourceRatings? = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        val cleanTmdb = tmdbId.trim().removePrefix("tmdb:")
        if (base.isBlank() || cleanTmdb.isBlank() || !cleanTmdb.all { it.isDigit() }) {
            return@withContext null
        }
        val pathType = if (mediaType == MediaType.SERIES) "show" else "movie"
        val querySuffix = imdbIdHint
            ?.trim()
            ?.takeIf { it.startsWith("tt") }
            ?.let { "?imdbId=${urlEncode(it)}" }
            .orEmpty()
        try {
            val resp = http.get("$base/v1/ratings/multi/$pathType/$cleanTmdb$querySuffix") {
                header("Accept", "application/json")
            }
            if (!resp.status.isSuccess()) return@withContext null
            val obj = parseObject(resp.bodyAsText())
            val fallback = obj["fallback"]?.jsonPrimitive?.booleanOrNull ?: true
            val imdbObj = obj["imdb"] as? JsonObject
            val rtObj = obj["rottenTomatoes"] as? JsonObject
            val metaObj = obj["metacritic"] as? JsonObject
            val tmdbObj = obj["tmdb"] as? JsonObject
            MultiSourceRatings(
                fallback = fallback,
                imdbScore = imdbObj?.get("score")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 },
                imdbVotes = imdbObj?.get("votes")?.jsonPrimitive?.intOrNull?.takeIf { it > 0 },
                rtCritics = rtObj?.get("critics")?.jsonPrimitive?.intOrNull?.takeIf { it > 0 },
                rtAudience = rtObj?.get("audience")?.jsonPrimitive?.intOrNull?.takeIf { it > 0 },
                metacriticScore = metaObj?.get("score")?.jsonPrimitive?.intOrNull?.takeIf { it > 0 },
                tmdbScore = tmdbObj?.get("score")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 },
            )
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Fetches the authenticated user's own submitted feedback reports so they receive
     * notifications when an admin resolves or updates a ticket.
     */
    suspend fun fetchMyFeedbackUpdates(
        rawBaseUrl: String,
        sessionToken: String,
    ): List<UserFeedbackUpdateDto> = withContext(Dispatchers.Default) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || sessionToken.isBlank()) return@withContext emptyList()
        try {
            val resp = http.get("$base/v1/feedback/mine") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $sessionToken")
            }
            if (!resp.status.isSuccess()) return@withContext emptyList()
            val obj = parseObject(resp.bodyAsText())
            if (obj["ok"]?.jsonPrimitive?.booleanOrNull != true) return@withContext emptyList()
            obj["reports"]?.jsonArray?.mapNotNull { el ->
                runCatching { json.decodeFromJsonElement<UserFeedbackUpdateDto>(el) }.getOrNull()
            }.orEmpty()
        } catch (_: Throwable) {
            emptyList()
        }
    }


    private fun parseObject(raw: String): JsonObject = runCatching {
        json.parseToJsonElement(raw.ifBlank { "{}" }).jsonObject
    }.getOrDefault(buildJsonObject { })

    private fun extractError(obj: JsonObject, fallback: String): String =
        obj["error"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: fallback

    companion object {
        /**
         * Set this to your deployed Cloudflare Worker URL (e.g. "https://andromeda-cloud.<subdomain>.workers.dev")
         * before building distributable .dmg / .apk installers so invited friends never need to type a server URL!
         */
        const val DEFAULT_CLOUD_BASE_URL = "https://andromeda-cloud.andromeda-cinema.workers.dev"

        fun normalizeBaseUrl(raw: String): String {
            // Strip all accidental spaces, newlines, and zero-width characters (e.g. from TV remote
            // keyboards or pasted URLs like "https:// andromeda-cloud.andromeda-cinema.workers.dev").
            val cleaned = raw
                .replace(Regex("[\\s\\u200B-\\u200D\\uFEFF]+"), "")
                .trimEnd('/')
            if (cleaned.isEmpty()) return ""
            return if (cleaned.startsWith("http://", true) || cleaned.startsWith("https://", true)) {
                cleaned
            } else {
                "https://$cleaned"
            }
        }
    }
}
