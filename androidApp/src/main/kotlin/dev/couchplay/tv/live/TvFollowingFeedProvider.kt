package dev.couchplay.tv.live

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import dev.couchplay.shared.data.live.LiveCreatorsModel
import dev.couchplay.shared.model.LiveChannel
import dev.couchplay.shared.model.LiveSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Automatically detects currently-live followed / subscribed channels on Android TV / Chromecast
 * from the user's strictly on-device provider sessions (Twitch, Kick, YouTube), matching the
 * macOS/Windows `live-creators/following.cjs` auto-detect feed.
 *
 * Privacy guarantee:
 *  - Uses only local CookieManager cookies and local TvProviderAuthStore tokens on this TV.
 *  - Only returns public channel sources (`LiveChannel` with `fromFeed = true` semantics) in RAM;
 *    never syncs private following feeds to Andromeda Cloud.
 */
class TvFollowingFeedProvider(
    private val context: Context,
    private val authStore: TvProviderAuthStore,
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val refreshMutex = Mutex()
    private val cachedFollows = MutableStateFlow<List<LiveChannel>>(emptyList())
    val followsFlow: StateFlow<List<LiveChannel>> = cachedFollows.asStateFlow()
    private var lastRefreshMs: Long = 0L

    fun snapshot(): List<LiveChannel> = cachedFollows.value

    fun trimMemory(clearFollows: Boolean = false) {
        runCatching { http.connectionPool.evictAll() }
        if (clearFollows) {
            cachedFollows.value = emptyList()
            lastRefreshMs = 0L
        }
    }

    fun close() {
        runCatching { http.dispatcher.cancelAll() }
        runCatching { http.connectionPool.evictAll() }
        runCatching { http.dispatcher.executorService.shutdown() }
    }

    suspend fun refreshLiveFollows(force: Boolean = false): List<LiveChannel> {
        val now = System.currentTimeMillis()
        if (!force && lastRefreshMs > 0L && (now - lastRefreshMs) < CACHE_TTL_MS) {
            return cachedFollows.value
        }
        return refreshMutex.withLock {
            val checkNow = System.currentTimeMillis()
            if (!force && lastRefreshMs > 0L && (checkNow - lastRefreshMs) < CACHE_TTL_MS) {
                return@withLock cachedFollows.value
            }
            val detected = coroutineScope {
                val twitchJob = async { detectTwitchLiveFollows() }
                val kickJob = async { detectKickLiveFollows() }
                val ytJob = async { detectYouTubeLiveSubscriptions() }
                twitchJob.await() + kickJob.await() + ytJob.await()
            }
            cachedFollows.value = detected
            lastRefreshMs = System.currentTimeMillis()
            detected
        }
    }

    // -------------------------------------------------------------------------
    // Twitch Live Follows (Official Helix API if connected, else WebView cookies)
    // -------------------------------------------------------------------------

    private suspend fun detectTwitchLiveFollows(): List<LiveChannel> {
        // 1) Official Twitch OAuth token from twitch.tv/activate (fastest: <300ms, zero WebView!)
        val clientId = authStore.getTwitchClientId()
        val userId = authStore.getTwitchUserId()
        val token = authStore.getTwitchAccessToken()
        if (clientId.isNotBlank() && !userId.isNullOrBlank() && !token.isNullOrBlank()) {
            val apiFound = fetchTwitchHelixLiveStreams(clientId, userId, token)
            if (apiFound != null) return apiFound
        }

        // 2) On-device Twitch WebView session cookies from Player QR:
        //    Fast path (~150ms): call Twitch GQL followedLiveUsers directly using local `auth-token` cookie (zero WebView!).
        if (!hasProviderWebViewSession("twitch")) return emptyList()
        val gqlFound = fetchTwitchGqlCookieLiveFollows()
        if (gqlFound != null) return gqlFound
        return scrapeFollowingWebView(
            platform = "twitch",
            url = "https://www.twitch.tv/directory/following/live",
        )
    }

    private suspend fun fetchTwitchGqlCookieLiveFollows(): List<LiveChannel>? = withContext(Dispatchers.IO) {
        val cookieStr = runCatching { CookieManager.getInstance().getCookie("https://www.twitch.tv") }.getOrNull().orEmpty()
        val authToken = cookieStr.split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("auth-token=") }
            ?.substringAfter("auth-token=")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return@withContext null
        runCatching {
            val payload = JSONObject().put(
                "query",
                "query{currentUser{followedLiveUsers(first:60){edges{node{id login displayName stream{id}}}}}}",
            ).toString()
            val req = Request.Builder()
                .url("https://gql.twitch.tv/gql")
                .header("Client-Id", "kimne78kx3ncx6brgo4mv6wki5h1ko")
                .header("Authorization", "OAuth $authToken")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = JSONObject(resp.body?.string().orEmpty())
                val user = root.optJSONObject("data")?.optJSONObject("currentUser") ?: return@use null
                val edges = user.optJSONObject("followedLiveUsers")?.optJSONArray("edges") ?: return@use emptyList()
                val out = mutableListOf<LiveChannel>()
                for (i in 0 until edges.length()) {
                    val node = edges.optJSONObject(i)?.optJSONObject("node") ?: continue
                    if (node.isNull("stream")) continue
                    val login = node.optString("login").trim().lowercase()
                    val name = node.optString("displayName").trim().ifBlank { login }
                    val id = node.optString("id").trim().takeIf { it.isNotEmpty() }
                    if (login.isNotEmpty()) {
                        out += feedChannel(name = name, source = LiveSource(platform = "twitch", channel = login, channelId = id))
                    }
                }
                out
            }
        }.getOrNull()
    }

    private suspend fun fetchTwitchHelixLiveStreams(
        clientId: String,
        userId: String,
        token: String,
    ): List<LiveChannel>? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.twitch.tv/helix/streams/followed?user_id=${URLEncoder.encode(userId, "UTF-8")}&first=100"
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .header("Client-Id", clientId)
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string().orEmpty())
                val data = json.optJSONArray("data") ?: return@use emptyList()
                val out = mutableListOf<LiveChannel>()
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val login = item.optString("user_login").trim().lowercase()
                    val name = item.optString("user_name").trim().ifBlank { login }
                    val id = item.optString("user_id").trim().takeIf { it.isNotEmpty() }
                    if (login.isNotEmpty()) {
                        val src = LiveSource(platform = "twitch", channel = login, channelId = id)
                        out += feedChannel(name = name, source = src)
                    }
                }
                out
            }
        }.getOrNull()
    }

    // -------------------------------------------------------------------------
    // Kick Live Follows (Direct cookie API -> fallback off-screen WebView)
    // -------------------------------------------------------------------------

    private suspend fun detectKickLiveFollows(): List<LiveChannel> {
        if (!hasProviderWebViewSession("kick")) return emptyList()
        val apiFound = fetchKickFollowedApi()
        if (apiFound != null) return apiFound
        return scrapeFollowingWebView(
            platform = "kick",
            url = "https://kick.com/following",
        )
    }

    private suspend fun fetchKickFollowedApi(): List<LiveChannel>? = withContext(Dispatchers.IO) {
        val cookies = runCatching { CookieManager.getInstance().getCookie("https://kick.com") }.getOrNull().orEmpty()
        if (cookies.isBlank()) return@withContext null
        runCatching {
            val req = Request.Builder()
                .url("https://kick.com/api/v2/channels/followed")
                .header("Cookie", cookies)
                .header("Accept", "application/json")
                .header("User-Agent", DESKTOP_CHROME_UA)
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string().orEmpty()
                val obj = JSONObject(raw)
                val arr = obj.optJSONArray("channels") ?: return@use null
                val out = mutableListOf<LiveChannel>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    if (!item.optBoolean("is_live", false)) continue
                    val slug = item.optString("channel_slug").ifBlank { item.optString("slug") }.trim().lowercase()
                    val name = item.optString("user_username").ifBlank { item.optString("username").ifBlank { slug } }
                    if (slug.isNotEmpty()) {
                        out += feedChannel(name = name, source = LiveSource(platform = "kick", channel = slug))
                    }
                }
                out
            }
        }.getOrNull()
    }

    // -------------------------------------------------------------------------
    // YouTube Live Subscriptions (Fast cookie HTTPS parse -> fallback WebView)
    // -------------------------------------------------------------------------

    private suspend fun detectYouTubeLiveSubscriptions(): List<LiveChannel> {
        if (!hasProviderWebViewSession("youtube")) return emptyList()
        val fast = fetchYouTubeSubscriptionsHtml()
        if (fast != null) return fast
        return scrapeFollowingWebView(
            platform = "youtube",
            url = "https://www.youtube.com/feed/subscriptions",
        )
    }

    private suspend fun fetchYouTubeSubscriptionsHtml(): List<LiveChannel>? = withContext(Dispatchers.IO) {
        val cookies = runCatching { CookieManager.getInstance().getCookie("https://www.youtube.com") }.getOrNull().orEmpty()
        if (cookies.isBlank()) return@withContext null
        runCatching {
            val req = Request.Builder()
                .url("https://www.youtube.com/feed/subscriptions")
                .header("Cookie", cookies)
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("User-Agent", DESKTOP_CHROME_UA)
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val html = resp.body?.string().orEmpty()
                if (!html.contains("ytInitialData")) return@use null
                // If redirected/logged-out, YouTube includes Sign In prompt and omits subscriber grid
                if (html.contains("\"loggedIn\":false") || html.contains("Sign in to see updates")) return@use null
                parseYouTubeLiveFromSubscriptionsHtml(html)
            }
        }.getOrNull()
    }

    private fun parseYouTubeLiveFromSubscriptionsHtml(html: String): List<LiveChannel> {
        val match = YT_INITIAL_DATA_REGEX.find(html) ?: return emptyList()
        val root = runCatching { JSONObject(match.groupValues[1]) }.getOrNull() ?: return emptyList()
        val out = LinkedHashMap<String, LiveChannel>()

        fun walk(node: Any?) {
            when (node) {
                is JSONArray -> {
                    for (i in 0 until node.length()) walk(node.opt(i))
                }
                is JSONObject -> {
                    val vr = node.optJSONObject("videoRenderer")
                    if (vr != null) extractVideoRenderer(vr, out)
                    val lvm = node.optJSONObject("lockupViewModel")
                    if (lvm != null) extractLockupViewModel(lvm, out)
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        if (k == "videoRenderer" || k == "lockupViewModel") continue
                        walk(node.opt(k))
                    }
                }
            }
        }
        walk(root)
        return out.values.toList()
    }

    private fun extractVideoRenderer(vr: JSONObject, out: MutableMap<String, LiveChannel>) {
        val videoId = vr.optString("videoId").trim()
        if (!YT_VIDEO_ID_REGEX.matches(videoId)) return
        val overlays = vr.optJSONArray("thumbnailOverlays")
        val badges = vr.optJSONArray("badges")
        var isLive = false
        if (overlays != null) {
            for (i in 0 until overlays.length()) {
                val style = overlays.optJSONObject(i)
                    ?.optJSONObject("thumbnailOverlayTimeStatusRenderer")
                    ?.optString("style")
                if (style == "LIVE") isLive = true
            }
        }
        if (!isLive && badges != null) {
            for (i in 0 until badges.length()) {
                val style = badges.optJSONObject(i)
                    ?.optJSONObject("metadataBadgeRenderer")
                    ?.optString("style")
                if (style == "BADGE_STYLE_TYPE_LIVE_NOW") isLive = true
            }
        }
        if (!isLive) return

        val ownerRun = vr.optJSONObject("ownerText")?.optJSONArray("runs")?.optJSONObject(0)
            ?: vr.optJSONObject("longBylineText")?.optJSONArray("runs")?.optJSONObject(0)
            ?: vr.optJSONObject("shortBylineText")?.optJSONArray("runs")?.optJSONObject(0)
        val channelName = ownerRun?.optString("text")?.trim().orEmpty()
        val browseEndpoint = ownerRun?.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
        val canonicalUrl = browseEndpoint?.optString("canonicalBaseUrl")?.trim().orEmpty()
        val browseId = browseEndpoint?.optString("browseId")?.trim().orEmpty()

        val channelRef = when {
            canonicalUrl.startsWith("/@") -> canonicalUrl.removePrefix("/")
            canonicalUrl.startsWith("/channel/UC") -> canonicalUrl.removePrefix("/")
            browseId.startsWith("UC") -> "channel/$browseId"
            else -> null
        }
        // Keep channel-level source (video = null when channelRef is known) so multi-stream
        // YouTube creators like NASASpaceflight group cleanly into one card with all live streams.
        val source = LiveSource(
            platform = "youtube",
            channel = channelRef,
            video = if (channelRef != null) null else videoId,
            channelId = browseId.takeIf { it.startsWith("UC") },
        )
        val normName = channelName.lowercase().filter { it.isLetterOrDigit() }
        val key = when {
            !channelRef.isNullOrBlank() -> "ch:${channelRef.lowercase()}"
            normName.isNotEmpty() -> "nm:$normName"
            else -> "vid:$videoId"
        }
        if (!out.containsKey(key)) {
            out[key] = feedChannel(name = channelName.ifBlank { channelRef ?: "YouTube" }, source = source)
        }
    }

    private fun extractLockupViewModel(lvm: JSONObject, out: MutableMap<String, LiveChannel>) {
        val videoId = lvm.optString("contentId").trim()
        if (!YT_VIDEO_ID_REGEX.matches(videoId)) return
        val raw = lvm.toString()
        if (!raw.contains("THUMBNAIL_OVERLAY_BADGE_STYLE_LIVE")) return
        val handleMatch = Regex(""""canonicalBaseUrl":"(/[@][^"]+|/channel/UC[\w-]+)"""").find(raw)
        val channelRef = handleMatch?.groupValues?.getOrNull(1)?.removePrefix("/")
        val browseIdMatch = Regex(""""browseId":"(UC[\w-]{22})"""").find(raw)
        val browseId = browseIdMatch?.groupValues?.getOrNull(1)
        val resolvedChannel = channelRef ?: browseId?.let { "channel/$it" }
        val title = lvm.optJSONObject("metadata")
            ?.optJSONObject("lockupMetadataViewModel")
            ?.optJSONObject("metadata")
            ?.optJSONObject("contentMetadataViewModel")
            ?.optJSONArray("metadataRows")
            ?.optJSONObject(0)
            ?.optJSONArray("metadataParts")
            ?.optJSONObject(0)
            ?.optJSONObject("text")
            ?.optString("content")
            ?.trim()
            .orEmpty()
        val source = LiveSource(
            platform = "youtube",
            channel = resolvedChannel,
            video = if (resolvedChannel != null) null else videoId,
            channelId = browseId,
        )
        val normName = title.lowercase().filter { it.isLetterOrDigit() }
        val key = when {
            !resolvedChannel.isNullOrBlank() -> "ch:${resolvedChannel.lowercase()}"
            normName.isNotEmpty() -> "nm:$normName"
            else -> "vid:$videoId"
        }
        if (!out.containsKey(key)) {
            out[key] = feedChannel(name = title.ifBlank { resolvedChannel ?: "YouTube" }, source = source)
        }
    }

    // -------------------------------------------------------------------------
    // Lightweight Off-Screen WebView Scraper (mirrors desktop following.cjs)
    // -------------------------------------------------------------------------

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun scrapeFollowingWebView(platform: String, url: String): List<LiveChannel> {
        return withTimeoutOrNull(18_000L) {
            suspendCancellableCoroutine { cont ->
                var wv: WebView? = null
                var pollRunnable: Runnable? = null
                var finished = false
                fun teardownWebView() {
                    pollRunnable?.let { mainHandler.removeCallbacks(it) }
                    pollRunnable = null
                    runCatching {
                        wv?.let { view ->
                            view.webViewClient = WebViewClient()
                            view.stopLoading()
                            view.loadUrl("about:blank")
                            view.clearHistory()
                            view.onPause()
                            view.removeAllViews()
                            view.destroy()
                        }
                    }
                    wv = null
                }
                fun finish(items: List<LiveChannel>) {
                    if (finished) return
                    finished = true
                    mainHandler.post { teardownWebView() }
                    if (cont.isActive) cont.resume(items)
                }

                cont.invokeOnCancellation {
                    mainHandler.post { teardownWebView() }
                }

                mainHandler.post {
                    try {
                        val view = WebView(context).apply {
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                blockNetworkImage = true
                                mediaPlaybackRequiresUserGesture = true
                                userAgentString = DESKTOP_CHROME_UA
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): WebResourceResponse? {
                                    val reqUrl = request?.url?.toString()?.lowercase().orEmpty()
                                    val block = reqUrl.contains(".m3u8") ||
                                        reqUrl.contains(".ts?") || reqUrl.endsWith(".ts") ||
                                        reqUrl.contains(".mp4") || reqUrl.contains(".m4s") ||
                                        reqUrl.contains("usher.ttvnw.net") ||
                                        reqUrl.contains("live-video.net") ||
                                        reqUrl.contains("video-weaver") ||
                                        reqUrl.contains("video-edge") ||
                                        reqUrl.contains("ivschannel")
                                    if (block) {
                                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                                    }
                                    return super.shouldInterceptRequest(view, request)
                                }

                                override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                                    if (finished || view == null) return
                                    // Give SPA hydration a moment, then poll up to 8 times
                                    var attempts = 0
                                    fun pollDom() {
                                        if (finished) return
                                        attempts++
                                        view.evaluateJavascript(buildFollowingScraperJs(platform)) { raw ->
                                            if (finished) return@evaluateJavascript
                                            val unwrapped = runCatching {
                                                if (raw == null || raw == "null") null
                                                else JSONObject("""{"v":$raw}""").optString("v")
                                            }.getOrNull()
                                            val parsed = runCatching {
                                                if (unwrapped.isNullOrBlank()) null else JSONObject(unwrapped)
                                            }.getOrNull()
                                            val status = parsed?.optString("status").orEmpty()
                                            if (status == "signin") {
                                                finish(emptyList())
                                                return@evaluateJavascript
                                            }
                                            val links = parsed?.optJSONArray("links")
                                            if (links != null && links.length() > 0 && attempts >= 2) {
                                                finish(parseScrapedLinks(platform, links))
                                                return@evaluateJavascript
                                            }
                                            if (attempts >= 8) {
                                                finish(if (links != null) parseScrapedLinks(platform, links) else emptyList())
                                            } else {
                                                pollRunnable?.let { mainHandler.removeCallbacks(it) }
                                                val nextPoll = Runnable { pollDom() }
                                                pollRunnable = nextPoll
                                                mainHandler.postDelayed(nextPoll, 1100L)
                                            }
                                        }
                                    }
                                    val initialPoll = Runnable { pollDom() }
                                    pollRunnable = initialPoll
                                    mainHandler.postDelayed(initialPoll, 1600L)
                                }
                            }
                            layout(0, 0, 1280, 900)
                            loadUrl(url)
                        }
                        wv = view
                    } catch (t: Throwable) {
                        Log.w("TvFollowingFeed", "[$platform] WebView scrape init failed: ${t.message}")
                        finish(emptyList())
                    }
                }
            }
        } ?: emptyList()
    }

    private fun parseScrapedLinks(platform: String, links: JSONArray): List<LiveChannel> {
        val out = LinkedHashMap<String, LiveChannel>()
        for (i in 0 until links.length()) {
            val pair = links.optJSONArray(i) ?: continue
            val href = pair.optString(0).trim()
            val ownerHref = pair.optString(1).trim()
            val source = LiveCreatorsModel.parseSource(href, expectedPlatform = platform) ?: continue
            val finalSource = if (platform == "youtube" && ownerHref.isNotBlank()) {
                val owner = LiveCreatorsModel.parseSource(ownerHref, expectedPlatform = "youtube")
                if (owner?.channel != null) {
                    source.copy(channel = owner.channel, channelId = owner.channelId, video = null)
                } else {
                    source
                }
            } else {
                source
            }
            val urlKey = LiveCreatorsModel.sourceUrl(finalSource.copy(video = if (finalSource.channel != null) null else finalSource.video)).lowercase()
            if (!out.containsKey(urlKey)) {
                val displayName = finalSource.channel?.removePrefix("@") ?: LiveCreatorsModel.platformDisplayName(platform)
                out[urlKey] = feedChannel(name = displayName, source = finalSource)
            }
        }
        return out.values.toList()
    }

    private fun feedChannel(name: String, source: LiveSource): LiveChannel {
        val url = LiveCreatorsModel.sourceUrl(source)
        return LiveChannel(
            id = "feed-$url",
            name = name.ifBlank { source.channel ?: LiveCreatorsModel.platformDisplayName(source.platform) },
            sources = mapOf(source.platform to source),
            preferred = source.platform,
            autoName = true,
            separate = false,
        )
    }

    companion object {
        private const val CACHE_TTL_MS = 75_000L
        private val YT_INITIAL_DATA_REGEX = Regex("""var\s+ytInitialData\s*=\s*(\{.*?\});\s*</script>""", RegexOption.DOT_MATCHES_ALL)
        private val YT_VIDEO_ID_REGEX = Regex("""^[\w-]{11}$""")
        private const val DESKTOP_CHROME_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/145.0.0.0 Safari/537.36"

        private fun buildFollowingScraperJs(platform: String): String {
            val p = JSONObject.quote(platform)
            return """
                (() => {
                  const platform = $p;
                  if (document.querySelector('[data-a-target="login-button"], button[aria-label="Log in"], ytd-masthead a[href*="ServiceLogin"]') ||
                      [...document.querySelectorAll('header button, nav button')].some(b => /^(Log in|Sign in|Connexion)$/i.test((b.innerText || '').trim()))) {
                    return JSON.stringify({ status: 'signin', links: [] });
                  }
                  const root = document.querySelector('main, [role=main], ytd-browse[page-subtype="subscriptions"]') || document.body;
                  const found = new Map();
                  if (platform === 'youtube') {
                    for (const card of root.querySelectorAll('ytd-rich-item-renderer, ytd-grid-video-renderer, ytd-video-renderer, yt-lockup-view-model')) {
                      const txt = card.innerText || '';
                      const live = /^(LIVE|EN DIRECT)$/im.test(txt) && !/\b(streamed|premiered|diffusé|views|vues)\b/i.test(txt.split('\n').slice(-2).join(' '));
                      if (!live) continue;
                      const video = card.querySelector('a[href*="/watch?v="], a[href*="/live/"]');
                      const channel = card.querySelector('a[href^="/@"], a[href^="/channel/"]');
                      if (video) {
                        try {
                          const u = new URL(video.href);
                          const vid = u.searchParams.get('v');
                          found.set(vid ? u.origin + '/watch?v=' + vid : u.origin + u.pathname, channel ? channel.href : '');
                        } catch (e) {}
                      }
                    }
                  } else {
                    const offline = platform === 'kick' && [...root.querySelectorAll('h2, h3')].find(n => /^(Offline|Hors ligne)$/i.test((n.innerText || '').trim()));
                    for (const a of root.querySelectorAll('a[href^="/"]')) {
                      if (!/^\/[\w-]+\/?$/.test(a.pathname) || a.closest('nav, aside, header')) continue;
                      if (offline && (offline.compareDocumentPosition(a) & Node.DOCUMENT_POSITION_FOLLOWING)) continue;
                      if (platform === 'twitch' && !a.closest('article, [data-a-target*="card"], [data-test-selector*="card"], [data-target*="card"]')) continue;
                      found.set(a.origin + a.pathname, '');
                    }
                  }
                  return JSON.stringify({ status: found.size ? 'ok' : 'empty', links: [...found.entries()] });
                })();
            """.trimIndent()
        }
    }
}
