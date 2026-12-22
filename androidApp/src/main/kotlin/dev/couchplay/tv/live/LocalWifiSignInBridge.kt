package dev.couchplay.tv.live

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Ephemeral, 100% local-Wi-Fi HTTP bridge hosted directly on the Android TV / Chromecast.
 *
 * When the user clicks Twitch, Kick, or YouTube in Settings → LIVE, the TV shows a QR code
 * pointing to `http://<chromecast-lan-ip>:<port>/<random-token>`.
 * Scanning it on a phone on the same Wi-Fi opens a Pure OLED Black phone login helper that:
 *  - Mirrors the live visible text/password/2FA inputs from the Chromecast's real WebView
 *    so the phone's password manager / Face ID / autofill works seamlessly.
 *  - Lets the user type/autofill and tap "Fill & Press Enter" to submit directly on the TV.
 *  - Never touches the internet or Andromeda Cloud, never logs credentials, and shuts down
 *    its socket immediately when the TV modal closes.
 */
class LocalWifiSignInBridge(
    private val platform: String,
    private val mode: Mode,
    private val isFrench: Boolean,
    private val callbacks: Callbacks,
) : Closeable {

    enum class Mode {
        WEBVIEW_LOGIN,
        OAUTH_SETUP,
    }

    interface Callbacks {
        /** Returns a JSON string describing current TV page inputs, buttons, and sign-in status. */
        fun inspectWebViewState(): String = """{"ready":false,"inputs":[],"buttons":[],"signedIn":false}"""

        /** Fills visible inputs on the TV WebView (by index) and optionally presses Enter / Confirm. */
        fun fillWebViewFields(fields: List<Pair<Int, String>>, fallbackText: String?, submit: Boolean) {}

        /** Clicks a visible button on the TV WebView by index (or primary confirm if idx < 0). */
        fun clickWebViewButton(index: Int) {}

        /** Scrolls the TV WebView vertically by deltaPx. */
        fun scrollWebView(deltaPx: Int) {}

        /** Reloads the TV login page. */
        fun reloadWebView() {}

        /** User tapped "Done / Close on TV" from their phone. */
        fun requestCloseOnTv() {}

        /** Saves OAuth app Client ID (and optional Client Secret for Google TV) on-device. */
        fun saveOAuthSetup(clientId: String, clientSecret: String): Boolean = false
    }

    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val executor = Executors.newCachedThreadPool()
    private val token: String = generateToken()

    var listenPort: Int = 0
        private set
    var lanIp: String? = null
        private set

    val phoneUrl: String?
        get() {
            val ip = lanIp ?: return null
            if (listenPort <= 0) return null
            return "http://$ip:$listenPort/$token"
        }

    fun start(): String? {
        if (running.get()) return phoneUrl
        val ip = detectLanIpv4()
        lanIp = ip
        if (ip == null) {
            Log.w("AndromedaQrBridge", "No local Wi-Fi/Ethernet IPv4 address found")
            return null
        }
        return try {
            val sock = ServerSocket(0)
            sock.soTimeout = 1500
            serverSocket = sock
            listenPort = sock.localPort
            running.set(true)
            executor.execute { acceptLoop(sock) }
            phoneUrl
        } catch (t: Throwable) {
            Log.w("AndromedaQrBridge", "Failed to start local QR bridge: ${t.message}")
            close()
            null
        }
    }

    override fun close() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { executor.shutdownNow() }
    }

    private fun acceptLoop(sock: ServerSocket) {
        while (running.get() && !sock.isClosed) {
            try {
                val client = sock.accept()
                executor.execute { handleClient(client) }
            } catch (_: SocketTimeoutException) {
                // Periodic check for shutdown
            } catch (_: Throwable) {
                if (!running.get()) break
            }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            runCatching {
                s.soTimeout = 8000
                val input = BufferedInputStream(s.getInputStream())
                val out = s.getOutputStream()

                val requestLine = readLineAscii(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) {
                    writeResponse(out, 400, "text/plain", "Bad Request")
                    return
                }
                val method = parts[0].uppercase()
                val rawPath = parts[1].substringBefore('?')

                var contentLength = 0
                while (true) {
                    val headerLine = readLineAscii(input) ?: break
                    if (headerLine.isEmpty()) break
                    val colon = headerLine.indexOf(':')
                    if (colon > 0) {
                        val name = headerLine.substring(0, colon).trim().lowercase()
                        val value = headerLine.substring(colon + 1).trim()
                        if (name == "content-length") {
                            contentLength = value.toIntOrNull()?.coerceIn(0, 65_536) ?: 0
                        }
                    }
                }

                // Require exact random session token path prefix
                val prefix = "/$token"
                if (rawPath != prefix && !rawPath.startsWith("$prefix/")) {
                    writeResponse(out, 404, "text/plain", "Not Found")
                    return
                }
                val subPath = rawPath.removePrefix(prefix).ifEmpty { "/" }

                val bodyBytes = if (contentLength > 0) readExact(input, contentLength) else ByteArray(0)
                val bodyText = bodyBytes.toString(Charsets.UTF_8)

                when {
                    method == "GET" && subPath == "/" -> {
                        val html = when (mode) {
                            Mode.WEBVIEW_LOGIN -> renderWebViewPhoneHtml(platform, token, isFrench)
                            Mode.OAUTH_SETUP -> renderOAuthSetupPhoneHtml(platform, token, isFrench)
                        }
                        writeResponse(out, 200, "text/html; charset=utf-8", html)
                    }

                    method == "GET" && subPath == "/state" && mode == Mode.WEBVIEW_LOGIN -> {
                        val stateJson = runCatching { callbacks.inspectWebViewState() }
                            .getOrDefault("""{"ready":false,"inputs":[],"buttons":[],"signedIn":false}""")
                        writeResponse(out, 200, "application/json; charset=utf-8", stateJson)
                    }

                    method == "POST" && subPath == "/fill" && mode == Mode.WEBVIEW_LOGIN -> {
                        val obj = runCatching { JSONObject(bodyText) }.getOrNull()
                        if (obj == null) {
                            writeResponse(out, 400, "application/json", """{"ok":false}""")
                            return
                        }
                        val fields = mutableListOf<Pair<Int, String>>()
                        val arr = obj.optJSONArray("fields") ?: JSONArray()
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            val idx = item.optInt("idx", -1)
                            val value = item.optString("value", "")
                            if (idx >= 0) fields += (idx to value)
                        }
                        val fallbackText = obj.optString("fallbackText", "").takeIf { it.isNotEmpty() }
                        val submit = obj.optBoolean("submit", true)
                        callbacks.fillWebViewFields(fields, fallbackText, submit)
                        writeResponse(out, 200, "application/json", """{"ok":true}""")
                    }

                    method == "POST" && subPath == "/click" && mode == Mode.WEBVIEW_LOGIN -> {
                        val obj = runCatching { JSONObject(bodyText) }.getOrNull()
                        val idx = obj?.optInt("idx", -1) ?: -1
                        callbacks.clickWebViewButton(idx)
                        writeResponse(out, 200, "application/json", """{"ok":true}""")
                    }

                    method == "POST" && subPath == "/scroll" && mode == Mode.WEBVIEW_LOGIN -> {
                        val obj = runCatching { JSONObject(bodyText) }.getOrNull()
                        val delta = obj?.optInt("delta", 280) ?: 280
                        callbacks.scrollWebView(delta)
                        writeResponse(out, 200, "application/json", """{"ok":true}""")
                    }

                    method == "POST" && subPath == "/reload" && mode == Mode.WEBVIEW_LOGIN -> {
                        callbacks.reloadWebView()
                        writeResponse(out, 200, "application/json", """{"ok":true}""")
                    }

                    method == "POST" && subPath == "/done" -> {
                        callbacks.requestCloseOnTv()
                        writeResponse(out, 200, "application/json", """{"ok":true}""")
                    }

                    method == "POST" && subPath == "/oauth-setup" && mode == Mode.OAUTH_SETUP -> {
                        val obj = runCatching { JSONObject(bodyText) }.getOrNull()
                        val clientId = obj?.optString("clientId", "")?.trim().orEmpty()
                        val clientSecret = obj?.optString("clientSecret", "")?.trim().orEmpty()
                        val saved = callbacks.saveOAuthSetup(clientId, clientSecret)
                        writeResponse(
                            out,
                            if (saved) 200 else 400,
                            "application/json",
                            if (saved) """{"ok":true}""" else """{"ok":false,"error":"invalid"}""",
                        )
                    }

                    else -> {
                        writeResponse(out, 404, "text/plain", "Not Found")
                    }
                }
            }
        }
    }

    private fun readLineAscii(input: BufferedInputStream): String? {
        val buf = ByteArrayOutputStream(128)
        var gotAny = false
        while (true) {
            val b = input.read()
            if (b == -1) return if (gotAny) buf.toString("ISO-8859-1") else null
            gotAny = true
            if (b == '\n'.code) break
            if (b != '\r'.code) buf.write(b)
            if (buf.size() > 8192) break
        }
        return buf.toString("ISO-8859-1")
    }

    private fun readExact(input: BufferedInputStream, length: Int): ByteArray {
        val result = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(result, offset, length - offset)
            if (read <= 0) break
            offset += read
        }
        return if (offset == length) result else result.copyOf(offset)
    }

    private fun writeResponse(out: OutputStream, status: Int, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val statusText = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            404 -> "Not Found"
            else -> "Error"
        }
        val headers = buildString {
            append("HTTP/1.1 $status $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store, no-cache, must-revalidate\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.ISO_8859_1))
        out.write(bytes)
        out.flush()
    }

    companion object {
        private fun generateToken(): String {
            val bytes = ByteArray(12)
            SecureRandom().nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun detectLanIpv4(): String? {
            return runCatching {
                val candidates = mutableListOf<Pair<Int, String>>()
                val ifaces = NetworkInterface.getNetworkInterfaces() ?: return null
                while (ifaces.hasMoreElements()) {
                    val iface = ifaces.nextElement()
                    if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                    val name = iface.name.lowercase()
                    if (name.startsWith("tun") || name.startsWith("ppp") || name.startsWith("rmnet") || name.startsWith("dummy")) continue
                    val addrs = iface.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (addr !is Inet4Address || addr.isLoopbackAddress || addr.isLinkLocalAddress) continue
                        val ip = addr.hostAddress ?: continue
                        val priority = when {
                            name.startsWith("wlan") || name.startsWith("eth") -> 0
                            ip.startsWith("192.168.") -> 1
                            ip.startsWith("10.") -> 2
                            ip.startsWith("172.") -> 3
                            else -> 4
                        }
                        candidates += (priority to ip)
                    }
                }
                candidates.minByOrNull { it.first }?.second
            }.getOrNull()
        }
    }
}

