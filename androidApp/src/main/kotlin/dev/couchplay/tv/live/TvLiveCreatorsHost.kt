package dev.couchplay.tv.live

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import dev.couchplay.shared.ui.components.AndromedaTag
import dev.couchplay.shared.ui.components.AndromedaTagMark
import dev.couchplay.shared.ui.components.AndromedaTagTone
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import dev.andromeda.tv.R
import dev.couchplay.shared.data.live.LiveBroadcastStream
import dev.couchplay.shared.data.live.LiveChannelStatus
import dev.couchplay.shared.data.live.LiveCreatorsMetadataProvider
import dev.couchplay.shared.data.live.LiveCreatorsModel
import dev.couchplay.shared.model.LiveChannel
import dev.couchplay.shared.model.LiveLibrary
import dev.couchplay.shared.model.LiveSource
import dev.couchplay.shared.model.ProfileDataState
import dev.couchplay.shared.platform.currentTimeMillis
import dev.couchplay.shared.ui.components.AndromedaIcons
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.InsetSwitch
import dev.couchplay.shared.ui.components.LocalAppWindowActive
import dev.couchplay.shared.ui.components.LocalFocusTrapRegistry
import dev.couchplay.shared.ui.components.LocalTvBrowseNavCoordinator
import dev.couchplay.shared.ui.components.OverlayTrapEntry
import dev.couchplay.shared.ui.components.PixelStarsBackground
import dev.couchplay.shared.ui.components.QrCodeBox
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.TvDialogWrapper
import dev.couchplay.shared.ui.components.TvIconCircleButton
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

private const val CAPTURED_THUMB_TTL_MS = 6L * 3600_000L

internal fun liveCapturedThumbFile(context: Context, channelId: String): File =
    File(File(context.cacheDir, "live_thumbs"), "${channelId.hashCode().toUInt().toString(16)}.jpg")

internal fun freshCapturedThumbFile(context: Context, channelId: String): File? {
    val f = liveCapturedThumbFile(context, channelId)
    return if (f.isFile && f.length() > 0L && (System.currentTimeMillis() - f.lastModified()) < CAPTURED_THUMB_TTL_MS) f else null
}

/**
 * Coordinates Android TV LIVE browsing, Settings → LIVE management,
 * live status polling, on-device provider sign-in, and fullscreen playback.
 */
