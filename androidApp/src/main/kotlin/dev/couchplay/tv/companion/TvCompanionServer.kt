package dev.couchplay.tv.companion

import dev.couchplay.shared.data.cloud.CloudAccountClient
import dev.couchplay.shared.data.simkl.SimklManager
import dev.couchplay.shared.data.sources.JellyfinProvider
import dev.couchplay.shared.data.sources.StremioAddonProvider
import dev.couchplay.shared.data.sources.TorBoxProvider
import dev.couchplay.shared.data.storage.SyncRepository
import dev.couchplay.shared.model.MediaSourceConfig
import dev.couchplay.shared.model.SourceType
import dev.couchplay.shared.platform.KeyValueSecretStore
import dev.couchplay.shared.platform.randomShortId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

class TvCompanionServer(
    private val syncRepository: SyncRepository,
    private val secretStore: KeyValueSecretStore,
    private val simklManager: SimklManager,
    private val onSourcesOrSettingsChanged: () -> Unit,
) {
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var running = false
    private val scope = CoroutineScope(Dispatchers.IO)

    fun start(): String {
        if (running) return getDisplayUrl()
        running = true
        scope.launch {
            try {
                val ss = ServerSocket(PORT)
                serverSocket = ss
                while (running) {
                    val client = ss.accept()
                    scope.launch { handleClient(client) }
                }
            } catch (_: Throwable) {
                running = false
            }
        }
        return getDisplayUrl()
    }

    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    fun getDisplayUrl(): String {
        val ip = resolveLanIp() ?: "127.0.0.1"
        return "http://$ip:$PORT"
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 5000
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0) ?: "GET"
            val path = parts.getOrNull(1) ?: "/"

            var contentLength = 0
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }

            val body = if (contentLength > 0) {
                val buf = CharArray(minOf(contentLength, 65536))
                var read = 0
                while (read < buf.size) {
                    val r = reader.read(buf, read, buf.size - read)
                    if (r <= 0) break
                    read += r
                }
                String(buf, 0, read)
            } else {
                ""
            }

            if (method == "POST") {
                val params = parseFormUrlEncoded(body)
                val statusMsg = handlePost(path, params)
                sendHtml(sock, renderPage(statusMsg))
            } else {
                sendHtml(sock, renderPage(null))
            }
        }
    }

    private val cloudClient = CloudAccountClient()

    private suspend fun handlePost(path: String, params: Map<String, String>): String {
        val now = System.currentTimeMillis()
        return when (path) {
            "/redeem-invite" -> {
                val rawCode = params["invite_code"]?.trim() ?: ""
                val mode = params["mode"]?.trim()?.ifBlank { "new" } ?: "new"
                val serverUrl = CloudAccountClient.normalizeBaseUrl(
                    params["server_url"]?.trim().orEmpty().ifBlank { syncRepository.cloudBaseUrl.value },
                )
                if (rawCode.isEmpty()) return "Please enter your one-time access code from your Admin."
                if (serverUrl.isEmpty()) return "Please enter the Andromeda Cloud server URL from your Admin."

                syncRepository.setCloudBaseUrl(serverUrl)
                val res = cloudClient.redeemOneTimeCode(
                    rawBaseUrl = serverUrl,
                    code = rawCode,
                    mode = mode,
                    deviceName = "Andromeda Google TV",
                )
                val cloudUser = res.user
                if (!res.success || cloudUser == null) {
                    return res.error.ifBlank { "Invalid or already-used access code." }
                }

                val replaceInitial = !syncRepository.onboardingCompleted.value
                val created = syncRepository.upsertCloudViewerProfile(
                    cloudUserId = cloudUser.id,
                    username = cloudUser.username,
                    avatarColorHex = cloudUser.avatarColorHex,
                    avatarImageUrl = cloudUser.avatarImageUrl,
                    snapshot = res.profileState,
                    replaceInitialProfile = replaceInitial,
                    avatarId = cloudUser.avatarId,
                )
                if (res.sessionToken.isNotBlank()) {
                    secretStore.putSecret("cloud_session_${created.id}", res.sessionToken)
                }
                simklManager.onActiveProfileChanged()
                if (res.simklSecrets.hasAny) {
                    simklManager.importSecretsForProfile(created.id, res.simklSecrets)
                }
                if (res.torboxApiKey.isNotBlank()) {
                    val existingTb = syncRepository.activeProfileState.value.sources.firstOrNull {
                        it.type == SourceType.TORBOX
                    }
                    val srcId = existingTb?.id ?: "src_tb_${randomShortId(6)}"
                    val tokenKey = existingTb?.torboxTokenKey?.ifBlank { "tb_tok_$srcId" } ?: "tb_tok_$srcId"
                    secretStore.putSecret(tokenKey, res.torboxApiKey)
                    syncRepository.upsertSource(
                        MediaSourceConfig(
                            id = srcId,
                            type = SourceType.TORBOX,
                            name = "TorBox Streaming",
                            baseUrl = "https://api.torbox.app/v1/api",
                            enabled = true,
                            priority = 20,
                            torboxTokenKey = tokenKey,
                            torboxUserEmail = "",
                            updatedAtMs = now,
                        ),
                    )
                }
                onSourcesOrSettingsChanged()
                if (res.isReturningUser || mode == "returning") {
                    "Welcome back, ${created.name}! Your profile, settings, streaming, and Simkl account have been restored."
                } else {
                    "Welcome, ${created.name}! Account activated with instant streaming ready."
                }
            }
            "/request-code" -> {
                val realName = params["name"]?.trim() ?: ""
                val reqType = params["request_type"]?.trim()?.ifBlank { "new" } ?: "new"
                val note = params["note"]?.trim() ?: ""
                val serverUrl = CloudAccountClient.normalizeBaseUrl(
                    params["server_url"]?.trim().orEmpty().ifBlank { syncRepository.cloudBaseUrl.value },
                )
                if (realName.length < 2) return "Please enter your real name (at least 2 characters)."
                val res = cloudClient.submitCodeRequest(
                    rawBaseUrl = serverUrl,
                    realName = realName,
                    requestType = reqType,
                    note = note,
                    deviceName = "Andromeda Google TV",
                )
                if (res.success) res.message else res.error
            }
            "/connect-torbox" -> {
                val key = params["api_key"]?.trim() ?: ""
                val customName = params["name"]?.trim() ?: ""
                val user = TorBoxProvider.verifyApiKey(key)
                if (!user.success) return "TorBox check failed: ${user.error}"
                val srcId = "src_tb_${randomShortId(6)}"
                val tokenKey = "tb_tok_$srcId"
                secretStore.putSecret(tokenKey, key)
                val finalName = customName.ifBlank { "TorBox (${user.planName})" }
                syncRepository.upsertSource(
                    MediaSourceConfig(
                        id = srcId,
                        type = SourceType.TORBOX,
                        name = finalName,
                        baseUrl = "https://api.torbox.app/v1/api",
                        enabled = true,
                        priority = 20,
                        torboxTokenKey = tokenKey,
                        torboxUserEmail = user.email,
                        updatedAtMs = now,
                    ),
                )
                onSourcesOrSettingsChanged()
                "Connected $finalName (${user.email})"
            }
            "/add-stremio" -> {
                val rawUrl = params["url"]?.trim() ?: ""
                val customName = params["name"]?.trim() ?: ""
                if (rawUrl.isEmpty()) return "Please paste a Stremio addon manifest URL."
                val normalized = StremioAddonProvider.normalizeAddonBaseUrl(rawUrl)
                val provider = StremioAddonProvider("tmp", customName.ifEmpty { "Stremio Addon" }, normalized)
                val manifest = provider.fetchManifest(forceRefresh = true)
                val finalName = customName.ifEmpty { manifest?.addonName ?: "Stremio Addon" }
                syncRepository.upsertSource(
                    MediaSourceConfig(
                        id = "src_stremio_${randomShortId(6)}",
                        type = SourceType.STREMIO_ADDON,
                        name = finalName,
                        baseUrl = "$normalized/manifest.json",
                        enabled = true,
                        updatedAtMs = now,
                    ),
                )
                onSourcesOrSettingsChanged()
                "Added Stremio addon: $finalName"
            }
            "/add-jellyfin" -> {
                val url = params["url"]?.trim()?.trimEnd('/') ?: ""
                val name = params["name"]?.trim()?.ifEmpty { "Jellyfin" } ?: "Jellyfin"
                val user = params["username"]?.trim() ?: ""
                val pass = params["password"] ?: ""
                val res = JellyfinProvider.authenticate(url, user, pass)
                if (!res.success) return "Jellyfin login failed: ${res.error}"
                val srcId = "src_jf_${randomShortId(6)}"
                val tokenKey = "jf_tok_$srcId"
                secretStore.putSecret(tokenKey, res.accessToken)
                syncRepository.upsertSource(
                    MediaSourceConfig(
                        id = srcId,
                        type = SourceType.JELLYFIN,
                        name = name,
                        baseUrl = url,
                        enabled = true,
                        jellyfinUserId = res.userId,
                        jellyfinTokenKey = tokenKey,
                        updatedAtMs = now,
                    ),
                )
                onSourcesOrSettingsChanged()
                "Connected Jellyfin server: $name"
            }
            "/save-simkl" -> {
                val cid = params["client_id"]?.trim() ?: ""
                if (cid.isEmpty()) return "Please paste a Simkl Client ID."
                simklManager.setSimklEnabled(true)
                simklManager.saveClientId(cid)
                onSourcesOrSettingsChanged()
                "Saved Simkl Client ID for ${syncRepository.activeProfileState.value.profile.name}."
            }
            else -> "Unknown action."
        }
    }

    private fun renderPage(banner: String?): String {
        val prof = syncRepository.activeProfileState.value.profile.name
        val alertHtml = if (!banner.isNullOrBlank()) "<div class='alert'>${escHtml(banner)}</div>" else ""
        return """
            <!doctype html><html><head><meta charset='utf-8'>
            <meta name='viewport' content='width=device-width,initial-scale=1'>
            <title>Andromeda TV Setup</title>
            <style>
              body{background:#06070B;color:#F5F5F7;font-family:-apple-system,sans-serif;max-width:560px;margin:28px auto;padding:0 16px;}
              h1{font-size:22px;margin-bottom:4px;letter-spacing:.5px;} p.sub{color:#9BA1B0;font-size:14px;margin-top:0;}
              .card{background:rgba(19,23,34,.82);backdrop-filter:blur(20px);border:1px solid rgba(255,255,255,.16);border-radius:18px;padding:18px;margin:16px 0;}
              h2{font-size:16px;margin:0 0 12px;color:#FFAC30;}
              label{display:block;font-size:12px;color:#9BA1B0;margin:8px 0 4px;}
              input{width:100%;box-sizing:border-box;padding:10px;border-radius:10px;border:1px solid rgba(255,255,255,.15);background:#06070B;color:#fff;font-size:14px;}
              button{margin-top:12px;background:#F8F9FC;color:#06070B;font-weight:700;border:0;border-radius:20px;padding:10px 18px;cursor:pointer;font-size:14px;}
              .alert{background:#1B2030;border:1px solid #30D158;color:#30D158;padding:10px 14px;border-radius:12px;margin:12px 0;font-weight:600;}
            </style></head><body>
            <h1>Andromeda TV Setup</h1>
            <p class='sub'>Active profile: <b>${escHtml(prof)}</b></p>
            $alertHtml
            <div class='card'><h2>Sign In with One-Time Code</h2>
              <p class='sub'>Andromeda is invite-only. Contact your Admin for your one-time access code.</p>
              <form method='POST' action='/redeem-invite'>
                <label>One-Time Access Code</label>
                <input name='invite_code' placeholder='ANDR-XXXX-XXXX' required>
                <label>Sign-In Type</label>
                <select name='mode' style='width:100%;padding:10px;border-radius:10px;border:1px solid rgba(255,255,255,.15);background:#06070B;color:#fff;font-size:14px;'>
                  <option value='new'>New Viewer (First-Time Activation)</option>
                  <option value='returning'>Returning Viewer (Restore Cloud Account)</option>
                </select>
                <label>Andromeda Cloud Server URL</label>
                <input name='server_url' value='${escHtml(syncRepository.cloudBaseUrl.value)}' placeholder='https://andromeda-cloud.yourname.workers.dev'>
                <button type='submit'>Activate / Restore on TV</button>
              </form>
            </div>
            <div class='card'><h2>Need a Code? Request from Admin</h2>
              <p class='sub'>Enter your real name so your Admin can approve and text you a one-time access code.</p>
              <form method='POST' action='/request-code'>
                <label>Your Real Name</label>
                <input name='name' placeholder='e.g. Alex Tremblay' required>
                <label>Request Type</label>
                <select name='request_type' style='width:100%;padding:10px;border-radius:10px;border:1px solid rgba(255,255,255,.15);background:#06070B;color:#fff;font-size:14px;'>
                  <option value='new'>New Viewer (First-Time Account)</option>
                  <option value='returning'>Returning Viewer (Need New Code)</option>
                </select>
                <label>Optional Note</label>
                <input name='note' placeholder='e.g. Setting up my living room TV'>
                <button type='submit'>Send Request to Admin</button>
              </form>
            </div>
            <div class='card'><h2>Connect TorBox Streaming</h2>
              <form method='POST' action='/connect-torbox'>
                <label>TorBox API Key (from torbox.app/settings)</label>
                <input name='api_key' type='password' placeholder='Paste your TorBox API key...' required>
                <label>Display Name (optional)</label>
                <input name='name' placeholder='TorBox'>
                <button type='submit'>Connect TorBox</button>
              </form>
            </div>
            <div class='card'><h2>Add Stremio Addon</h2>
              <form method='POST' action='/add-stremio'>
                <label>Manifest URL (https://.../manifest.json)</label>
                <input name='url' placeholder='https://.../manifest.json' required>
                <label>Display Name (optional)</label>
                <input name='name' placeholder='My Stream Addon'>
                <button type='submit'>Add Addon to TV</button>
              </form>
            </div>
            <div class='card'><h2>Connect Jellyfin Server</h2>
              <form method='POST' action='/add-jellyfin'>
                <label>Server URL</label>
                <input name='url' placeholder='http://192.168.0.50:8096' required>
                <label>Display Name</label>
                <input name='name' placeholder='Home Jellyfin'>
                <label>Username</label>
                <input name='username' required>
                <label>Password</label>
                <input name='password' type='password'>
                <button type='submit'>Connect Jellyfin</button>
              </form>
            </div>
            <div class='card'><h2>Simkl API Key</h2>
              <p class='sub'>Get your Client ID at simkl.com/settings/developer (New App &rarr; Redirect URI: urn:ietf:wg:oauth:2.0:oob).</p>
              <form method='POST' action='/save-simkl'>
                <label>Simkl Client ID</label>
                <input name='client_id' placeholder='Paste your Simkl Client ID...'>
                <button type='submit'>Save API Key</button>
              </form>
            </div>
            </body></html>
        """.trimIndent()
    }

    private fun sendHtml(socket: Socket, html: String) {
        val bytes = html.toByteArray(StandardCharsets.UTF_8)
        val headers = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: text/html; charset=utf-8\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(headers.toByteArray(StandardCharsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun parseFormUrlEncoded(body: String): Map<String, String> {
        val map = HashMap<String, String>()
        for (pair in body.split("&")) {
            if (pair.isEmpty()) continue
            val idx = pair.indexOf('=')
            val k = if (idx >= 0) pair.substring(0, idx) else pair
            val v = if (idx >= 0) pair.substring(idx + 1) else ""
            map[URLDecoder.decode(k, StandardCharsets.UTF_8.name())] =
                URLDecoder.decode(v, StandardCharsets.UTF_8.name())
        }
        return map
    }

    private fun escHtml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun resolveLanIp(): String? = try {
        NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
            .firstOrNull { !it.isLoopbackAddress && it is Inet4Address }?.hostAddress
    } catch (_: Throwable) {
        null
    }

    companion object {
        const val PORT = 8765
    }
}