private fun platformTitle(platform: String): String = when (platform) {
    "twitch" -> "Twitch"
    "kick" -> "Kick"
    else -> "YouTube / Google"
}

private fun platformAccentHex(platform: String): String = when (platform) {
    "twitch" -> "#9146FF"
    "kick" -> "#53FC18"
    else -> "#FF3B30"
}

private fun renderWebViewPhoneHtml(platform: String, token: String, fr: Boolean): String {
    val name = platformTitle(platform)
    val accent = platformAccentHex(platform)
    val btnTextColor = if (platform == "kick") "#000000" else "#FFFFFF"
    val heading = if (fr) "Connexion $name sur TV" else "$name TV Sign-In"
    val subtitle = if (fr) {
        "Wi-Fi local uniquement · Saisissez ici et appuyez sur Entrée pour remplir votre Chromecast."
    } else {
        "Local Wi-Fi only · Type or autofill here, then press Enter to sign in on your Chromecast."
    }
    val submitLabel = if (fr) "Remplir et appuyer sur Entrée" else "Fill & Press Enter"
    val fillOnlyLabel = if (fr) "Remplir seulement" else "Fill Only"
    val confirmLabel = if (fr) "Appuyer sur Suivant / Connexion" else "Press Next / Log In"
    val refreshLabel = if (fr) "Actualiser les champs" else "Refresh Fields"
    val doneBanner = if (fr) "Connecté sur votre téléviseur !" else "Signed in on your TV!"
    val closeTvLabel = if (fr) "Terminer et fermer sur la TV" else "Done — Close on TV"
    val loadingLabel = if (fr) "Lecture de la page TV…" else "Reading TV login page…"
    val noFieldsLabel = if (fr) {
        "Aucun champ texte visible pour l'instant. Appuyez sur un bouton ci-dessous (ex. Connexion) ou actualisez."
    } else {
        "No text box visible on TV yet. Tap a button below (e.g. Log in) or refresh."
    }
    val actionsHeading = if (fr) "Boutons visibles sur la TV" else "Buttons on TV Screen"
    val fallbackPlaceholder = if (fr) "Envoyer un texte ou code 2FA manuellement…" else "Send any text or 2FA code manually…"

    return """<!doctype html>
<html lang="${if (fr) "fr" else "en"}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#000000">
<title>$heading · Andromeda</title>
<style>
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  html, body {
    margin: 0; padding: 0; min-height: 100%;
    background: #000000; color: #F5F5F7;
    font-family: -apple-system, BlinkMacSystemFont, "SF Pro Text", "Segoe UI", Roboto, sans-serif;
  }
  body { padding: max(18px, env(safe-area-inset-top)) 16px max(28px, env(safe-area-inset-bottom)); display: flex; justify-content: center; }
  .wrap { width: 100%; max-width: 440px; display: flex; flex-direction: column; gap: 14px; }
  .top { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
  .brand { font-size: 11px; letter-spacing: 1.5px; text-transform: uppercase; color: #9A9AA3; font-weight: 700; }
  .pill { font-size: 11px; font-weight: 700; padding: 4px 9px; border-radius: 999px; background: #141417; border: 1px solid #27272A; color: #D4D4D8; }
  h1 { margin: 2px 0 4px; font-size: 22px; font-weight: 800; letter-spacing: -0.3px; }
  .sub { margin: 0; font-size: 13px; color: #A1A1AA; line-height: 1.45; }
  .card {
    background: #0E0E10; border: 1px solid #222226; border-radius: 18px;
    padding: 16px; display: flex; flex-direction: column; gap: 12px;
  }
  .signed-banner {
    display: none; background: #0C2314; border: 1px solid #22C55E; color: #BBF7D0;
    border-radius: 16px; padding: 14px 16px; gap: 10px; flex-direction: column;
  }
  .signed-banner.show { display: flex; }
  .signed-title { font-weight: 800; font-size: 16px; color: #86EFAC; }
  .field { display: flex; flex-direction: column; gap: 6px; }
  label { font-size: 12.5px; font-weight: 600; color: #D4D4D8; }
  input {
    width: 100%; font-size: 16px; padding: 13px 14px; border-radius: 12px;
    background: #161619; border: 1px solid #2E2E34; color: #FFFFFF;
    outline: none;
  }
  input:focus { border-color: $accent; box-shadow: 0 0 0 2px ${accent}33; }
  .btn {
    width: 100%; border: none; border-radius: 13px; padding: 14px 16px;
    font-size: 15px; font-weight: 700; cursor: pointer; text-align: center;
    transition: opacity 0.15s ease;
  }
  .btn:active { opacity: 0.78; }
  .btn-primary { background: $accent; color: $btnTextColor; }
  .btn-secondary { background: #1A1A1F; color: #F4F4F5; border: 1px solid #2C2C32; }
  .btn-green { background: #22C55E; color: #052E16; }
  .row { display: flex; gap: 8px; }
  .row .btn { flex: 1; padding: 11px 10px; font-size: 13px; }
  .chips { display: flex; flex-wrap: wrap; gap: 8px; }
  .chip {
    border: 1px solid #2C2C32; background: #18181C; color: #F4F4F5;
    border-radius: 10px; padding: 9px 13px; font-size: 13px; font-weight: 600; cursor: pointer;
  }
  .chip:active { background: $accent; color: $btnTextColor; }
  .sec-title { font-size: 12px; font-weight: 700; text-transform: uppercase; letter-spacing: 0.8px; color: #8E8E98; }
  .status { font-size: 12.5px; color: #A1A1AA; min-height: 18px; }
  .empty { font-size: 13px; color: #A1A1AA; line-height: 1.45; }
</style>
</head>
<body>
<div class="wrap">
  <div class="top">
    <div class="brand">ANDROMEDA · LIVE</div>
    <div class="pill" id="pageTag">$name</div>
  </div>
  <div>
    <h1>$heading</h1>
    <p class="sub">$subtitle</p>
  </div>

  <div class="signed-banner" id="signedBanner">
    <div class="signed-title">✓ $doneBanner</div>
    <button class="btn btn-green" type="button" onclick="closeOnTv()">$closeTvLabel</button>
  </div>

  <form class="card" id="loginForm" onsubmit="submitForm(event, true)">
    <div id="fieldsContainer"><div class="empty">$loadingLabel</div></div>
    <button class="btn btn-primary" type="submit" id="submitBtn">$submitLabel</button>
    <div class="row">
      <button class="btn btn-secondary" type="button" onclick="submitForm(null, false)">$fillOnlyLabel</button>
      <button class="btn btn-secondary" type="button" onclick="clickBtn(-1)">$confirmLabel</button>
    </div>
    <div class="status" id="statusMsg"></div>
  </form>

  <div class="card" id="buttonsCard" style="display:none;">
    <div class="sec-title">$actionsHeading</div>
    <div class="chips" id="buttonsContainer"></div>
  </div>

  <div class="card">
    <div class="row">
      <button class="btn btn-secondary" type="button" onclick="refreshState(true)">$refreshLabel</button>
      <button class="btn btn-secondary" type="button" onclick="scrollTv(-260)">↑</button>
      <button class="btn btn-secondary" type="button" onclick="scrollTv(260)">↓</button>
    </div>
  </div>
</div>

<script>
const BASE = "/$token";
let lastSignature = "";
let currentInputs = [];

function escapeHtml(s) {
  return String(s || "").replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
}

function setStatus(msg) {
  document.getElementById("statusMsg").textContent = msg || "";
}

function renderFields(inputs) {
  const sig = JSON.stringify(inputs.map(i => [i.idx, i.type, i.label, i.autocomplete]));
  if (sig === lastSignature && document.querySelector("#fieldsContainer input")) return;
  lastSignature = sig;
  currentInputs = inputs;
  const box = document.getElementById("fieldsContainer");
  if (!inputs.length) {
    box.innerHTML = `<div class="empty">$noFieldsLabel</div>
      <div class="field" style="margin-top:10px;">
        <input id="fallbackInput" type="text" autocomplete="off" placeholder="$fallbackPlaceholder">
      </div>`;
    return;
  }
  box.innerHTML = inputs.map(f => {
    const t = f.isPassword ? "password" : (f.type === "email" ? "email" : (f.type === "tel" ? "tel" : "text"));
    const ac = f.isPassword ? "current-password" : (f.autocomplete || (t === "email" ? "email" : "username"));
    const im = f.numeric ? "numeric" : (t === "email" ? "email" : "text");
    return `<div class="field">
      <label for="f_${'$'}{f.idx}">${'$'}{escapeHtml(f.label)}</label>
      <input id="f_${'$'}{f.idx}" data-idx="${'$'}{f.idx}" type="${'$'}{t}" autocomplete="${'$'}{escapeHtml(ac)}" inputmode="${'$'}{im}" autocapitalize="none" spellcheck="false" placeholder="${'$'}{escapeHtml(f.placeholder || f.label)}">
    </div>`;
  }).join("");
}

function renderButtons(buttons) {
  const card = document.getElementById("buttonsCard");
  const box = document.getElementById("buttonsContainer");
  if (!buttons || !buttons.length) {
    card.style.display = "none";
    return;
  }
  card.style.display = "flex";
  box.innerHTML = buttons.map(b =>
    `<button class="chip" type="button" onclick="clickBtn(${'$'}{b.idx})">${'$'}{escapeHtml(b.text)}</button>`
  ).join("");
}

async function refreshState(force) {
  try {
    if (force) lastSignature = "";
    const res = await fetch(BASE + "/state", { cache: "no-store" });
    if (!res.ok) return;
    const data = await res.json();
    if (data.pageTitle) document.getElementById("pageTag").textContent = data.pageTitle.slice(0, 26);
    const banner = document.getElementById("signedBanner");
    if (data.signedIn) banner.classList.add("show");
    else banner.classList.remove("show");
    renderFields(data.inputs || []);
    renderButtons(data.buttons || []);
  } catch (e) {}
}

let submitting = false;
async function submitForm(ev, submit) {
  if (ev) ev.preventDefault();
  if (submitting) return;
  submitting = true;
  const btn = document.getElementById("submitBtn");
  if (btn) btn.disabled = true;
  const fields = [];
  document.querySelectorAll("#fieldsContainer input[data-idx]").forEach(inp => {
    fields.push({ idx: Number(inp.dataset.idx), value: inp.value });
  });
  const fb = document.getElementById("fallbackInput");
  const fallbackText = fb ? fb.value : "";
  setStatus(submit ? "${if (fr) "Envoi vers la TV…" else "Sending to TV…"}" : "${if (fr) "Remplissage…" else "Filling…"}");
  try {
    await fetch(BASE + "/fill", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ fields, fallbackText, submit }),
    });
    setStatus("${if (fr) "Envoyé ! Vérifiez votre écran TV." else "Sent! Check your TV screen."}");
    setTimeout(() => refreshState(true), 900);
    setTimeout(() => refreshState(true), 2200);
  } catch (e) {
    setStatus("${if (fr) "Impossible de joindre la TV." else "Could not reach TV."}");
  } finally {
    setTimeout(() => { submitting = false; if (btn) btn.disabled = false; }, 1200);
  }
}

async function clickBtn(idx) {
  setStatus("${if (fr) "Clic envoyé…" else "Tap sent…"}");
  try {
    await fetch(BASE + "/click", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ idx }),
    });
    setTimeout(() => refreshState(true), 700);
    setTimeout(() => refreshState(true), 1900);
  } catch (e) {}
}

async function scrollTv(delta) {
  try {
    await fetch(BASE + "/scroll", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ delta }),
    });
  } catch (e) {}
}

async function closeOnTv() {
  try {
    await fetch(BASE + "/done", { method: "POST" });
    setStatus("${if (fr) "Fermé sur la TV !" else "Closed on TV!"}");
  } catch (e) {}
}

refreshState(true);
setInterval(() => {
  const active = document.activeElement;
  if (!active || active.tagName !== "INPUT") refreshState(false);
}, 2200);
</script>
</body>
</html>"""
}