@Composable
fun TvLiveCreatorsHost(
    isSettings: Boolean,
    profileState: ProfileDataState,
    metadataProvider: LiveCreatorsMetadataProvider,
    authStore: TvProviderAuthStore,
    deviceAuthClient: TvProviderDeviceAuthClient,
    followingProvider: TvFollowingFeedProvider,
    onUpdateLibrary: (LiveLibrary) -> Unit,
    onSyncCloud: (force: Boolean) -> Unit = {},
    onOpenSettings: () -> Unit,
    onFullscreenChanged: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var accountRevision by remember { mutableStateOf(0) }
    val followedFeedChannels by followingProvider.followsFlow.collectAsState()

    fun normalizeCreatorKey(raw: String?): String =
        raw.orEmpty().lowercase().removePrefix("@").filter { it.isLetterOrDigit() }

    fun extractChannelId(src: LiveSource): String? =
        src.channelId?.takeIf { it.isNotBlank() }
            ?: src.channel?.removePrefix("channel/")?.takeIf { it.startsWith("UC") && it.length >= 20 }

    fun buildMergedLibrary(
        base: LiveLibrary,
        detected: List<LiveChannel>,
        knownStatuses: Map<String, LiveChannelStatus>,
    ): LiveLibrary {
        if (detected.isEmpty()) return base
        val seenUrls = mutableSetOf<String>()
        val seenChannelIds = mutableSetOf<String>()
        val seenVideoIds = mutableSetOf<String>()
        val seenPlatformNames = mutableSetOf<Pair<String, String>>()

        fun recordChannel(ch: LiveChannel) {
            val st = knownStatuses[ch.id]
            ch.sources.forEach { (plat, src) ->
                seenUrls += LiveCreatorsModel.sourceUrl(src.copy(video = null)).lowercase()
                extractChannelId(src)?.let { seenChannelIds += "$plat:${it.lowercase()}" }
                src.video?.takeIf { it.isNotBlank() }?.let { seenVideoIds += it }
                val handleKey = normalizeCreatorKey(src.channel?.removePrefix("channel/"))
                if (handleKey.isNotEmpty() && !src.channel.orEmpty().startsWith("channel/")) {
                    seenPlatformNames += (plat to handleKey)
                }
                val chNameKey = normalizeCreatorKey(ch.name)
                if (chNameKey.isNotEmpty()) seenPlatformNames += (plat to chNameKey)
                val bestNameKey = normalizeCreatorKey(st?.bestDisplayName)
                if (bestNameKey.isNotEmpty()) seenPlatformNames += (plat to bestNameKey)
                val platStatus = st?.platforms?.get(plat)
                val platNameKey = normalizeCreatorKey(platStatus?.name)
                if (platNameKey.isNotEmpty()) seenPlatformNames += (plat to platNameKey)
                platStatus?.activeVideoId?.takeIf { it.isNotBlank() }?.let { seenVideoIds += it }
                platStatus?.streams.orEmpty().forEach { s ->
                    if (s.videoId.isNotBlank()) seenVideoIds += s.videoId
                }
            }
        }

        // Seed with all saved channels (and their resolved multi-stream IDs/display names)
        base.creators.forEach(::recordChannel)
        // Also check effective grouped statuses in case a saved channel is keyed by group id
        LiveCreatorsModel.effectiveChannels(base, includeHidden = true).forEach(::recordChannel)

        val extra = mutableListOf<LiveChannel>()
        for (feed in detected) {
            val src = feed.sources[feed.preferred] ?: continue
            val plat = src.platform
            val baseUrl = LiveCreatorsModel.sourceUrl(src.copy(video = null)).lowercase()
            val cidKey = extractChannelId(src)?.let { "$plat:${it.lowercase()}" }
            val vid = src.video?.takeIf { it.isNotBlank() }
            val st = knownStatuses[feed.id]
            val feedNames = listOfNotNull(
                normalizeCreatorKey(feed.name).takeIf { it.isNotEmpty() },
                normalizeCreatorKey(src.channel?.takeUnless { it.startsWith("channel/") }).takeIf { it.isNotEmpty() },
                normalizeCreatorKey(st?.bestDisplayName).takeIf { it.isNotEmpty() },
                normalizeCreatorKey(st?.platforms?.get(plat)?.name).takeIf { it.isNotEmpty() },
            )
            val feedVids = buildList {
                if (vid != null) add(vid)
                st?.platforms?.get(plat)?.activeVideoId?.takeIf { it.isNotBlank() }?.let { add(it) }
                st?.platforms?.get(plat)?.streams.orEmpty().forEach { if (it.videoId.isNotBlank()) add(it.videoId) }
            }

            val isDup = baseUrl in seenUrls ||
                (cidKey != null && cidKey in seenChannelIds) ||
                feedVids.any { it in seenVideoIds } ||
                feedNames.any { (plat to it) in seenPlatformNames }

            if (!isDup) {
                extra += feed
                recordChannel(feed)
            }
        }
        return if (extra.isEmpty()) base else base.copy(creators = base.creators + extra)
    }

    val library = profileState.preferences.liveLibrary ?: remember { LiveCreatorsModel.emptyLibrary(0L) }
    var statuses by remember(profileState.profile.id) { mutableStateOf<Map<String, LiveChannelStatus>>(emptyMap()) }
    // In Settings -> Manage, include hidden auto-detected follows too so users can inspect & restore them
    val combinedFollows = remember(followedFeedChannels, library.hiddenFollows, isSettings) {
        if (isSettings && library.hiddenFollows.isNotEmpty()) {
            followedFeedChannels + library.hiddenFollows
        } else {
            followedFeedChannels
        }
    }
    val mergedLibrary = remember(library, combinedFollows, statuses) {
        buildMergedLibrary(library, combinedFollows, statuses)
    }
    val resolvedNames = remember(statuses) {
        statuses.mapValues { (_, st) -> st.bestDisplayName }
    }
    val visibleChannels = remember(mergedLibrary, resolvedNames) {
        LiveCreatorsModel.effectiveChannels(mergedLibrary, includeHidden = false, resolvedNames = resolvedNames)
    }
    val allChannels = remember(mergedLibrary, resolvedNames) {
        LiveCreatorsModel.effectiveChannels(mergedLibrary, includeHidden = true, resolvedNames = resolvedNames)
    }

    val targetChannels = if (isSettings) allChannels else visibleChannels

    // Seed instantly from last-known provider snapshot so returning to the LIVE tab is 0ms instant
    LaunchedEffect(profileState.profile.id, targetChannels) {
        val snap = metadataProvider.snapshotFor(targetChannels)
        if (snap.isNotEmpty()) {
            statuses = snap + statuses
        }
    }
    var refreshing by remember(profileState.profile.id) { mutableStateOf(false) }
    var refreshJob by remember(profileState.profile.id) { mutableStateOf<Job?>(null) }
    var activeSession by remember(profileState.profile.id) { mutableStateOf<LivePlaybackSession?>(null) }
    var pendingBroadcastPicker by remember(profileState.profile.id) { mutableStateOf<Pair<LiveChannel, LiveChannelStatus>?>(null) }
    var showAddChannelModal by remember { mutableStateOf(false) }
    var signInPlatform by remember { mutableStateOf<String?>(null) }
    var capturedThumbRevision by remember { mutableIntStateOf(0) }

    LaunchedEffect(activeSession != null) {
        // Release background provider WebViews and metadata requests before playback.
        if (activeSession != null) refreshJob?.cancel()
        onFullscreenChanged(activeSession != null)
    }
    DisposableEffect(Unit) {
        onDispose {
            refreshJob?.cancel()
            onFullscreenChanged(false)
        }
    }

    fun triggerRefresh(force: Boolean) {
        // Pull latest cloud LIVE preferences (hidden channels / groups edited on PC or Mac)
        onSyncCloud(force)
        // Populate any freshly added channels from snapshot before streaming network updates
        val snap = metadataProvider.snapshotFor(targetChannels)
        if (snap.isNotEmpty()) {
            statuses = statuses + snap
        }
        refreshJob?.cancel()
        refreshJob = scope.launch {
            refreshing = true
            try {
                // 1) Stream live metadata for all currently known channels immediately
                if (targetChannels.isNotEmpty()) {
                    metadataProvider.refreshChannelsProgressive(
                        channels = targetChannels,
                        force = force,
                    ) { chId, chStatus ->
                        withContext(Dispatchers.Main.immediate) {
                            statuses = statuses + (chId to chStatus)
                        }
                    }
                }
                // 2) Auto-detect live followed channels from on-device signed-in accounts (Twitch / Kick / YouTube)
                // Runs on both LIVE and Manage so Settings -> LIVE always shows every live & hidden channel!
                val detected = followingProvider.refreshLiveFollows(force = force)
                if (detected.isNotEmpty()) {
                    val mergedDetected = if (isSettings && library.hiddenFollows.isNotEmpty()) {
                        detected + library.hiddenFollows
                    } else {
                        detected
                    }
                    val nextEffective = LiveCreatorsModel.effectiveChannels(
                        library = buildMergedLibrary(library, mergedDetected, statuses),
                        includeHidden = isSettings,
                        resolvedNames = statuses.mapValues { (_, st) -> st.bestDisplayName },
                    )
                    metadataProvider.refreshChannelsProgressive(
                        channels = nextEffective,
                        force = false,
                    ) { chId, chStatus ->
                        withContext(Dispatchers.Main.immediate) {
                            statuses = statuses + (chId to chStatus)
                        }
                    }
                }
            } finally {
                refreshing = false
            }
        }
    }

    // Refresh live metadata & auto-detected follows on tab open, library edits, account sign-ins, and periodically
    val appWindowActive = LocalAppWindowActive.current
    LaunchedEffect(library, activeSession == null, isSettings, accountRevision, appWindowActive) {
        if (activeSession == null && appWindowActive) {
            triggerRefresh(force = accountRevision > 0)
            if (!isSettings) {
                while (true) {
                    delay(90_000L)
                    triggerRefresh(force = true)
                }
            }
        }
    }

    fun launchChannel(channel: LiveChannel, forcedYoutubeVideoId: String? = null) {
        val status = statuses[channel.id]
        val livePlatforms = status?.livePlatforms.orEmpty()
        val videoPlatform = LiveCreatorsModel.resolveDefaultVideoPlatform(channel, library, livePlatforms)
        val ytStreams = status?.platforms?.get("youtube")?.streams.orEmpty()
        if (videoPlatform == "youtube" && forcedYoutubeVideoId == null && ytStreams.size > 1 && status != null) {
            pendingBroadcastPicker = channel to status
            return
        }
        val chatPlatform = LiveCreatorsModel.resolveDefaultChatPlatform(channel, library, videoPlatform)
        activeSession = LivePlaybackSession(
            channel = channel,
            status = status,
            videoPlatform = videoPlatform,
            chatPlatform = chatPlatform,
            youtubeVideoId = forcedYoutubeVideoId ?: ytStreams.firstOrNull()?.videoId,
        )
    }

    val currentSession = activeSession
    if (!isSettings && currentSession != null) {
        AndroidLivePlayer(
            session = currentSession,
            initialSidebarVisible = library.sidebarVisible,
            onSidebarVisibilityChanged = { visible ->
                if (library.sidebarVisible != visible) {
                    onUpdateLibrary(
                        library.copy(
                            updatedAtMs = maxOf(currentTimeMillis(), library.updatedAtMs + 1L),
                            sidebarVisible = visible,
                        ),
                    )
                }
            },
            onSwitchVideoPlatform = { nextPlatform ->
                activeSession = currentSession.copy(videoPlatform = nextPlatform)
            },
            onSwitchChatPlatform = { nextChat ->
                activeSession = currentSession.copy(chatPlatform = nextChat)
            },
            onSwitchYoutubeStream = { stream ->
                activeSession = currentSession.copy(
                    videoPlatform = "youtube",
                    youtubeVideoId = stream.videoId,
                )
            },
            onFirstFrameCaptured = { capturedThumbRevision++ },
            onExit = { activeSession = null },
        )
        return
    }

    fun mergeImportedChannels(items: List<ImportedCreatorChannel>): Int {
        if (items.isEmpty()) return 0
        var updated = library
        var now = currentTimeMillis()
        for (item in items) {
            now = maxOf(now + 1L, updated.updatedAtMs + 1L)
            updated = LiveCreatorsModel.addOrMergeChannel(
                library = updated,
                name = item.name,
                sources = mapOf(item.source.platform to item.source),
                nowMs = now,
            )
        }
        onUpdateLibrary(updated)
        return items.size
    }

    if (isSettings) {
        TvLiveSettingsSection(
            library = library,
            allChannels = allChannels,
            statuses = statuses,
            authStore = authStore,
            deviceAuthClient = deviceAuthClient,
            accountRevision = accountRevision,
            onAccountChanged = { accountRevision++ },
            onImportChannels = { items -> mergeImportedChannels(items) },
            onUpdateLibrary = onUpdateLibrary,
            onAddChannelClick = { showAddChannelModal = true },
            onSignInPlatform = { signInPlatform = it },
        )
    } else {
        TvLiveLibraryScreen(
            visibleChannels = visibleChannels,
            statuses = statuses,
            refreshing = refreshing,
            capturedThumbRevision = capturedThumbRevision,
            onRefresh = { triggerRefresh(force = true) },
            onSelectChannel = { ch -> launchChannel(ch) },
            onAddChannelClick = { showAddChannelModal = true },
            onOpenSettings = onOpenSettings,
        )
    }

    // Simultaneous YouTube Broadcast Picker
    pendingBroadcastPicker?.let { (channel, status) ->
        val fr = LocalAppStrings.current.isFrench
        val streams = status.platforms["youtube"]?.streams.orEmpty()
        val firstBroadcastFocus = remember { FocusRequester() }
        LaunchedEffect(streams) {
            delay(50L)
            runCatching { firstBroadcastFocus.requestFocus() }
        }
        TvDialogWrapper(onDismissRequest = { pendingBroadcastPicker = null }) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier
                    .widthIn(min = 420.dp, max = 640.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF0E0E10))
                    .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(18.dp))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (fr) "${status.bestDisplayName} — Choisir un flux" else "${status.bestDisplayName} — Choose Broadcast",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                streams.forEachIndexed { idx, stream ->
                    FocusableSurface(
                        onClick = {
                            pendingBroadcastPicker = null
                            launchChannel(channel, forcedYoutubeVideoId = stream.videoId)
                        },
                        modifier = if (idx == 0) Modifier.fillMaxWidth().focusRequester(firstBroadcastFocus) else Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        containerColor = Color(0xFF18181B),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (!stream.thumbnail.isNullOrBlank()) {
                                val pickerCtx = LocalContext.current
                                val pickerThumbModel = remember(stream.thumbnail, pickerCtx) {
                                    ImageRequest.Builder(pickerCtx)
                                        .data(stream.thumbnail)
                                        .size(320, 180)
                                        .precision(Precision.INEXACT)
                                        .build()
                                }
                                AsyncImage(
                                    model = pickerThumbModel,
                                    contentDescription = stream.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(120.dp)
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stream.title,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "YouTube · LIVE",
                                    color = Color(0xFFEF4444),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    // Add Channel Modal
    if (showAddChannelModal) {
        AddLiveChannelModal(
            metadataProvider = metadataProvider,
            onAdd = { name, sources ->
                val updated = LiveCreatorsModel.addOrMergeChannel(
                    library = library,
                    name = name,
                    sources = sources,
                    nowMs = currentTimeMillis(),
                )
                onUpdateLibrary(updated)
                showAddChannelModal = false
            },
            onDismiss = { showAddChannelModal = false },
        )
    }

    // On-device Provider Account QR + WebView Sign-In Modal
    signInPlatform?.let { platform ->
        ProviderAccountSignInModal(
            platform = platform,
            authStore = authStore,
            deviceAuthClient = deviceAuthClient,
            onAccountChanged = { accountRevision++ },
            onImportChannels = { items -> mergeImportedChannels(items) },
            onDismiss = {
                accountRevision++
                signInPlatform = null
            },
        )
    }
}

@Composable
private fun TvLiveLibraryScreen(
    visibleChannels: List<LiveChannel>,
    statuses: Map<String, LiveChannelStatus>,
    refreshing: Boolean,
    capturedThumbRevision: Int,
    onRefresh: () -> Unit,
    onSelectChannel: (LiveChannel) -> Unit,
    onAddChannelClick: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val fr = strings.isFrench
    val accent = LocalAndromedaAccent.current
    val tvNavCoordinator = LocalTvBrowseNavCoordinator.current
    val gridState = rememberLazyGridState()
    val firstContentFocus = remember { FocusRequester() }
    val scrollScope = rememberCoroutineScope()

    val liveChannels = remember(visibleChannels, statuses) {
        visibleChannels
            .filter { statuses[it.id]?.isAnyLive == true }
            .sortedByDescending { statuses[it.id]?.combinedViewers ?: -1 }
    }
    val offlineChannels = remember(visibleChannels, statuses) {
        visibleChannels.filter { statuses[it.id]?.isAnyLive != true }
    }

    DisposableEffect(tvNavCoordinator, gridState, firstContentFocus) {
        tvNavCoordinator.firstContentFocusRequester = firstContentFocus
        tvNavCoordinator.onScrollToTop = {
            scrollScope.launch { gridState.scrollToItem(0) }
        }
        onDispose {
            if (tvNavCoordinator.firstContentFocusRequester === firstContentFocus) {
                tvNavCoordinator.firstContentFocusRequester = null
            }
            tvNavCoordinator.onScrollToTop = null
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(CouchColors.BgVoid)) {
        PixelStarsBackground(modifier = Modifier.fillMaxSize())

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 16.dp, bottom = 56.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            // Header Row
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp) {
                                tvNavCoordinator.focusTopNav()
                            } else {
                                false
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (liveChannels.isNotEmpty() || visibleChannels.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444)),
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = if (fr) "En direct" else "Live",
                                    color = Color(0xFFEF4444),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (!fr) {
                                    Text(
                                        text = "Now",
                                        color = Color.White,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = if (fr) "Hors ligne" else "Offline",
                                color = CouchColors.TextSecondary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (refreshing) {
                            CircularProgressIndicator(
                                color = accent.primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HeaderPillButton(
                            icon = Icons.Rounded.Refresh,
                            label = if (refreshing) (if (fr) "Actualisation…" else "Refreshing…") else (if (fr) "Actualiser" else "Refresh"),
                            onClick = onRefresh,
                            modifier = if (visibleChannels.isEmpty()) Modifier else Modifier.focusRequester(firstContentFocus),
                        )
                        HeaderPillButton(
                            icon = Icons.Rounded.Add,
                            label = if (fr) "Ajouter une chaîne" else "Add Channel",
                            onClick = onAddChannelClick,
                            modifier = if (visibleChannels.isEmpty()) Modifier.focusRequester(firstContentFocus) else Modifier,
                        )
                        HeaderPillButton(
                            icon = Icons.Rounded.Settings,
                            label = if (fr) "Gérer" else "Manage",
                            onClick = onOpenSettings,
                        )
                    }
                }
            }

            if (visibleChannels.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 48.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF0E0E10))
                            .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(20.dp))
                            .padding(36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sensors,
                            contentDescription = null,
                            tint = accent.primary,
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text = if (fr) "Aucune chaîne LIVE enregistrée" else "No LIVE channels yet",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (fr) {
                                "Ajoutez vos créateurs Twitch, Kick ou YouTube ici, ou synchronisez-les automatiquement depuis Andromeda sur Mac ou Windows."
                            } else {
                                "Add Twitch, Kick, or YouTube creators right here, or sync your saved channels automatically from Andromeda on Mac or Windows."
                            },
                            color = CouchColors.TextSecondary,
                            fontSize = 14.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvActionButton(
                                label = if (fr) "Ajouter une chaîne" else "Add Channel",
                                primary = true,
                                onClick = onAddChannelClick,
                            )
                            TvActionButton(
                                label = if (fr) "Réglages LIVE" else "LIVE Settings",
                                onClick = onOpenSettings,
                            )
                        }
                    }
                }
            } else {
                if (liveChannels.isNotEmpty()) {
                    items(liveChannels, key = { "live_${it.id}" }) { channel ->
                        val capturedThumb = remember(channel.id, capturedThumbRevision) {
                            freshCapturedThumbFile(context, channel.id)
                        }
                        LiveChannelCard(
                            channel = channel,
                            status = statuses[channel.id],
                            isLive = true,
                            capturedThumbFile = capturedThumb,
                            onClick = { onSelectChannel(channel) },
                        )
                    }
                }

                if (offlineChannels.isNotEmpty()) {
                    if (liveChannels.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = if (fr) "Hors ligne" else "Offline",
                                color = CouchColors.TextSecondary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    }
                    items(offlineChannels, key = { "off_${it.id}" }) { channel ->
                        LiveChannelCard(
                            channel = channel,
                            status = statuses[channel.id],
                            isLive = false,
                            onClick = { onSelectChannel(channel) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAndromedaAccent.current
    FocusableSurface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        containerColor = Color(0xFF18181B),
        focusedContainerColor = accent.primary,
        scaleOnFocus = 1.04f,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun LiveChannelCard(
    channel: LiveChannel,
    status: LiveChannelStatus?,
    isLive: Boolean,
    capturedThumbFile: File? = null,
    onClick: () -> Unit,
) {
    val fr = LocalAppStrings.current.isFrench
    val displayName = status?.bestDisplayName ?: channel.name
    val thumbnail = status?.bestThumbnail
    val avatar = status?.bestAvatar
    var providerThumbError by remember(thumbnail) { mutableStateOf(false) }
    val effectiveThumbModel: Any? = when {
        !thumbnail.isNullOrBlank() && !providerThumbError -> thumbnail
        isLive && capturedThumbFile != null -> capturedThumbFile
        else -> null
    }
    val primaryLive = status?.primaryLiveStatus
    val streamTitle = primaryLive?.title?.takeIf { it.isNotBlank() }
    val viewersText = LiveCreatorsModel.formatViewerCount(status?.combinedViewers)
    val ytStreamCount = status?.platforms?.get("youtube")?.streams?.size ?: 0
    val available = LiveCreatorsModel.availablePlatforms(channel)

    val context = LocalContext.current
    val thumbModel = remember(effectiveThumbModel, context) {
        effectiveThumbModel?.let { data ->
            ImageRequest.Builder(context)
                .data(data)
                .size(480, 270)
                .precision(Precision.INEXACT)
                .build()
        }
    }
    val avatarModel = remember(avatar, context) {
        avatar?.takeIf { it.isNotBlank() }?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(128, 128)
                .precision(Precision.INEXACT)
                .build()
        }
    }
    FocusableSurface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isLive) 1f else 0.72f),
        shape = RoundedCornerShape(16.dp),
        containerColor = Color(0xFF111113),
        focusedContainerColor = Color(0xFF1E1E21),
        scaleOnFocus = 1.05f,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color(0xFF08080A)),
            ) {
                // Always keep neutral OLED charcoal + avatar/icon placeholder underneath so cards are never blank while images load
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF111114)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (effectiveThumbModel == null && avatarModel != null) {
                        AsyncImage(
                            model = avatarModel,
                            contentDescription = displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(64.dp).clip(CircleShape),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Sensors,
                            contentDescription = null,
                            tint = CouchColors.TextMuted,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
                if (thumbModel != null) {
                    AsyncImage(
                        model = thumbModel,
                        contentDescription = displayName,
                        contentScale = ContentScale.Crop,
                        onError = { if (effectiveThumbModel == thumbnail) providerThumbError = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Bottom gradient for crisp overlay legibility
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0xA6000000)),
                                startY = 120f,
                            ),
                        ),
                )

                // Top-left Live / Offline + Viewer count badge
                Row(
                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isLive) {
                        AndromedaTag(
                            text = if (viewersText.isNotEmpty()) "LIVE · $viewersText" else "LIVE",
                            tone = AndromedaTagTone.CRIMSON,
                            mark = AndromedaTagMark.LIVE_SIGNAL,
                            compact = true,
                            tilted = true,
                        )
                        if (ytStreamCount > 1) {
                            AndromedaTag(
                                text = "$ytStreamCount ${if (fr) "FLUX" else "STREAMS"}",
                                tone = AndromedaTagTone.TEAL,
                                mark = AndromedaTagMark.PLAY_CIRCLE,
                                compact = true,
                                tilted = true,
                            )
                        }
                    } else {
                        AndromedaTag(
                            text = if (fr) "HORS LIGNE" else "OFFLINE",
                            tone = AndromedaTagTone.CHARCOAL,
                            mark = AndromedaTagMark.EYE_OFF,
                            compact = true,
                            tilted = true,
                        )
                    }
                }

                // Bottom-right platform badges
                Row(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    available.forEach { platform ->
                        val platformLive = status?.platforms?.get(platform)?.isLive == true
                        val platTone = when (platform) {
                            "twitch" -> if (platformLive) AndromedaTagTone.VIOLET else AndromedaTagTone.CHARCOAL
                            "kick" -> if (platformLive) AndromedaTagTone.EMERALD else AndromedaTagTone.CHARCOAL
                            else -> if (platformLive) AndromedaTagTone.CRIMSON else AndromedaTagTone.CHARCOAL
                        }
                        val logo = when (platform) {
                            "twitch" -> R.drawable.live_platform_twitch
                            "kick" -> R.drawable.live_platform_kick
                            "youtube" -> R.drawable.live_platform_youtube
                            else -> null
                        }
                        AndromedaTag(
                            text = LiveCreatorsModel.platformDisplayName(platform),
                            tone = platTone,
                            compact = true,
                            tilted = false,
                            markPainter = logo?.let { painterResource(it) },
                        )
                    }
                }
            }

            // Card footer with avatar, name, and stream title
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1F1F23)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    if (avatarModel != null) {
                        AsyncImage(
                            model = avatarModel,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        color = Color.White,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = streamTitle ?: primaryLive?.category ?: available.joinToString(" · ") {
                            LiveCreatorsModel.platformDisplayName(it)
                        },
                        color = CouchColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun TvLiveSettingsSection(
    library: LiveLibrary,
    allChannels: List<LiveChannel>,
    statuses: Map<String, LiveChannelStatus>,
    authStore: TvProviderAuthStore,
    deviceAuthClient: TvProviderDeviceAuthClient,
    accountRevision: Int,
    onAccountChanged: () -> Unit,
    onImportChannels: (List<ImportedCreatorChannel>) -> Int,
    onUpdateLibrary: (LiveLibrary) -> Unit,
    onAddChannelClick: () -> Unit,
    onSignInPlatform: (String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val fr = strings.isFrench
    val accent = LocalAndromedaAccent.current
    val scope = rememberCoroutineScope()
    var showHiddenOnly by remember { mutableStateOf(false) }
    var pendingRemoval by remember(library) { mutableStateOf<LiveChannel?>(null) }
    var importingPlatform by remember { mutableStateOf<String?>(null) }
    var importNotice by remember { mutableStateOf<String?>(null) }

    val twitchSummary = remember(accountRevision) { authStore.getTwitchSummary() }
    val googleSummary = remember(accountRevision) { authStore.getGoogleSummary() }
    val cookieSignedIn = remember(accountRevision) {
        mapOf(
            "twitch" to hasProviderWebViewSession("twitch"),
            "kick" to hasProviderWebViewSession("kick"),
            "youtube" to hasProviderWebViewSession("youtube"),
        )
    }

    val filteredChannels = remember(allChannels, showHiddenOnly, library, statuses) {
        if (showHiddenOnly) {
            allChannels.filter { LiveCreatorsModel.isChannelHidden(it, library, statuses[it.id]?.bestDisplayName) }
        } else {
            allChannels
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = strings.navLiveCreators,
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (fr) {
                        "Vos chaînes, groupes et préférences LIVE sont synchronisés avec Andromeda Cloud. Vos connexions Twitch, Kick et YouTube restent uniquement sur ce téléviseur."
                    } else {
                        "Your LIVE channels, groups, and preferences sync via Andromeda Cloud. Your Twitch, Kick, and YouTube logins stay exclusively on this TV."
                    },
                    color = CouchColors.TextSecondary,
                    fontSize = 13.5.sp,
                )
            }
        }

        // Synced LIVE Preferences
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0E0E10))
                    .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(16.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = if (fr) "Préférences synchronisées" else "Synced Preferences",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                SettingsToggleRow(
                    title = if (fr) "Afficher le chat par défaut" else "Show live chat sidebar by default",
                    subtitle = if (fr) "Ouvre automatiquement la colonne de chat à droite du lecteur." else "Automatically opens the right-hand chat column when starting a stream.",
                    checked = library.sidebarVisible,
                    onToggle = {
                        onUpdateLibrary(
                            library.copy(
                                updatedAtMs = maxOf(currentTimeMillis(), library.updatedAtMs + 1L),
                                sidebarVisible = !library.sidebarVisible,
                            ),
                        )
                    },
                )
                SettingsToggleRow(
                    title = if (fr) "Regrouper automatiquement les chaînes" else "Auto-group matching channels",
                    subtitle = if (fr) "Combine automatiquement les pseudos identiques entre Twitch, Kick et YouTube." else "Automatically combines identical handles across Twitch, Kick, and YouTube.",
                    checked = library.autoGroup,
                    onToggle = {
                        onUpdateLibrary(
                            library.copy(
                                updatedAtMs = maxOf(currentTimeMillis(), library.updatedAtMs + 1L),
                                autoGroup = !library.autoGroup,
                            ),
                        )
                    },
                )
            }
        }

        // On-Device Provider Accounts (QR Scan Login + Official Device Auth)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0E0E10))
                    .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(16.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (fr) "Comptes sur cet appareil (Scan QR · Privé)" else "On-Device Provider Accounts (QR Scan · Private)",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (fr) {
                        "Scannez le code QR avec votre téléphone pour vous connecter sans taper à la télécommande (Twitch Turbo, YouTube Premium, Kick + import des abonnements). Toutes les sessions restent uniquement sur ce téléviseur."
                    } else {
                        "Scan the QR code with your phone to sign in without typing on your remote (Twitch Turbo, YouTube Premium, Kick + Following import). All sessions stay strictly local to this TV."
                    },
                    color = CouchColors.TextSecondary,
                    fontSize = 12.5.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiveCreatorsModel.PLATFORMS.forEach { platform ->
                        val oauthAccount = when (platform) {
                            "twitch" -> twitchSummary
                            "youtube" -> googleSummary
                            else -> null
                        }
                        val isConnected = (cookieSignedIn[platform] == true) || oauthAccount != null
                        FocusableSurface(
                            onClick = { onSignInPlatform(platform) },
                            shape = RoundedCornerShape(12.dp),
                            containerColor = Color(0xFF1A1A1D),
                            focusedContainerColor = accent.primary,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                                Text(
                                    text = LiveCreatorsModel.platformDisplayName(platform),
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (isConnected) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF22C55E)),
                                    )
                                }
                            }
                        }
                    }
                }

                // Connected Official OAuth Device Accounts (1-click Following / Subscriptions import)
                if (twitchSummary != null || googleSummary != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        twitchSummary?.let { acc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF141417))
                                    .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF22C55E), modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "Twitch · ${acc.displayName}",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FocusableSurface(
                                        onClick = {
                                            if (importingPlatform != null) return@FocusableSurface
                                            scope.launch {
                                                importingPlatform = "twitch"
                                                importNotice = null
                                                val res = deviceAuthClient.importTwitchFollowing()
                                                res.onSuccess { list ->
                                                    val count = onImportChannels(list)
                                                    importNotice = if (fr) "$count chaînes Twitch importées." else "Imported $count Twitch followed channels."
                                                }.onFailure { err ->
                                                    importNotice = if (fr) "Échec de l'import Twitch (${err.message})." else "Twitch import failed (${err.message})."
                                                }
                                                importingPlatform = null
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        containerColor = Color(0xFF222226),
                                        focusedContainerColor = accent.primary,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                            Text(
                                                text = if (importingPlatform == "twitch") (if (fr) "Import…" else "Importing…") else (if (fr) "Importer mes suivis" else "Import Following"),
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                    FocusableSurface(
                                        onClick = {
                                            authStore.clearTwitchSession()
                                            onAccountChanged()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        containerColor = Color(0xFF2A161A),
                                        focusedContainerColor = Color(0xFFDC2626),
                                    ) {
                                        Text(
                                            text = if (fr) "Déconnecter" else "Disconnect",
                                            color = Color(0xFFFCA5A5),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }

                        googleSummary?.let { acc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF141417))
                                    .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF22C55E), modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "YouTube · ${acc.displayName}",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FocusableSurface(
                                        onClick = {
                                            if (importingPlatform != null) return@FocusableSurface
                                            scope.launch {
                                                importingPlatform = "youtube"
                                                importNotice = null
                                                val res = deviceAuthClient.importYouTubeSubscriptions()
                                                res.onSuccess { list ->
                                                    val count = onImportChannels(list)
                                                    importNotice = if (fr) "$count abonnements YouTube importés." else "Imported $count YouTube subscriptions."
                                                }.onFailure { err ->
                                                    importNotice = if (fr) "Échec de l'import YouTube (${err.message})." else "YouTube import failed (${err.message})."
                                                }
                                                importingPlatform = null
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        containerColor = Color(0xFF222226),
                                        focusedContainerColor = accent.primary,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                            Text(
                                                text = if (importingPlatform == "youtube") (if (fr) "Import…" else "Importing…") else (if (fr) "Importer abonnements" else "Import Subscriptions"),
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                    FocusableSurface(
                                        onClick = {
                                            authStore.clearGoogleSession()
                                            onAccountChanged()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        containerColor = Color(0xFF2A161A),
                                        focusedContainerColor = Color(0xFFDC2626),
                                    ) {
                                        Text(
                                            text = if (fr) "Déconnecter" else "Disconnect",
                                            color = Color(0xFFFCA5A5),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                importNotice?.let { msg ->
                    Text(
                        text = msg,
                        color = accent.primary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        // Saved Channels Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = if (fr) "Chaînes (${allChannels.size})" else "Channels (${allChannels.size})",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    FocusableSurface(
                        onClick = { showHiddenOnly = !showHiddenOnly },
                        shape = RoundedCornerShape(10.dp),
                        containerColor = if (showHiddenOnly) accent.primary else Color(0xFF1A1A1D),
                    ) {
                        Text(
                            text = if (fr) "Masquées (${library.hiddenChannels.size})" else "Hidden (${library.hiddenChannels.size})",
                            color = if (showHiddenOnly) Color.Black else Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                TvActionButton(
                    label = if (fr) "+ Ajouter une chaîne" else "+ Add Channel",
                    primary = true,
                    onClick = onAddChannelClick,
                )
            }
        }

        if (filteredChannels.isEmpty()) {
            item {
                Text(
                    text = if (showHiddenOnly) {
                        if (fr) "Aucune chaîne masquée." else "No hidden channels."
                    } else {
                        if (fr) "Aucune chaîne enregistrée pour l'instant." else "No saved channels yet."
                    },
                    color = CouchColors.TextMuted,
                    fontSize = 13.5.sp,
                )
            }
        } else {
            items(filteredChannels, key = { it.id }) { channel ->
                val status = statuses[channel.id]
                val isHidden = LiveCreatorsModel.isChannelHidden(channel, library, status?.bestDisplayName)
                val available = LiveCreatorsModel.availablePlatforms(channel)
                val currentVideo = LiveCreatorsModel.resolveDefaultVideoPlatform(channel, library)
                val currentChat = LiveCreatorsModel.resolveDefaultChatPlatform(channel, library, currentVideo)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0E0E10))
                        .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val rowDisplayName = status?.bestDisplayName ?: channel.name
                    val rowAvatar = status?.bestAvatar
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1A1A1E))
                            .border(1.dp, Color(0x24FFFFFF), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = rowDisplayName.take(2).uppercase(),
                            color = CouchColors.TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (!rowAvatar.isNullOrBlank()) {
                            val rowCtx = LocalContext.current
                            val rowAvatarModel = remember(rowAvatar, rowCtx) {
                                ImageRequest.Builder(rowCtx)
                                    .data(rowAvatar)
                                    .size(128, 128)
                                    .precision(Precision.INEXACT)
                                    .build()
                            }
                            AsyncImage(
                                model = rowAvatarModel,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = rowDisplayName,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = available.joinToString(" · ") { LiveCreatorsModel.platformDisplayName(it) },
                            color = CouchColors.TextSecondary,
                            fontSize = 12.sp,
                        )
                    }

                    if (available.size > 1) {
                        // Cycle default video source
                        FocusableSurface(
                            onClick = {
                                val nextIdx = (available.indexOf(currentVideo) + 1) % available.size
                                val nextVideo = available[nextIdx]
                                onUpdateLibrary(
                                    LiveCreatorsModel.setSourceDefaults(
                                        library = library,
                                        channelId = channel.id,
                                        videoPlatform = nextVideo,
                                        chatPlatform = currentChat,
                                        nowMs = currentTimeMillis(),
                                    ),
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            containerColor = Color(0xFF1A1A1D),
                        ) {
                            Text(
                                text = "${if (fr) "Vidéo" else "Video"}: ${LiveCreatorsModel.platformDisplayName(currentVideo)}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                        // Cycle default chat source
                        FocusableSurface(
                            onClick = {
                                val nextIdx = (available.indexOf(currentChat) + 1) % available.size
                                val nextChat = available[nextIdx]
                                onUpdateLibrary(
                                    LiveCreatorsModel.setSourceDefaults(
                                        library = library,
                                        channelId = channel.id,
                                        videoPlatform = currentVideo,
                                        chatPlatform = nextChat,
                                        nowMs = currentTimeMillis(),
                                    ),
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            containerColor = Color(0xFF1A1A1D),
                        ) {
                            Text(
                                text = "Chat: ${LiveCreatorsModel.platformDisplayName(currentChat)}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                        // Separate group
                        FocusableSurface(
                            onClick = {
                                onUpdateLibrary(LiveCreatorsModel.separateGroup(library, channel, currentTimeMillis()))
                            },
                            shape = CircleShape,
                            containerColor = Color(0xFF1A1A1D),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LinkOff,
                                contentDescription = if (fr) "Séparer le groupe" else "Separate group",
                                tint = Color.White,
                                modifier = Modifier.padding(8.dp).size(16.dp),
                            )
                        }
                    }

                    // Hide / Unhide toggle
                    FocusableSurface(
                        onClick = {
                            onUpdateLibrary(LiveCreatorsModel.setChannelHidden(library, channel, !isHidden, currentTimeMillis()))
                        },
                        shape = CircleShape,
                        containerColor = Color(0xFF1A1A1D),
                    ) {
                        Icon(
                            imageVector = if (isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = if (isHidden) (if (fr) "Afficher" else "Restore") else (if (fr) "Masquer" else "Hide"),
                            tint = if (isHidden) accent.primary else Color.White,
                            modifier = Modifier.padding(8.dp).size(16.dp),
                        )
                    }

                    // Delete channel (only for manually saved channels; auto-detected follows use Hide)
                    if (!channel.id.startsWith("feed-")) {
                        FocusableSurface(
                            onClick = {
                                pendingRemoval = channel
                            },
                            shape = CircleShape,
                            containerColor = Color(0xFF2A161A),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = if (fr) "Supprimer" else "Remove",
                                tint = Color(0xFFFCA5A5),
                                modifier = Modifier.padding(8.dp).size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        // Restore hidden follow URLs that aren't in saved/loaded channels
        if (showHiddenOnly && library.hiddenChannels.isNotEmpty()) {
            val shownUrls = allChannels.flatMap { ch ->
                ch.sources.values.flatMap { s ->
                    listOf(LiveCreatorsModel.visibilityKey(s).lowercase(), LiveCreatorsModel.sourceUrl(s).lowercase())
                }
            }.toSet()
            val orphanHidden = library.hiddenChannels.filterNot { it.lowercase() in shownUrls }
            items(orphanHidden, key = { "hidden_$it" }) { url ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0E0E10))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(url, color = CouchColors.TextSecondary, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                    TvActionButton(
                        label = if (fr) "Restaurer" else "Restore",
                        onClick = { onUpdateLibrary(LiveCreatorsModel.unhideUrl(library, url, currentTimeMillis())) },
                    )
                }
            }
        }
    }

    pendingRemoval?.let { channel ->
        val cancelFocus = remember { FocusRequester() }
        TvDialogWrapper(onDismissRequest = { pendingRemoval = null }) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier.widthIn(max = 520.dp)
                        .background(Color(0xFF111113), RoundedCornerShape(18.dp)).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    val name = statuses[channel.id]?.bestDisplayName ?: channel.name
                    Text(if (fr) "Supprimer « $name » ?" else "Remove “$name”?", color = Color.White, fontSize = 18.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvActionButton(
                            label = if (fr) "Annuler" else "Cancel",
                            modifier = Modifier.focusRequester(cancelFocus),
                            onClick = { pendingRemoval = null },
                        )
                        TvActionButton(
                            label = if (fr) "Supprimer" else "Remove",
                            onClick = {
                                pendingRemoval = null
                                onUpdateLibrary(LiveCreatorsModel.removeChannel(library, channel, currentTimeMillis()))
                            },
                        )
                    }
                }
            }
            dev.couchplay.shared.ui.components.TvModalFocusEffect(cancelFocus, channel.id)
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    FocusableSurface(
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        containerColor = Color(0xFF151517),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = CouchColors.TextSecondary, fontSize = 12.sp)
            }
            InsetSwitch(checked = checked, onCheckedChange = { onToggle() })
        }
    }
}

@Composable
private fun AddLiveChannelModal(
    metadataProvider: LiveCreatorsMetadataProvider,
    onAdd: (name: String, sources: Map<String, LiveSource>) -> Unit,
    onDismiss: () -> Unit,
) {
    val fr = LocalAppStrings.current.isFrench
    val accent = LocalAndromedaAccent.current
    val scope = rememberCoroutineScope()

    var input by remember { mutableStateOf("") }
    var selectedPlatform by remember { mutableStateOf("twitch") }
    var searching by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    TvDialogWrapper(onDismissRequest = onDismiss) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .widthIn(min = 440.dp, max = 560.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0E0E10))
                .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(18.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = if (fr) "Ajouter une chaîne LIVE" else "Add LIVE Channel",
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = if (fr) {
                    "Entrez un pseudo (ex. xqc, @NASASpaceflight) ou une URL Twitch, Kick ou YouTube."
                } else {
                    "Enter a username (e.g. xqc, @NASASpaceflight) or a Twitch, Kick, or YouTube URL."
                },
                color = CouchColors.TextSecondary,
                fontSize = 13.sp,
            )

            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    errorMsg = null
                },
                singleLine = true,
                placeholder = { Text("xqc / @NASASpaceflight / https://...", color = CouchColors.TextMuted) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = accent.primary,
                    unfocusedBorderColor = Color(0x33FFFFFF),
                    focusedContainerColor = Color(0xFF161618),
                    unfocusedContainerColor = Color(0xFF161618),
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiveCreatorsModel.PLATFORMS.forEach { platform ->
                    val chosen = selectedPlatform == platform
                    FocusableSurface(
                        onClick = { selectedPlatform = platform },
                        shape = RoundedCornerShape(10.dp),
                        containerColor = if (chosen) accent.primary else Color(0xFF1A1A1D),
                    ) {
                        Text(
                            text = LiveCreatorsModel.platformDisplayName(platform),
                            color = if (chosen) Color.Black else Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            errorMsg?.let { err ->
                Text(err, color = Color(0xFFFCA5A5), fontSize = 12.5.sp)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TvActionButton(
                    label = if (fr) "Ajouter" else "Add",
                    primary = true,
                    onClick = {
                        val parsed = LiveCreatorsModel.parseSource(input, expectedPlatform = null)
                            ?: LiveCreatorsModel.parseSource(input, expectedPlatform = selectedPlatform)
                        if (parsed == null) {
                            errorMsg = if (fr) "Chaîne ou URL invalide." else "Invalid channel name or URL."
                        } else {
                            onAdd("", mapOf(parsed.platform to parsed))
                        }
                    },
                )
                TvActionButton(
                    label = if (searching) (if (fr) "Recherche…" else "Searching…") else (if (fr) "Trouver Twitch + Kick" else "Find Twitch + Kick"),
                    onClick = {
                        if (searching || input.isBlank()) return@TvActionButton
                        scope.launch {
                            searching = true
                            errorMsg = null
                            try {
                                val found = metadataProvider.findCreatorChannels(input)
                                if (found.isEmpty()) {
                                    errorMsg = if (fr) "Aucune chaîne trouvée." else "No matching channels found."
                                } else {
                                    onAdd(
                                        found.first().name,
                                        found.associate { it.platform to it.source },
                                    )
                                }
                            } finally {
                                searching = false
                            }
                        }
                    },
                )
                TvActionButton(
                    label = if (fr) "Annuler" else "Cancel",
                    onClick = onDismiss,
                )
            }
        }
        }
    }
}

internal fun hasProviderWebViewSession(platform: String): Boolean {
    return runCatching {
        val cm = CookieManager.getInstance()
        when (platform) {
            "twitch" -> {
                val c = cm.getCookie("https://www.twitch.tv").orEmpty()
                c.contains("auth-token=") || c.contains("twilight-user=")
            }
            "youtube" -> {
                val yt = cm.getCookie("https://www.youtube.com").orEmpty()
                val g = cm.getCookie("https://accounts.google.com").orEmpty()
                val combined = "$yt; $g"
                combined.contains("SAPISID=") || combined.contains("__Secure-1PSID=") || combined.contains("SID=")
            }
            "kick" -> {
                val c = cm.getCookie("https://kick.com").orEmpty()
                c.contains("session_token=") || c.contains("remember_web_")
            }
            else -> false
        }
    }.getOrDefault(false)
}

private enum class SignInModalTab {
    PHONE_QR_WEBVIEW,
    OFFICIAL_DEVICE_QR,
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ProviderAccountSignInModal(
    platform: String,
    authStore: TvProviderAuthStore,
    deviceAuthClient: TvProviderDeviceAuthClient,
    onAccountChanged: () -> Unit,
    onImportChannels: (List<ImportedCreatorChannel>) -> Int,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val fr = LocalAppStrings.current.isFrench
    val accent = LocalAndromedaAccent.current
    val supportsOfficialDeviceQr = platform == "twitch" || platform == "youtube"
    val loginUrl = remember(platform) {
        when (platform) {
            "twitch" -> "https://www.twitch.tv/login"
            // Lightweight static Kick page (zero live streams/thumbnails) that opens Kick's real Log In modal ~5x faster on Chromecast HD.
            "kick" -> "https://kick.com/terms-of-service"
            else -> "https://accounts.google.com/ServiceLogin?service=youtube"
        }
    }

    var activeTab by remember(platform) { mutableStateOf(SignInModalTab.PHONE_QR_WEBVIEW) }
    var showQrSidebar by remember(platform) { mutableStateOf(true) }
    var signInWebView by remember { mutableStateOf<WebView?>(null) }
    var pageLoading by remember { mutableStateOf(true) }
    var webSignedIn by remember(platform) { mutableStateOf(hasProviderWebViewSession(platform)) }
    var showTypeBar by remember { mutableStateOf(false) }
    var typedValue by remember { mutableStateOf("") }
    var maskInput by remember { mutableStateOf(false) }
    var pointerMode by remember { mutableStateOf(true) }
    var webViewportSize by remember { mutableStateOf(IntSize(1920, 960)) }
    var pointerX by remember { mutableFloatStateOf(640f) }
    var pointerY by remember { mutableFloatStateOf(380f) }

    val typeFieldFocus = remember { FocusRequester() }
    val pointerLayerFocus = remember { FocusRequester() }
    val doneButtonFocus = remember { FocusRequester() }

    fun finishAndSave() {
        runCatching { CookieManager.getInstance().flush() }
        onAccountChanged()
        onDismiss()
    }

    // Start 100% local-Wi-Fi QR bridge whenever on the Phone QR WebView tab
    var localPhoneUrl by remember(platform) { mutableStateOf<String?>(null) }
    DisposableEffect(platform, activeTab) {
        if (activeTab != SignInModalTab.PHONE_QR_WEBVIEW) {
            localPhoneUrl = null
            onDispose {}
        } else {
            val bridge = LocalWifiSignInBridge(
                platform = platform,
                mode = LocalWifiSignInBridge.Mode.WEBVIEW_LOGIN,
                isFrench = fr,
                callbacks = object : LocalWifiSignInBridge.Callbacks {
                    override fun inspectWebViewState(): String {
                        val wv = signInWebView ?: return """{"ready":false,"inputs":[],"buttons":[],"signedIn":${hasProviderWebViewSession(platform)}}"""
                        val ref = AtomicReference<String?>(null)
                        val latch = CountDownLatch(1)
                        wv.post {
                            runCatching {
                                wv.evaluateJavascript(TV_SIGNIN_INSPECT_DOM_JS) { raw ->
                                    ref.set(raw)
                                    latch.countDown()
                                }
                            }.onFailure { latch.countDown() }
                        }
                        latch.await(2500L, TimeUnit.MILLISECONDS)
                        val raw = ref.get()
                        val unwrapped = runCatching {
                            if (raw == null || raw == "null") null
                            else JSONObject("""{"v":$raw}""").optString("v")
                        }.getOrNull()
                        val obj = runCatching {
                            if (unwrapped.isNullOrBlank()) JSONObject() else JSONObject(unwrapped)
                        }.getOrDefault(JSONObject())
                        val cookieOk = hasProviderWebViewSession(platform)
                        val domSignedIn = obj.optBoolean("signedIn", false)
                        val finalSignedIn = cookieOk || domSignedIn
                        obj.put("signedIn", finalSignedIn)
                        if (finalSignedIn && !webSignedIn) {
                            wv.post {
                                webSignedIn = true
                                runCatching { CookieManager.getInstance().flush() }
                                onAccountChanged()
                            }
                        }
                        return obj.toString()
                    }

                    override fun fillWebViewFields(fields: List<Pair<Int, String>>, fallbackText: String?, submit: Boolean) {
                        val wv = signInWebView ?: return
                        val fieldsJson = org.json.JSONArray().apply {
                            fields.forEach { (idx, value) ->
                                put(JSONObject().put("idx", idx).put("value", value))
                            }
                        }.toString()
                        val fbQuoted = JSONObject.quote(fallbackText ?: "")
                        val submitFlag = if (submit) "true" else "false"
                        wv.post {
                            wv.evaluateJavascript(
                                """
                                (() => {
                                  const entries = $fieldsJson;
                                  const fbText = $fbQuoted;
                                  const isVisible = el => { if (!el || el.disabled) return false; const r = el.getBoundingClientRect(); return r.width > 0 && r.height > 0; };
                                  const isText = el => el && (el.tagName === 'TEXTAREA' || (el.tagName === 'INPUT' && !['hidden','checkbox','radio','submit','button','image','reset'].includes((el.type||'text').toLowerCase())));
                                  const cachedInputs = Array.isArray(window.__andromedaQrInputs) ? window.__andromedaQrInputs : [];
                                  const visibleInputs = [...document.querySelectorAll('input, textarea')].filter(el => isText(el) && isVisible(el));
                                  const setVal = (target, val) => {
                                    target.scrollIntoView({block: 'center', inline: 'nearest'});
                                    target.focus();
                                    const proto = target.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
                                    const setter = Object.getOwnPropertyDescriptor(proto, 'value')?.set;
                                    if (setter) setter.call(target, val);
                                    else target.value = val;
                                    target.dispatchEvent(new Event('input', {bubbles: true}));
                                    target.dispatchEvent(new Event('change', {bubbles: true}));
                                    window.__andromedaLastInput = target;
                                  };
                                  let lastTarget = null;
                                  entries.forEach(item => {
                                    const cand = cachedInputs[item.idx];
                                    const el = (cand && cand.isConnected && isVisible(cand)) ? cand : visibleInputs[item.idx];
                                    if (el && item.value !== undefined) {
                                      setVal(el, item.value);
                                      lastTarget = el;
                                    }
                                  });
                                  if (!lastTarget && fbText) {
                                    const t = (isText(document.activeElement) && isVisible(document.activeElement))
                                      ? document.activeElement
                                      : (window.__andromedaLastInput && isVisible(window.__andromedaLastInput))
                                        ? window.__andromedaLastInput
                                        : visibleInputs[0];
                                    if (t) {
                                      setVal(t, fbText);
                                      lastTarget = t;
                                    }
                                  }
                                  if ($submitFlag) {
                                    const now = Date.now();
                                    if (now - (window.__andromedaLastSubmitAt || 0) >= 1200) {
                                      window.__andromedaLastSubmitAt = now;
                                      const form = lastTarget?.closest?.('form');
                                      const dialog = lastTarget?.closest?.('[role="dialog"], dialog') || document.querySelector('[role="dialog"], dialog');
                                      const confirmBtn = form?.querySelector('button[type="submit"]:not(:disabled), input[type="submit"]:not(:disabled)')
                                        || dialog?.querySelector('button[type="submit"]:not(:disabled), input[type="submit"]:not(:disabled)')
                                        || document.querySelector('#identifierNext button, #passwordNext button, button[data-a-target="passport-login-button"], button[type="submit"], input[type="submit"]')
                                        || [...(dialog || document).querySelectorAll('button, [role="button"]')].find(b =>
                                          isVisible(b) && b.getAttribute('data-testid') !== 'login' &&
                                          /^(next|suivant|log in|login|sign in|connexion|continue|continuer|verify|submit|confirm)$/i.test((b.innerText || b.textContent || '').trim())
                                        );
                                      if (confirmBtn && !confirmBtn.disabled) {
                                        confirmBtn.scrollIntoView({block:'center', inline:'nearest'});
                                        const r = confirmBtn.getBoundingClientRect();
                                        return JSON.stringify({
                                          tap: true,
                                          rx: (r.left + r.width / 2) / Math.max(window.innerWidth, 1),
                                          ry: (r.top + r.height / 2) / Math.max(window.innerHeight, 1),
                                        });
                                      } else if (lastTarget) {
                                        lastTarget.dispatchEvent(new KeyboardEvent('keydown', {key: 'Enter', code: 'Enter', keyCode: 13, bubbles: true}));
                                        lastTarget.dispatchEvent(new KeyboardEvent('keyup', {key: 'Enter', code: 'Enter', keyCode: 13, bubbles: true}));
                                      }
                                    }
                                  }
                                  return "";
                                })();
                                """.trimIndent(),
                            ) { rawRes ->
                                val unwrapped = runCatching {
                                    if (rawRes == null || rawRes == "null") null
                                    else JSONObject("""{"v":$rawRes}""").optString("v")
                                }.getOrNull()
                                val tapObj = runCatching {
                                    if (unwrapped.isNullOrBlank()) null else JSONObject(unwrapped)
                                }.getOrNull()
                                if (tapObj?.optBoolean("tap") == true) {
                                    // Dispatch a genuine trusted Android touch event (isTrusted = true in WebView)
                                    // instead of synthetic JS btn.click(), which Kick's login guard can reject.
                                    wv.postDelayed(
                                        {
                                            val w = wv.width.coerceAtLeast(1)
                                            val h = wv.height.coerceAtLeast(1)
                                            val px = (tapObj.optDouble("rx", 0.5) * w).toFloat().coerceIn(4f, (w - 4).toFloat())
                                            val py = (tapObj.optDouble("ry", 0.5) * h).toFloat().coerceIn(4f, (h - 4).toFloat())
                                            val nowTs = SystemClock.uptimeMillis()
                                            val down = MotionEvent.obtain(nowTs, nowTs, MotionEvent.ACTION_DOWN, px, py, 0)
                                            val up = MotionEvent.obtain(nowTs, nowTs + 45L, MotionEvent.ACTION_UP, px, py, 0)
                                            wv.dispatchTouchEvent(down)
                                            wv.dispatchTouchEvent(up)
                                            down.recycle()
                                            up.recycle()
                                        },
                                        220L,
                                    )
                                }
                            }
                        }
                    }

                    override fun clickWebViewButton(index: Int) {
                        val wv = signInWebView ?: return
                        wv.post {
                            if (index < 0) {
                                wv.evaluateJavascript(TV_SIGNIN_CONFIRM_JS, null)
                            } else {
                                wv.evaluateJavascript(
                                    """
                                    (() => {
                                      const btns = Array.isArray(window.__andromedaQrButtons) ? window.__andromedaQrButtons : [];
                                      const target = btns[$index];
                                      if (target && target.isConnected) {
                                        target.scrollIntoView({block:'center'});
                                        target.click();
                                      }
                                    })();
                                    """.trimIndent(),
                                    null,
                                )
                            }
                        }
                    }

                    override fun scrollWebView(deltaPx: Int) {
                        signInWebView?.post { signInWebView?.scrollBy(0, deltaPx) }
                    }

                    override fun reloadWebView() {
                        signInWebView?.post { signInWebView?.reload() }
                    }

                    override fun requestCloseOnTv() {
                        signInWebView?.post { finishAndSave() }
                    }
                },
            )
            localPhoneUrl = bridge.start()
            onDispose {
                bridge.close()
                localPhoneUrl = null
            }
        }
    }

    // Periodically check cookies while modal is open so the TV green banner appears automatically
    LaunchedEffect(platform, activeTab) {
        if (activeTab == SignInModalTab.PHONE_QR_WEBVIEW) {
            while (true) {
                delay(2000L)
                val nowSigned = hasProviderWebViewSession(platform)
                if (nowSigned && !webSignedIn) {
                    webSignedIn = true
                    runCatching { CookieManager.getInstance().flush() }
                    onAccountChanged()
                }
            }
        }
    }

    LaunchedEffect(showTypeBar, showQrSidebar, activeTab) {
        if (showTypeBar) {
            delay(60L)
            runCatching { typeFieldFocus.requestFocus() }
        } else if (activeTab == SignInModalTab.PHONE_QR_WEBVIEW && !showQrSidebar && pointerMode) {
            delay(60L)
            runCatching { pointerLayerFocus.requestFocus() }
        } else {
            delay(80L)
            runCatching { doneButtonFocus.requestFocus() }
        }
    }

    LaunchedEffect(webViewportSize) {
        if (webViewportSize.width > 0 && webViewportSize.height > 0) {
            pointerX = pointerX.coerceIn(12f, (webViewportSize.width - 12).toFloat())
            pointerY = pointerY.coerceIn(12f, (webViewportSize.height - 12).toFloat())
        }
    }

    fun openNativeTypeBar(forceMask: Boolean? = null) {
        if (forceMask != null) {
            maskInput = forceMask
            showTypeBar = true
            return
        }
        val wv = signInWebView
        if (wv != null) {
            wv.evaluateJavascript(
                """
                (() => {
                  const isVisible = el => { if (!el || el.disabled) return false; const r = el.getBoundingClientRect(); return r.width > 0 && r.height > 0; };
                  const isText = el => el && (el.tagName === 'TEXTAREA' || (el.tagName === 'INPUT' && !['hidden','checkbox','radio','submit','button','image','reset'].includes((el.type||'text').toLowerCase())));
                  const t = (isText(document.activeElement) && isVisible(document.activeElement))
                    ? document.activeElement
                    : (window.__andromedaLastInput && isVisible(window.__andromedaLastInput))
                      ? window.__andromedaLastInput
                      : [...document.querySelectorAll('input, textarea')].find(el => isText(el) && isVisible(el));
                  return t && (t.type || '').toLowerCase() === 'password' ? 'password' : 'text';
                })();
                """.trimIndent(),
            ) { res ->
                maskInput = res?.contains("password") == true
            }
        }
        showTypeBar = true
    }

    fun sendTypedTextToWebView(textToSend: String, alsoSubmit: Boolean = false) {
        val wv = signInWebView ?: return
        val quoted = JSONObject.quote(textToSend)
        val submitFlag = if (alsoSubmit) "true" else "false"
        wv.evaluateJavascript(
            """
            (() => {
              const val = $quoted;
              const isVisible = el => { if (!el || el.disabled) return false; const r = el.getBoundingClientRect(); return r.width > 0 && r.height > 0; };
              const isText = el => el && (el.tagName === 'TEXTAREA' || (el.tagName === 'INPUT' && !['hidden','checkbox','radio','submit','button','image','reset'].includes((el.type||'text').toLowerCase())));
              let target = isText(document.activeElement) && isVisible(document.activeElement) ? document.activeElement : null;
              if (!target && window.__andromedaLastInput && isVisible(window.__andromedaLastInput)) {
                target = window.__andromedaLastInput;
              }
              if (!target) {
                target = [...document.querySelectorAll('input, textarea')].find(el => isText(el) && isVisible(el));
              }
              if (!target) return;
              target.scrollIntoView({block: 'center', inline: 'nearest'});
              target.focus();
              const proto = target.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
              const setter = Object.getOwnPropertyDescriptor(proto, 'value')?.set;
              if (setter) setter.call(target, val);
              else target.value = val;
              target.dispatchEvent(new Event('input', {bubbles: true}));
              target.dispatchEvent(new Event('change', {bubbles: true}));
              if ($submitFlag) {
                setTimeout(() => {
                  const confirmBtn = document.querySelector('#identifierNext button, #passwordNext button, button[data-a-target="passport-login-button"], button[type="submit"], input[type="submit"]')
                    || [...document.querySelectorAll('button, [role="button"]')].find(b => isVisible(b) && /^(next|suivant|log in|login|sign in|connexion|continue|continuer|verify|submit)$/i.test((b.innerText || b.textContent || '').trim()));
                  if (confirmBtn) confirmBtn.click();
                  else {
                    target.dispatchEvent(new KeyboardEvent('keydown', {key: 'Enter', code: 'Enter', keyCode: 13, bubbles: true}));
                    target.dispatchEvent(new KeyboardEvent('keyup', {key: 'Enter', code: 'Enter', keyCode: 13, bubbles: true}));
                  }
                }, 150);
              }
            })();
            """.trimIndent(),
            null,
        )
        typedValue = ""
        showTypeBar = false
    }

    fun clickAtPointer() {
        val wv = signInWebView ?: return
        val px = pointerX
        val py = pointerY
        val wvW = wv.width.coerceAtLeast(1)
        val wvH = wv.height.coerceAtLeast(1)
        wv.evaluateJavascript(
            """
            (() => {
              const cx = ($px / $wvW) * window.innerWidth;
              const cy = ($py / $wvH) * window.innerHeight;
              let el = document.elementFromPoint(cx, cy);
              if (!el) return 'none';
              const findInput = node => {
                if (!node) return null;
                const tag = (node.tagName || '').toUpperCase();
                if (tag === 'TEXTAREA') return node;
                if (tag === 'INPUT' && !['hidden','checkbox','radio','submit','button','image','reset'].includes((node.type||'text').toLowerCase())) return node;
                if (node.isContentEditable) return node;
                if (node.querySelector) {
                  const inner = node.querySelector('input:not([type="hidden"]):not([type="checkbox"]):not([type="radio"]):not([type="submit"]):not([type="button"]), textarea');
                  if (inner) return inner;
                }
                return null;
              };
              let inp = findInput(el) || findInput(el.parentElement) || findInput(el.parentElement?.parentElement);
              if (inp) {
                window.__andromedaLastInput = inp;
                inp.focus();
                return (inp.type || '').toLowerCase() === 'password' ? 'password' : 'text';
              }
              return 'click';
            })();
            """.trimIndent(),
        ) { res ->
            val cleaned = res?.trim('"').orEmpty()
            if (cleaned == "text" || cleaned == "password") {
                openNativeTypeBar(forceMask = cleaned == "password")
            } else {
                val now = SystemClock.uptimeMillis()
                val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, px, py, 0)
                val up = MotionEvent.obtain(now, now + 45L, MotionEvent.ACTION_UP, px, py, 0)
                wv.dispatchTouchEvent(down)
                wv.dispatchTouchEvent(up)
                down.recycle()
                up.recycle()
            }
        }
    }

    // Hosted in its own full-screen Android Dialog window outside CouchPlayApp's focus trap
    Dialog(
        onDismissRequest = {
            val wv = signInWebView
            if (showTypeBar) {
                showTypeBar = false
            } else if (activeTab == SignInModalTab.PHONE_QR_WEBVIEW && !showQrSidebar && wv != null && wv.canGoBack()) {
                wv.goBack()
            } else {
                finishAndSave()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val dialogView = LocalView.current
        DisposableEffect(dialogView) {
            val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
            dialogWindow?.apply {
                clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
                @Suppress("DEPRECATION")
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            }
            onDispose {
                runCatching { CookieManager.getInstance().flush() }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            // Pure OLED Black Top Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A0A0C))
                    .border(1.dp, Color(0xFF1D1D20))
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown &&
                            activeTab == SignInModalTab.PHONE_QR_WEBVIEW && !showQrSidebar && !showTypeBar
                        ) {
                            if (pointerMode) runCatching { pointerLayerFocus.requestFocus() }
                            else signInWebView?.requestFocus()
                            true
                        } else {
                            false
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TvIconCircleButton(
                        icon = AndromedaIcons.BackArrow,
                        contentDescription = if (fr) "Fermer" else "Close",
                        sizeDp = 34,
                        onClick = { finishAndSave() },
                    )
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "${LiveCreatorsModel.platformDisplayName(platform)} — ${if (fr) "Connexion QR" else "QR Sign-In"}",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            if (pageLoading && activeTab == SignInModalTab.PHONE_QR_WEBVIEW) {
                                CircularProgressIndicator(
                                    color = accent.primary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        Text(
                            text = if (activeTab == SignInModalTab.OFFICIAL_DEVICE_QR) {
                                if (platform == "twitch") {
                                    if (fr) "Activation officielle twitch.tv/activate (suivis + chat)" else "Official twitch.tv/activate QR (Following import + chat)"
                                } else {
                                    if (fr) "Activation officielle google.com/device (abonnements YouTube)" else "Official google.com/device QR (YouTube subscriptions)"
                                }
                            } else {
                                if (fr) "Scannez le QR avec votre téléphone (même Wi-Fi) pour remplir et valider." else "Scan the QR on your phone (same Wi-Fi) to sign in & press Enter."
                            },
                            color = CouchColors.TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (supportsOfficialDeviceQr) {
                        FocusableSurface(
                            onClick = { activeTab = SignInModalTab.PHONE_QR_WEBVIEW },
                            shape = RoundedCornerShape(10.dp),
                            containerColor = if (activeTab == SignInModalTab.PHONE_QR_WEBVIEW) accent.primary else Color(0xFF1A1A1D),
                            focusedContainerColor = accent.primary,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                Text(
                                    text = if (fr) "QR Lecteur" else "Player QR",
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        FocusableSurface(
                            onClick = { activeTab = SignInModalTab.OFFICIAL_DEVICE_QR },
                            shape = RoundedCornerShape(10.dp),
                            containerColor = if (activeTab == SignInModalTab.OFFICIAL_DEVICE_QR) accent.primary else Color(0xFF1A1A1D),
                            focusedContainerColor = accent.primary,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                Text(
                                    text = if (platform == "twitch") "twitch.tv/activate" else "google.com/device",
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    if (activeTab == SignInModalTab.PHONE_QR_WEBVIEW) {
                        FocusableSurface(
                            onClick = { showQrSidebar = !showQrSidebar },
                            shape = RoundedCornerShape(10.dp),
                            containerColor = if (showQrSidebar) Color(0xFF222226) else Color(0xFF1A1A1D),
                            focusedContainerColor = accent.primary,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = if (showQrSidebar) Icons.Rounded.Mouse else Icons.Rounded.QrCode2,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = if (showQrSidebar) (if (fr) "Pointeur TV" else "TV Pointer") else "QR",
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        if (!showQrSidebar) {
                            FocusableSurface(
                                onClick = { openNativeTypeBar() },
                                shape = RoundedCornerShape(10.dp),
                                containerColor = if (showTypeBar) accent.primary else Color(0xFF1A1A1D),
                                focusedContainerColor = accent.primary,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(Icons.Rounded.Keyboard, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Text(if (fr) "Saisir" else "Type", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    TvActionButton(
                        label = if (fr) "Terminé" else "Done",
                        primary = true,
                        onClick = { finishAndSave() },
                        modifier = Modifier.focusRequester(doneButtonFocus),
                    )
                }
            }

            // Native Compose text-entry bar (when using TV Pointer fallback)
            if (activeTab == SignInModalTab.PHONE_QR_WEBVIEW && showTypeBar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF111113))
                        .border(1.dp, Color(0x28FFFFFF))
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = typedValue,
                        onValueChange = { typedValue = it },
                        singleLine = true,
                        visualTransformation = if (maskInput) PasswordVisualTransformation() else VisualTransformation.None,
                        placeholder = {
                            Text(
                                text = if (maskInput) {
                                    if (fr) "Mot de passe…" else "Enter password…"
                                } else {
                                    if (fr) "E-mail, pseudo ou code…" else "Enter email, username, or code…"
                                },
                                color = CouchColors.TextMuted,
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = accent.primary,
                            unfocusedBorderColor = Color(0x38FFFFFF),
                            focusedContainerColor = Color(0xFF09090B),
                            unfocusedContainerColor = Color(0xFF09090B),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(typeFieldFocus),
                    )
                    FocusableSurface(
                        onClick = { maskInput = !maskInput },
                        shape = RoundedCornerShape(10.dp),
                        containerColor = Color(0xFF1E1E22),
                        focusedContainerColor = accent.primary,
                    ) {
                        Icon(
                            imageVector = if (maskInput) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (fr) "Masquer" else "Mask",
                            tint = Color.White,
                            modifier = Modifier.padding(12.dp).size(18.dp),
                        )
                    }
                    TvActionButton(
                        label = if (fr) "Remplir" else "Fill",
                        onClick = { sendTypedTextToWebView(typedValue, alsoSubmit = false) },
                    )
                    TvActionButton(
                        label = if (fr) "Remplir & Confirmer" else "Fill & Confirm",
                        primary = true,
                        onClick = { sendTypedTextToWebView(typedValue, alsoSubmit = true) },
                    )
                    TvActionButton(
                        label = if (fr) "Annuler" else "Cancel",
                        onClick = { showTypeBar = false },
                    )
                }
            }

            if (activeTab == SignInModalTab.OFFICIAL_DEVICE_QR && supportsOfficialDeviceQr) {
                ProviderDeviceQrPane(
                    platform = platform,
                    authStore = authStore,
                    deviceAuthClient = deviceAuthClient,
                    onAccountChanged = onAccountChanged,
                    onImportChannels = onImportChannels,
                    onDone = { finishAndSave() },
                )
            } else {
                // QR-First Split Layout: Crisp Scannable QR Code on Left + Live Provider WebView on Right
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.Black),
                ) {
                    if (showQrSidebar) {
                        Column(
                            modifier = Modifier
                                .width(340.dp)
                                .fillMaxHeight()
                                .background(Color(0xFF08080A))
                                .border(1.dp, Color(0xFF1C1C20))
                                .padding(horizontal = 24.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (webSignedIn) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0x2822C55E))
                                        .border(1.dp, Color(0x6622C55E), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(16.dp))
                                    Text(
                                        text = if (fr) "Connecté sur ce TV !" else "Signed in on this TV!",
                                        color = Color(0xFFBBF7D0),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                            }

                            val url = localPhoneUrl
                            if (url != null) {
                                QrCodeBox(
                                    content = url,
                                    size = 204.dp,
                                    cornerRadius = 16.dp,
                                )
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    text = if (fr) "Scannez avec votre téléphone" else "Scan with your phone",
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = if (fr) {
                                        "1. Scannez ce code QR sur le même Wi-Fi.\n2. Remplissez avec votre téléphone / Face ID.\n3. Appuyez sur Entrée — votre TV se connecte."
                                    } else {
                                        "1. Scan this QR on the same Wi-Fi.\n2. Type or autofill on your phone.\n3. Tap Fill & Press Enter — done!"
                                    },
                                    color = CouchColors.TextSecondary,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = if (fr) "100 % Wi-Fi local · Rien n'est envoyé dans le cloud" else "100% local Wi-Fi · Never leaves your home network",
                                    color = CouchColors.TextMuted,
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center,
                                )
                            } else {
                                CircularProgressIndicator(color = accent.primary, strokeWidth = 2.5.dp)
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = if (fr) "Préparation du code QR Wi-Fi…" else "Preparing Wi-Fi QR code…",
                                    color = CouchColors.TextSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }

                    // Live Provider WebView + Optional TV Pointer Overlay
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(Color.Black)
                            .onSizeChanged { sz ->
                                if (sz.width > 0 && sz.height > 0) webViewportSize = sz
                            },
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    setBackgroundColor(AndroidColor.parseColor("#0A0A0C"))
                                    isFocusable = !pointerMode
                                    isFocusableInTouchMode = true
                                    isClickable = true
                                    CookieManager.getInstance().setAcceptCookie(true)
                                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                                    val defaultUa = runCatching { WebSettings.getDefaultUserAgent(ctx) }.getOrDefault("")
                                    val chromeVer = Regex("""Chrome/[\d.]+""").find(defaultUa)?.value ?: "Chrome/145.0.0.0"
                                    val ua = if (platform == "youtube" || platform == "kick") {
                                        // Keep native Android Chrome UA (without "; wv") so Sec-CH-UA-Platform and navigator.platform match cleanly
                                        // (prevents Google WebView blocks and Kick anti-abuse "too many attempts" false positives).
                                        defaultUa.replace("; wv)", ")").replace("; wv;", ";").ifBlank {
                                            "Mozilla/5.0 (Linux; Android 14; Chromecast HD) AppleWebKit/537.36 (KHTML, like Gecko) $chromeVer Mobile Safari/537.36"
                                        }
                                    } else {
                                        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) $chromeVer Safari/537.36"
                                    }
                                    settings.apply {
                                        javaScriptEnabled = true
                                        domStorageEnabled = true
                                        @Suppress("DEPRECATION")
                                        databaseEnabled = true
                                        javaScriptCanOpenWindowsAutomatically = true
                                        useWideViewPort = true
                                        loadWithOverviewMode = true
                                        setSupportMultipleWindows(false)
                                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                        mediaPlaybackRequiresUserGesture = true
                                        userAgentString = ua
                                        // Prevent Android WebView from sending `X-Requested-With: dev.andromeda.tv`,
                                        // which causes Kick's login guard to reject requests with "too many attempts".
                                        runCatching {
                                            if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                                                WebSettingsCompat.setRequestedWithHeaderOriginAllowList(this, emptySet())
                                            }
                                        }
                                    }
                                    addJavascriptInterface(
                                        object {
                                            @JavascriptInterface
                                            fun openKeyboard(isPassword: Boolean) {
                                                post {
                                                    if (!showQrSidebar) openNativeTypeBar(forceMask = isPassword)
                                                }
                                            }
                                        },
                                        "AndromedaSignIn",
                                    )
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onConsoleMessage(cm: ConsoleMessage?): Boolean {
                                            if (cm != null && cm.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                                                Log.w("AndromedaSignIn", "[$platform] JS err: ${cm.message()} (${cm.sourceId()}:${cm.lineNumber()})")
                                            }
                                            return super.onConsoleMessage(cm)
                                        }
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldInterceptRequest(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                        ): WebResourceResponse? {
                                            val reqUrl = request?.url?.toString()?.lowercase().orEmpty()
                                            if (platform == "kick" || platform == "twitch") {
                                                val isVideoStream = reqUrl.contains(".m3u8") ||
                                                    reqUrl.contains(".ts?") || reqUrl.endsWith(".ts") ||
                                                    reqUrl.contains(".m4s") || reqUrl.contains(".mp4") ||
                                                    reqUrl.contains("live-video.net") ||
                                                    reqUrl.contains("playback.") ||
                                                    reqUrl.contains("usher.ttvnw.net") ||
                                                    reqUrl.contains("video-weaver") ||
                                                    reqUrl.contains("video-edge") ||
                                                    reqUrl.contains("ivschannel")
                                                if (isVideoStream) {
                                                    return WebResourceResponse(
                                                        "text/plain",
                                                        "utf-8",
                                                        java.io.ByteArrayInputStream(ByteArray(0)),
                                                    )
                                                }
                                            }
                                            return super.shouldInterceptRequest(view, request)
                                        }

                                        override fun onPageCommitVisible(view: WebView?, url: String?) {
                                            super.onPageCommitVisible(view, url)
                                            view?.evaluateJavascript(TV_SIGNIN_HELPER_JS, null)
                                            if (platform == "kick") view?.evaluateJavascript(TV_SIGNIN_KICK_AUTOLOGIN_JS, null)
                                            if (platform == "twitch") view?.evaluateJavascript(TV_SIGNIN_TWITCH_RESCUE_JS, null)
                                        }

                                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                            val scheme = request?.url?.scheme?.lowercase()
                                            return scheme != "https" && scheme != "http"
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            pageLoading = false
                                            view?.evaluateJavascript(TV_SIGNIN_HELPER_JS, null)
                                            if (platform == "kick") view?.evaluateJavascript(TV_SIGNIN_KICK_AUTOLOGIN_JS, null)
                                            if (platform == "twitch") view?.evaluateJavascript(TV_SIGNIN_TWITCH_RESCUE_JS, null)
                                            if (hasProviderWebViewSession(platform)) {
                                                webSignedIn = true
                                                runCatching { CookieManager.getInstance().flush() }
                                                onAccountChanged()
                                            }
                                        }
                                    }
                                    loadUrl(loginUrl)
                                    signInWebView = this
                                }
                            },
                            update = { wv ->
                                wv.isFocusable = !pointerMode && !showQrSidebar
                            },
                            onRelease = { wv ->
                                runCatching { CookieManager.getInstance().flush() }
                                wv.removeJavascriptInterface("AndromedaSignIn")
                                wv.webChromeClient = null
                                wv.webViewClient = WebViewClient()
                                wv.stopLoading()
                                wv.loadUrl("about:blank")
                                wv.clearHistory()
                                wv.onPause()
                                wv.removeAllViews()
                                wv.destroy()
                                if (signInWebView === wv) signInWebView = null
                            },
                            modifier = Modifier.fillMaxSize(),
                        )

                        // Virtual TV Mouse Pointer Overlay (active when user switches to TV Pointer mode)
                        if (!showQrSidebar && pointerMode && !showTypeBar) {
                            val stepPx = with(density) { 44.dp.toPx() }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .focusRequester(pointerLayerFocus)
                                    .focusable()
                                    .onPreviewKeyEvent { ev ->
                                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                        val maxW = (webViewportSize.width - 14).coerceAtLeast(100).toFloat()
                                        val maxH = (webViewportSize.height - 14).coerceAtLeast(100).toFloat()
                                        when (ev.key) {
                                            Key.DirectionLeft -> {
                                                pointerX = (pointerX - stepPx).coerceAtLeast(8f)
                                                true
                                            }
                                            Key.DirectionRight -> {
                                                pointerX = (pointerX + stepPx).coerceAtMost(maxW)
                                                true
                                            }
                                            Key.DirectionUp -> {
                                                if (pointerY <= 20f) {
                                                    runCatching { doneButtonFocus.requestFocus() }
                                                } else {
                                                    pointerY = (pointerY - stepPx).coerceAtLeast(8f)
                                                }
                                                true
                                            }
                                            Key.DirectionDown -> {
                                                if (pointerY >= maxH - 24f) {
                                                    signInWebView?.scrollBy(0, stepPx.toInt() * 3)
                                                } else {
                                                    pointerY = (pointerY + stepPx).coerceAtMost(maxH)
                                                }
                                                true
                                            }
                                            Key.DirectionCenter, Key.Enter -> {
                                                clickAtPointer()
                                                true
                                            }
                                            else -> false
                                        }
                                    },
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .offset { IntOffset(pointerX.toInt(), pointerY.toInt()) }
                                        .size(28.dp),
                                ) {
                                    val w = size.width
                                    val h = size.height
                                    val arrow = Path().apply {
                                        moveTo(0f, 0f)
                                        lineTo(0f, h * 0.86f)
                                        lineTo(w * 0.28f, h * 0.64f)
                                        lineTo(w * 0.48f, h)
                                        lineTo(w * 0.62f, h * 0.92f)
                                        lineTo(w * 0.42f, h * 0.56f)
                                        lineTo(w * 0.78f, h * 0.54f)
                                        close()
                                    }
                                    drawPath(path = arrow, color = Color.White)
                                    drawPath(path = arrow, color = Color.Black, style = Stroke(width = 3.2f))
                                    drawCircle(
                                        color = accent.primary,
                                        radius = 4.2f,
                                        center = androidx.compose.ui.geometry.Offset(2f, 2f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderDeviceQrPane(
    platform: String,
    authStore: TvProviderAuthStore,
    deviceAuthClient: TvProviderDeviceAuthClient,
    onAccountChanged: () -> Unit,
    onImportChannels: (List<ImportedCreatorChannel>) -> Int,
    onDone: () -> Unit,
) {
    val fr = LocalAppStrings.current.isFrench
    val accent = LocalAndromedaAccent.current
    val scope = rememberCoroutineScope()

    var configNonce by remember(platform) { mutableStateOf(0) }
    var loading by remember(platform) { mutableStateOf(false) }
    var challenge by remember(platform) { mutableStateOf<DeviceAuthChallenge?>(null) }
    var needsSetup by remember(platform) { mutableStateOf(false) }
    var errorMsg by remember(platform) { mutableStateOf<String?>(null) }
    var connectedName by remember(platform) {
        mutableStateOf(
            if (platform == "twitch") authStore.getTwitchSummary()?.displayName
            else authStore.getGoogleSummary()?.displayName,
        )
    }
    var importing by remember { mutableStateOf(false) }
    var importResultMsg by remember { mutableStateOf<String?>(null) }

    // Request official device code from Twitch (twitch.tv/activate) or Google (google.com/device)
    LaunchedEffect(platform, configNonce) {
        if (connectedName != null) return@LaunchedEffect
        loading = true
        errorMsg = null
        needsSetup = false
        challenge = null
        val res = if (platform == "twitch") {
            deviceAuthClient.startTwitchDeviceAuth()
        } else {
            deviceAuthClient.startGoogleDeviceAuth()
        }
        loading = false
        res.onSuccess { ch ->
            challenge = ch
        }.onFailure { err ->
            if (err.message == "missing_client_id") {
                needsSetup = true
            } else {
                errorMsg = err.message ?: "Failed to start device sign-in"
            }
        }
    }

    // Background polling loop while user approves on twitch.tv/activate or google.com/device
    LaunchedEffect(challenge) {
        val active = challenge ?: return@LaunchedEffect
        var waitSec = active.intervalSec
        while (true) {
            delay(waitSec * 1000L)
            val poll = if (platform == "twitch") {
                deviceAuthClient.pollTwitchDeviceAuth(active)
            } else {
                deviceAuthClient.pollGoogleDeviceAuth(active)
            }
            when (poll) {
                is DevicePollResult.Pending -> waitSec = poll.nextIntervalSec.coerceAtLeast(5)
                is DevicePollResult.Approved -> {
                    connectedName = poll.displayName
                    challenge = null
                    onAccountChanged()
                    break
                }
                is DevicePollResult.Failed -> {
                    errorMsg = when (poll.reason) {
                        "expired" -> if (fr) "Code expiré. Générez un nouveau code QR." else "Code expired. Request a new QR code."
                        "denied" -> if (fr) "Autorisation annulée." else "Authorization cancelled."
                        else -> poll.reason
                    }
                    challenge = null
                    break
                }
            }
        }
    }

    // 1-Time Local Wi-Fi Setup QR when Client ID hasn't been configured yet
    var setupPhoneUrl by remember(platform, needsSetup) { mutableStateOf<String?>(null) }
    DisposableEffect(platform, needsSetup) {
        if (!needsSetup) {
            setupPhoneUrl = null
            onDispose {}
        } else {
            val bridge = LocalWifiSignInBridge(
                platform = platform,
                mode = LocalWifiSignInBridge.Mode.OAUTH_SETUP,
                isFrench = fr,
                callbacks = object : LocalWifiSignInBridge.Callbacks {
                    override fun saveOAuthSetup(clientId: String, clientSecret: String): Boolean {
                        if (platform == "twitch") {
                            if (!Regex("^[a-zA-Z0-9]{20,64}$").matches(clientId)) return false
                            authStore.setTwitchClientId(clientId)
                        } else {
                            if (clientId.length < 10 || clientSecret.length < 6) return false
                            authStore.setGoogleCredentials(clientId, clientSecret)
                        }
                        scope.launch(Dispatchers.Main) {
                            needsSetup = false
                            configNonce++
                        }
                        return true
                    }
                },
            )
            setupPhoneUrl = bridge.start()
            onDispose {
                bridge.close()
                setupPhoneUrl = null
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            connectedName != null -> {
                Column(
                    modifier = Modifier
                        .widthIn(max = 580.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF0E0E10))
                        .border(1.dp, Color(0x3322C55E), RoundedCornerShape(22.dp))
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF22C55E), modifier = Modifier.size(48.dp))
                    Text(
                        text = if (fr) "Connecté en tant que $connectedName" else "Connected as $connectedName",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = if (platform == "twitch") {
                            if (fr) "Vous pouvez importer toutes vos chaînes suivies Twitch et utiliser votre compte dans le chat." else "You can now import all your followed Twitch channels and use your account in live chat."
                        } else {
                            if (fr) "Vous pouvez importer tous vos abonnements YouTube en un clic." else "You can now import all your YouTube channel subscriptions in one click."
                        },
                        color = CouchColors.TextSecondary,
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center,
                    )
                    importResultMsg?.let { msg ->
                        Text(msg, color = Color(0xFF86EFAC), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvActionButton(
                            label = if (importing) {
                                if (fr) "Importation…" else "Importing…"
                            } else if (platform == "twitch") {
                                if (fr) "Importer mes suivis Twitch" else "Import Twitch Following"
                            } else {
                                if (fr) "Importer abonnements YouTube" else "Import YouTube Subscriptions"
                            },
                            primary = true,
                            onClick = {
                                if (importing) return@TvActionButton
                                scope.launch {
                                    importing = true
                                    importResultMsg = null
                                    val res = if (platform == "twitch") {
                                        deviceAuthClient.importTwitchFollowing()
                                    } else {
                                        deviceAuthClient.importYouTubeSubscriptions()
                                    }
                                    res.onSuccess { list ->
                                        val count = onImportChannels(list)
                                        importResultMsg = if (fr) "$count chaînes importées !" else "Imported $count channels!"
                                    }.onFailure { err ->
                                        importResultMsg = err.message ?: "Import failed"
                                    }
                                    importing = false
                                }
                            },
                        )
                        TvActionButton(
                            label = if (fr) "Terminé" else "Done",
                            onClick = onDone,
                        )
                    }
                }
            }

            needsSetup -> {
                Row(
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF0E0E10))
                        .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(22.dp))
                        .padding(32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    val url = setupPhoneUrl
                    if (url != null) {
                        QrCodeBox(content = url, size = 216.dp, cornerRadius = 16.dp)
                    } else {
                        CircularProgressIndicator(color = accent.primary)
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = if (platform == "twitch") {
                                if (fr) "Configuration unique · twitch.tv/activate" else "One-Time Setup · twitch.tv/activate"
                            } else {
                                if (fr) "Configuration unique · google.com/device" else "One-Time Setup · google.com/device"
                            },
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (platform == "twitch") {
                                if (fr) {
                                    "Scannez ce QR avec votre téléphone (même Wi-Fi) pour entrer votre Client ID Twitch (gratuit sur dev.twitch.tv/console). Une fois enregistré, Andromeda affichera directement le QR officiel twitch.tv/activate."
                                } else {
                                    "Scan this QR on your phone (same Wi-Fi) to paste a free Twitch Public Client ID (dev.twitch.tv/console). Once saved, Andromeda immediately opens the official twitch.tv/activate QR code."
                                }
                            } else {
                                if (fr) {
                                    "Scannez ce QR avec votre téléphone (même Wi-Fi) pour entrer votre Client ID / Secret Google TV. Une fois enregistré, Andromeda affichera directement le QR officiel google.com/device."
                                } else {
                                    "Scan this QR on your phone (same Wi-Fi) to paste a Google TV OAuth Client ID & Secret. Once saved, Andromeda immediately opens the official google.com/device QR code."
                                }
                            },
                            color = CouchColors.TextSecondary,
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                        )
                        Text(
                            text = if (fr) "Astuce : l'onglet « QR Lecteur » à gauche fonctionne déjà sans aucune clé API." else "Tip: The 'Player QR' tab already works right now with zero API keys.",
                            color = accent.primary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            loading -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CircularProgressIndicator(color = accent.primary, strokeWidth = 3.dp)
                    Text(
                        text = if (fr) "Génération du code QR officiel…" else "Requesting official QR activation code…",
                        color = CouchColors.TextSecondary,
                        fontSize = 15.sp,
                    )
                }
            }

            challenge != null -> {
                val active = challenge!!
                Row(
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF0E0E10))
                        .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(24.dp))
                        .padding(34.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(34.dp),
                ) {
                    QrCodeBox(
                        content = active.qrUrl,
                        size = 236.dp,
                        cornerRadius = 18.dp,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = if (platform == "twitch") {
                                if (fr) "Scannez pour activer sur Twitch" else "Scan to Sign In on Twitch"
                            } else {
                                if (fr) "Scannez pour activer sur Google" else "Scan to Sign In on Google"
                            },
                            color = Color.White,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (fr) {
                                "Scannez le code QR avec votre téléphone, ou ouvrez ${active.displayUrl} et entrez ce code :"
                            } else {
                                "Scan the QR code with your phone camera, or visit ${active.displayUrl} and enter this code:"
                            },
                            color = CouchColors.TextSecondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF17171B))
                                .border(1.dp, accent.primary.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 24.dp, vertical = 14.dp),
                        ) {
                            Text(
                                text = active.userCode,
                                color = Color.White,
                                fontSize = 32.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 4.sp,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(color = accent.primary, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            Text(
                                text = if (fr) "En attente d'autorisation sur votre téléphone…" else "Waiting for approval on your phone…",
                                color = CouchColors.TextSecondary,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }

            else -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = errorMsg ?: (if (fr) "Impossible de démarrer la connexion QR." else "Could not start QR device sign-in."),
                        color = Color(0xFFFCA5A5),
                        fontSize = 15.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvActionButton(
                            label = if (fr) "Réessayer" else "Try Again",
                            primary = true,
                            onClick = { configNonce++ },
                        )
                        TvActionButton(
                            label = if (fr) "Reconfigurer Client ID" else "Reconfigure Client ID",
                            onClick = {
                                errorMsg = null
                                needsSetup = true
                            },
                        )
                    }
                }
            }
        }
    }
}

private val TV_SIGNIN_INSPECT_DOM_JS = """
    (() => {
      const isVisible = el => {
        if (!el || el.disabled) return false;
        const r = el.getBoundingClientRect();
        if (r.width <= 0 || r.height <= 0) return false;
        const cs = getComputedStyle(el);
        return cs.visibility !== 'hidden' && cs.display !== 'none' && parseFloat(cs.opacity || '1') > 0.05;
      };
      const isText = el => el && (
        el.tagName === 'TEXTAREA' ||
        (el.tagName === 'INPUT' && !['hidden','checkbox','radio','submit','button','image','reset'].includes((el.type || 'text').toLowerCase()))
      );
      const labelFor = el => {
        const aria = el.getAttribute('aria-label');
        if (aria && aria.trim()) return aria.trim();
        if (el.id) {
          const lbl = document.querySelector('label[for="' + CSS.escape(el.id) + '"]');
          if (lbl && lbl.innerText.trim()) return lbl.innerText.trim();
        }
        const wrap = el.closest('label');
        if (wrap && wrap.innerText.trim()) return wrap.innerText.trim();
        if (el.placeholder && el.placeholder.trim()) return el.placeholder.trim();
        if (el.name && el.name.trim()) return el.name.trim();
        return (el.type || '').toLowerCase() === 'password' ? 'Password' : 'Input';
      };
      const inputNodes = [...document.querySelectorAll('input, textarea')]
        .filter(el => isText(el) && isVisible(el))
        .slice(0, 6);
      window.__andromedaQrInputs = inputNodes;
      const inputs = inputNodes.map((el, idx) => {
        const t = (el.type || 'text').toLowerCase();
        const ac = (el.autocomplete || '').toLowerCase();
        const nameHint = ((el.name || '') + ' ' + (el.id || '') + ' ' + (el.placeholder || '')).toLowerCase();
        const numeric = t === 'number' || t === 'tel' || el.inputMode === 'numeric' || /code|otp|pin|token|verif/.test(nameHint);
        return {
          idx,
          type: t,
          isPassword: t === 'password',
          label: labelFor(el).slice(0, 48),
          placeholder: (el.placeholder || '').slice(0, 48),
          autocomplete: ac || (t === 'password' ? 'current-password' : (numeric ? 'one-time-code' : '')),
          numeric,
        };
      });
      const btnEntries = [...document.querySelectorAll('button, input[type="submit"], a[role="button"], [role="button"]')]
        .filter(b => isVisible(b))
        .map(b => ({ el: b, text: (b.innerText || b.value || b.getAttribute('aria-label') || '').trim().replace(/\s+/g, ' ') }))
        .filter(b => b.text.length > 0 && b.text.length <= 40 && !/^(help|privacy|terms|cookies|learn more|create account|sign up)/i.test(b.text))
        .slice(0, 8);
      window.__andromedaQrButtons = btnEntries.map(b => b.el);
      const buttons = btnEntries.map((b, idx) => ({ idx, text: b.text }));
      const url = location.href || '';
      const signedIn = (
        (url.includes('youtube.com') && !url.includes('accounts.google.com') && !url.includes('ServiceLogin') && !!document.querySelector('img#img[alt*="Avatar"], button#avatar-btn')) ||
        (url.includes('twitch.tv') && !url.includes('/login') && !!document.querySelector('[data-a-target="user-menu-toggle"]')) ||
        (url.includes('kick.com') && !!document.querySelector('[data-testid="user-menu"], [aria-label*="Profile"]'))
      );
      return JSON.stringify({
        ready: true,
        pageTitle: (document.title || '').slice(0, 40),
        inputs,
        buttons,
        signedIn,
      });
    })();
""".trimIndent()

private val TV_SIGNIN_HELPER_JS = """
    (() => {
      if (window.__andromedaSignInInit) return;
      window.__andromedaSignInInit = true;
      const st = document.createElement('style');
      st.textContent = `
        input:focus, textarea:focus, button:focus, a:focus, [role="button"]:focus {
          outline: 3px solid #FF3366 !important;
          outline-offset: 2px !important;
        }
        /* Hide noisy non-login footer links & autoplay video tiles on TV sign-in */
        footer, [role="contentinfo"] { opacity: 0.35 !important; pointer-events: none !important; }
      `;
      (document.head || document.documentElement).appendChild(st);

      const isTextInput = el => {
        if (!el) return false;
        const tag = (el.tagName || '').toUpperCase();
        if (tag === 'TEXTAREA') return true;
        if (tag === 'INPUT') {
          const t = (el.type || 'text').toLowerCase();
          return !['hidden','checkbox','radio','submit','button','image','reset'].includes(t);
        }
        return !!el.isContentEditable;
      };

      // Make non-essential footer/help links non-focusable so D-pad stays on inputs + confirm buttons
      const pruneNoise = () => {
        document.querySelectorAll('a[href*="support.google"], a[href*="policies.google"], a[href*="terms"], a[href*="privacy"], a[href*="help"], footer a, footer button').forEach(n => {
          n.setAttribute('tabindex', '-1');
        });
        document.querySelectorAll('video').forEach(v => {
          try { v.pause(); v.removeAttribute('src'); v.load(); v.style.display = 'none'; } catch (e) {}
        });
      };
      pruneNoise();
      setInterval(pruneNoise, 1200);

      document.addEventListener('focusin', ev => {
        if (isTextInput(ev.target)) {
          window.__andromedaLastInput = ev.target;
          ev.target.scrollIntoView({block: 'center', inline: 'nearest'});
        }
      }, true);
      document.addEventListener('click', ev => {
        if (isTextInput(ev.target)) {
          window.__andromedaLastInput = ev.target;
          const isPwd = (ev.target.type || '').toLowerCase() === 'password';
          try { window.AndromedaSignIn?.openKeyboard(isPwd); } catch (e) {}
        }
      }, true);
    })();
""".trimIndent()

private val TV_SIGNIN_CONFIRM_JS = """
    (() => {
      const isVisible = el => { if (!el || el.disabled) return false; const r = el.getBoundingClientRect(); return r.width > 0 && r.height > 0; };
      const direct = document.querySelector('#identifierNext button, #passwordNext button, button[data-a-target="passport-login-button"], button[type="submit"], input[type="submit"]');
      if (isVisible(direct)) { direct.click(); return; }
      const btn = [...document.querySelectorAll('button, [role="button"]')].find(b =>
        isVisible(b) && /^(next|suivant|log in|login|sign in|connexion|continue|continuer|verify|submit|confirm)$/i.test((b.innerText || b.textContent || '').trim())
      );
      if (btn) btn.click();
    })();
""".trimIndent()

private val TV_SIGNIN_TWITCH_RESCUE_JS = """
    (() => {
      // Use direct element.style (NOT <style> tags) so Twitch's strict CSP never blocks it!
      const apply = () => {
        const vh = Math.max(window.innerHeight || 480, 420) + 'px';
        [document.documentElement, document.body, document.getElementById('root'), document.querySelector('#root > div')].forEach(el => {
          if (!el) return;
          el.style.setProperty('height', vh, 'important');
          el.style.setProperty('min-height', vh, 'important');
          el.style.setProperty('width', '100%', 'important');
          el.style.setProperty('opacity', '1', 'important');
          el.style.setProperty('visibility', 'visible', 'important');
          el.style.setProperty('overflow', 'auto', 'important');
        });
        document.querySelectorAll('[data-a-target="consent-banner"]').forEach(b => {
          b.style.setProperty('display', 'none', 'important');
        });
        const accept = document.querySelector('[data-a-target="consent-banner-accept"]');
        if (accept) { try { accept.click(); } catch (e) {} }
      };
      apply();
      if (window.__andromedaTwitchTick) clearInterval(window.__andromedaTwitchTick);
      let tries = 0;
      window.__andromedaTwitchTick = setInterval(() => {
        tries++;
        apply();
        const inp = document.querySelector('#login-username, input[autocomplete*="username"]');
        if (inp) {
          const r = inp.getBoundingClientRect();
          if (r.y < 10 || r.y > window.innerHeight - 20) {
            inp.scrollIntoView({block: 'center'});
          }
          if (tries > 6) clearInterval(window.__andromedaTwitchTick);
        } else if (tries > 25) {
          clearInterval(window.__andromedaTwitchTick);
        }
      }, 450);
    })();
""".trimIndent()

private val TV_SIGNIN_KICK_AUTOLOGIN_JS = """
    (() => {
      if (window.__andromedaKickLoginOpened) return;
      if (window.__andromedaKickTick) clearInterval(window.__andromedaKickTick);
      const isVisible = el => { if (!el) return false; const r = el.getBoundingClientRect(); return r.width > 0 && r.height > 0; };
      let tries = 0;
      window.__andromedaKickTick = setInterval(() => {
        tries++;
        document.querySelectorAll('video').forEach(v => {
          try { if (!v.paused) v.pause(); } catch (e) {}
        });
        const dialogOpen = !!document.querySelector('[role="dialog"], dialog[open]');
        const hasLoginInput = [...document.querySelectorAll('input')].some(i =>
          isVisible(i) && !['hidden','search','checkbox','radio'].includes((i.type||'text').toLowerCase()) &&
          !/search/i.test((i.placeholder||'') + ' ' + (i.name||''))
        );
        const alreadySignedIn = !!document.querySelector('[data-testid="user-menu"], [aria-label*="Profile"]');
        if (dialogOpen || hasLoginInput || alreadySignedIn || tries > 18) {
          clearInterval(window.__andromedaKickTick);
          return;
        }
        const btn = document.querySelector('[data-testid="login"]')
          || [...document.querySelectorAll('header button, nav button, header a, nav a')].find(el =>
            isVisible(el) && /^log\s*in$/i.test((el.innerText || el.textContent || '').trim())
          );
        if (btn) {
          window.__andromedaKickLoginOpened = true;
          clearInterval(window.__andromedaKickTick);
          btn.click();
        }
      }, 300);
    })();
""".trimIndent()