private fun renderOAuthSetupPhoneHtml(platform: String, token: String, fr: Boolean): String {
    val isTwitch = platform == "twitch"
    val name = if (isTwitch) "Twitch" else "Google / YouTube"
    val accent = platformAccentHex(platform)
    val consoleUrl = if (isTwitch) "https://dev.twitch.tv/console/apps/create" else "https://console.cloud.google.com/apis/credentials"
    val instructions = if (isTwitch) {
        if (fr) {
            "1. Ouvrez la console développeur Twitch ci-dessous.<br>2. Créez une application (Type : <b>Public</b>, Redirection : <code>http://localhost</code>).<br>3. Copiez le <b>Client ID</b> ici et validez."
        } else {
            "1. Open the Twitch Developer Console below.<br>2. Register a free app (Client Type: <b>Public</b>, Redirect: <code>http://localhost</code>).<br>3. Paste the <b>Client ID</b> below and save."
        }
    } else {
        if (fr) {
            "1. Ouvrez Google Cloud Console → Identifiants.<br>2. Créez un ID client OAuth de type <b>Téléviseurs et appareils à saisie limitée</b> (activez YouTube Data API v3).<br>3. Collez le <b>Client ID</b> et le <b>Client Secret</b> ci-dessous."
        } else {
            "1. Open Google Cloud Console → Credentials.<br>2. Create an OAuth Client ID of type <b>TVs and Limited Input devices</b> (enable YouTube Data API v3).<br>3. Paste the <b>Client ID</b> and <b>Client Secret</b> below."
        }
    }

    return """<!doctype html>
<html lang="${if (fr) "fr" else "en"}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#000000">
<title>$name QR Setup · Andromeda</title>
<style>
  * { box-sizing: border-box; }
  html, body { margin:0; padding:0; min-height:100%; background:#000; color:#F5F5F7; font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif; }
  body { padding: max(18px, env(safe-area-inset-top)) 16px 28px; display:flex; justify-content:center; }
  .wrap { width:100%; max-width:440px; display:flex; flex-direction:column; gap:14px; }
  .brand { font-size:11px; letter-spacing:1.5px; text-transform:uppercase; color:#9A9AA3; font-weight:700; }
  h1 { margin:0; font-size:21px; font-weight:800; }
  .card { background:#0E0E10; border:1px solid #222226; border-radius:18px; padding:16px; display:flex; flex-direction:column; gap:12px; }
  .steps { font-size:13px; color:#D4D4D8; line-height:1.55; }
  code { background:#1B1B20; padding:2px 6px; border-radius:6px; font-size:12px; }
  a.link { display:block; text-align:center; padding:12px; border-radius:12px; background:#1B1B20; border:1px solid #2E2E35; color:#FFF; text-decoration:none; font-weight:700; font-size:14px; }
  label { font-size:12.5px; font-weight:600; color:#D4D4D8; display:block; margin-bottom:5px; }
  input { width:100%; font-size:15px; padding:13px 14px; border-radius:12px; background:#161619; border:1px solid #2E2E34; color:#FFF; outline:none; }
  input:focus { border-color:$accent; }
  button { width:100%; border:none; border-radius:13px; padding:14px; font-size:15px; font-weight:700; background:$accent; color:#FFF; cursor:pointer; }
  .status { font-size:13px; color:#86EFAC; min-height:18px; }
</style>
</head>
<body>
<div class="wrap">
  <div class="brand">ANDROMEDA · ${if (fr) "CONFIGURATION QR OFFICIELLE" else "OFFICIAL QR SETUP"}</div>
  <h1>$name (${if (isTwitch) "twitch.tv/activate" else "google.com/device"})</h1>
  <div class="card">
    <div class="steps">$instructions</div>
    <a class="link" href="$consoleUrl" target="_blank" rel="noopener">${if (fr) "Ouvrir la console développeur ↗" else "Open Developer Console ↗"}</a>
  </div>
  <form class="card" onsubmit="saveSetup(event)">
    <div>
      <label for="cid">Client ID</label>
      <input id="cid" type="text" required autocapitalize="none" spellcheck="false" placeholder="${if (isTwitch) "gp762nuuoqcoxypju8c569th9wz7q5" else "1234567890-xxxx.apps.googleusercontent.com"}">
    </div>
    ${if (!isTwitch) """<div>
      <label for="csec">Client Secret</label>
      <input id="csec" type="password" required autocapitalize="none" spellcheck="false" placeholder="GOCSPX-...">
    </div>""" else ""}
    <button type="submit">${if (fr) "Enregistrer et afficher le QR Code" else "Save & Show Official QR Code"}</button>
    <div class="status" id="st"></div>
  </form>
</div>
<script>
async function saveSetup(ev) {
  ev.preventDefault();
  const clientId = document.getElementById("cid").value.trim();
  const csecEl = document.getElementById("csec");
  const clientSecret = csecEl ? csecEl.value.trim() : "";
  const st = document.getElementById("st");
  st.textContent = "${if (fr) "Enregistrement sur la TV…" else "Saving to TV…"}";
  try {
    const res = await fetch("/$token/oauth-setup", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ clientId, clientSecret }),
    });
    if (res.ok) {
      st.textContent = "${if (fr) "Enregistré ! Le QR Code officiel s'affiche maintenant sur votre TV." else "Saved! The official QR code is now on your TV screen."}";
    } else {
      st.style.color = "#FCA5A5";
      st.textContent = "${if (fr) "Format Client ID invalide." else "Invalid Client ID format."}";
    }
  } catch (e) {
    st.style.color = "#FCA5A5";
    st.textContent = "${if (fr) "Impossible de joindre la TV." else "Could not reach TV."}";
  }
}
</script>
</body>
</html>"""
}
