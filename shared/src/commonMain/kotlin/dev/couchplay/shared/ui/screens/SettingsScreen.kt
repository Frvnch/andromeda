package dev.couchplay.shared.ui.screens

import dev.couchplay.shared.ui.components.LocalReduceAnimations
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.SportsHockey
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.couchplay.shared.data.cloud.AdminManagedUser
import dev.couchplay.shared.data.cloud.AdminUiState
import dev.couchplay.shared.data.cloud.SubmitFeedbackResult
import dev.couchplay.shared.data.cloud.UpdateUsernameResult
import dev.couchplay.shared.platform.currentTimeMillis
import dev.couchplay.shared.ui.theme.AndromedaAccentPalette
import dev.couchplay.shared.ui.theme.AndromedaAccentPreset
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import dev.couchplay.shared.data.simkl.SimklAuthUiState
import dev.couchplay.shared.data.simkl.SimklCustomList
import dev.couchplay.shared.data.simkl.SimklListFetchResult
import dev.couchplay.shared.data.sources.EspnTeam
import dev.couchplay.shared.data.update.AppUpdateUiState
import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.model.PlayerSettings
import dev.couchplay.shared.model.ProfileAvatarCatalog
import dev.couchplay.shared.model.ProfileDataState
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.model.UserProfile
import dev.couchplay.shared.platform.formatEpochDateTime
import dev.couchplay.shared.ui.OnboardingMode
import dev.couchplay.shared.ui.components.AccentColorWheelPicker
import dev.couchplay.shared.ui.components.AndromedaTag
import dev.couchplay.shared.ui.components.AndromedaTagMark
import dev.couchplay.shared.ui.components.AndromedaTagTone
import dev.couchplay.shared.ui.components.CategoryThumbnailPicker
import dev.couchplay.shared.ui.components.PixelStarsBackground
import dev.couchplay.shared.ui.components.CharacterAvatarPickerModal
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.HomeCustomizeContent
import dev.couchplay.shared.ui.components.LocalFocusTrapRegistry
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.ProfileAvatar
import dev.couchplay.shared.ui.components.ProfileAvatarView
import dev.couchplay.shared.ui.components.RequestInitialFocusEffect
import dev.couchplay.shared.ui.components.SegmentedPillRow
import dev.couchplay.shared.ui.components.SimklPinAuthorizationCard
import dev.couchplay.shared.ui.components.SimklSetupGuideCard
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.TvDialogWrapper
import dev.couchplay.shared.ui.components.TvModalFocusEffect
import dev.couchplay.shared.ui.components.TvSafeSpacing
import dev.couchplay.shared.ui.components.groupedSurface
import dev.couchplay.shared.ui.components.parseHexColor
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors

private val AVATAR_COLORS = listOf("#8AB4F8", "#30D158", "#F5C518", "#FF6B6B", "#BF5AF2")
private val PLAYER_ACCENT_SWATCHES = listOf(
    "#E50914",
    "#2563EB",
    "#9333EA",
    "#10B981",
    "#F59E0B",
    "#EC4899",
    "#06B6D4",
    "#FFFFFF",
)

private val LocalSettingsLeftExitFocus = compositionLocalOf<FocusRequester?> { null }

private enum class SettingsTab(val icon: ImageVector) {
    PROFILE(Icons.Rounded.Person),
    APPEARANCE(Icons.Rounded.Palette),
    GENERAL(Icons.Rounded.Settings),
    PLAYER(Icons.Rounded.PlayCircleOutline),
    LIVE_SPORTS(Icons.Rounded.SportsHockey),
    LIVE_CREATORS(Icons.Rounded.LiveTv),
    LIBRARY(Icons.Rounded.CollectionsBookmark),
    FEEDBACK(Icons.Rounded.Feedback),
    ADMIN(Icons.Rounded.AdminPanelSettings),
}

private enum class AdminSubTab {
    OVERVIEW,
    USERS,
    ANNOUNCEMENTS,
    FEEDBACK,
}

/**
 * CineLite-inspired Dark Two-Column Settings Modal (SPEC §12).
 * Strictly 5 tabs: General, Home page, Connections (Simkl-only), Player, and Admin (admin-only).
 */
@Composable
fun SettingsScreen(
    creatorsContent: (@Composable (Boolean) -> Unit)? = null,
    profileState: ProfileDataState,
    allProfiles: List<UserProfile>,
    simklAuthUi: SimklAuthUiState,
    initialSimklClientId: String,
    adminUi: AdminUiState = AdminUiState(),
    updateUi: AppUpdateUiState = AppUpdateUiState(),
    espnTeams: List<EspnTeam> = emptyList(),
    espnTeamsLoading: Boolean = false,
    onRefreshEspnTeams: () -> Unit = {},
    canAccessAdmin: Boolean = false,
    hasActiveTorBox: Boolean = false,
    initialCategoryKey: String? = null,
    companionUrl: String? = null,
    onCloseSettings: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onOpenUpdateModal: () -> Unit = {},
    onOpenWhatsNew: () -> Unit = {},
    onUpdatePreferences: (UserPreferences) -> Unit = {},
    onResetAllSettings: () -> Unit = {},
    onLogOut: () -> Unit = {},
    onSwitchProfile: (String) -> Unit,
    onCreateProfile: (String, String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onUpdateProfileAvatar: (String, String) -> Unit = { _, _ -> },
    onUpdateProfileColor: (String, String) -> Unit = { _, _ -> },
    onChangeMyUsername: (String, (UpdateUsernameResult) -> Unit) -> Unit = { _, _ -> },
    onSetAccentColorHex: (String) -> Unit = {},
    onSaveCustomAccentSwatch: (slotIndex: Int, name: String, hex: String) -> Unit = { _, _, _ -> },
    onRevertCustomAccentSwatch: (slotIndex: Int) -> Unit = {},
    onRevertAllCustomAccentSwatches: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenOnboarding: (OnboardingMode) -> Unit = {},
    onAdminLogin: (serverUrl: String, passcode: String) -> Unit = { _, _ -> },
    onAdminSignOut: () -> Unit = {},
    onAdminRefresh: () -> Unit = {},
    onAdminSyncTorBoxKey: (overrideKey: String) -> Unit = {},
    onAdminSaveTmdbKey: (apiKey: String) -> Unit = {},
    onAdminVerifySportsAddon: (manifestUrl: String) -> Unit = {},
    onAdminAddSportsAddon: (manifestUrl: String) -> Unit = {},
    onAdminToggleSportsAddon: (addonId: String, enabled: Boolean) -> Unit = { _, _ -> },
    onAdminRefreshSportsAddon: (addonId: String) -> Unit = {},
    onAdminDeleteSportsAddon: (addonId: String) -> Unit = {},
    onAdminSetStreamRoutingMode: (mode: String) -> Unit = {},
    onAdminCreateUser: (username: String, avatarColorHex: String) -> Unit = { _, _ -> },
    onAdminRenameUser: (userId: String, newUsername: String) -> Unit = { _, _ -> },
    onAdminSetUserCanHostWatchParty: (userId: String, canHost: Boolean) -> Unit = { _, _ -> },
    onAdminSendAnnouncement: (title: String, message: String) -> Unit = { _, _ -> },
    onAdminDeleteAnnouncement: (announcementId: String) -> Unit = {},
    onAdminAddHiddenTitle: (title: String, idInput: String) -> Unit = { _, _ -> },
    onAdminDeleteHiddenTitle: (ruleId: String) -> Unit = {},
    onAdminGenerateNewCode: (userId: String, username: String) -> Unit = { _, _ -> },
    onAdminSetUserRevoked: (userId: String, revoked: Boolean) -> Unit = { _, _ -> },
    onAdminDeleteUser: (userId: String, username: String) -> Unit = { _, _ -> },
    onAdminApproveRequest: (requestId: String, requesterName: String) -> Unit = { _, _ -> },
    onAdminDeclineRequest: (requestId: String) -> Unit = {},
    onAdminEnablePhoneAlerts: () -> Unit = {},
    onAdminDisablePhoneAlerts: () -> Unit = {},
    onAdminSendTestPhoneAlert: () -> Unit = {},
    onUpdatePlayerSettings: (PlayerSettings) -> Unit,
    onToggleSource: (String, Boolean) -> Unit,
    onRemoveSource: (String) -> Unit,
    onConnectTorBox: (apiKey: String, name: String) -> Unit,
    onAddStremioAddon: (url: String, name: String) -> Unit,
    onAddJellyfin: (url: String, name: String, user: String, pass: String) -> Unit,
    onStartCompanion: (() -> Unit)? = null,
    onStopCompanion: (() -> Unit)? = null,
    onSetSimklEnabled: (Boolean) -> Unit,
    onSaveSimklClientId: (String) -> Unit,
    onUpdateSimklPrefs: (autoMark: Boolean, thresholdPct: Int, autoDismissSec: Int) -> Unit,
    onStartSimklSignIn: (clientIdDraft: String) -> Unit,
    onCancelSimklSignIn: () -> Unit,
    onDisconnectSimkl: () -> Unit,
    onSyncSimklNow: () -> Unit,
    simklCustomLists: List<SimklCustomList> = emptyList(),
    onAddSimklList: suspend (String) -> SimklListFetchResult = { SimklListFetchResult(errorMessage = "Unavailable") },
    onSetSimklListHidden: (Long, Boolean) -> Unit = { _, _ -> },
    onRemoveAddedSimklList: (Long) -> Unit = {},
    onRefreshSimklLists: () -> Unit = {},
    feedbackDiagnosticsLabel: String = "",
    feedbackSubmitting: Boolean = false,
    onSubmitFeedback: suspend (category: String, subject: String, message: String) -> SubmitFeedbackResult = { _, _, _ ->
        SubmitFeedbackResult(false)
    },
    onAdminLoadFeedback: (status: String, unreadOnly: Boolean) -> Unit = { _, _ -> },
    onAdminUpdateFeedback: (reportId: String, isRead: Boolean?, status: String?, adminNote: String?) -> Unit = { _, _, _, _ -> },
    onAdminDeleteFeedback: (reportId: String) -> Unit = {},
    onNotifyStatus: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val accent = LocalAndromedaAccent.current
    val clipboardManager = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    val showCreators = creatorsContent != null
    val visibleTabs = remember(canAccessAdmin, showCreators) {
        SettingsTab.entries.filter {
            when (it) {
                SettingsTab.ADMIN -> canAccessAdmin
                SettingsTab.LIVE_CREATORS -> showCreators
                else -> true
            }
        }
    }

    var activeTab by remember(initialCategoryKey, canAccessAdmin, showCreators) {
        val mapped = when (initialCategoryKey?.uppercase()) {
            "PROFILE", "ACCOUNT" -> SettingsTab.PROFILE
            "APPEARANCE", "THEME", "HOME", "HOME_PAGE", "HOMEPAGE" -> SettingsTab.APPEARANCE
            "LIVE_CREATORS" -> if (showCreators) SettingsTab.LIVE_CREATORS else SettingsTab.PROFILE
            "LIVE_SPORTS", "SPORTS", "LIVESPORTS" -> SettingsTab.LIVE_SPORTS
            "LIBRARY", "SIMKL", "CONNECTIONS", "TRACKERS" -> SettingsTab.LIBRARY
            "PLAYER", "PLAYBACK" -> SettingsTab.PLAYER
            "FEEDBACK", "REPORT" -> SettingsTab.FEEDBACK
            "ADMIN", "ADMIN_FEEDBACK" -> if (canAccessAdmin) SettingsTab.ADMIN else SettingsTab.GENERAL
            else -> SettingsTab.PROFILE
        }
        mutableStateOf(mapped)
    }

    // Username change local form state
    var usernameDraft by remember(profileState.profile.id, profileState.profile.name) {
        mutableStateOf(profileState.profile.name)
    }
    var usernameSubmitting by remember { mutableStateOf(false) }
    var usernameStatusMsg by remember { mutableStateOf<String?>(null) }
    var usernameIsError by remember { mutableStateOf(false) }

    // Admin announcement & hidden titles form state
    var adminAnnTitleDraft by remember { mutableStateOf("") }
    var adminAnnMessageDraft by remember { mutableStateOf("") }
    var adminHiddenTitleDraft by remember { mutableStateOf("") }
    var adminHiddenIdDraft by remember { mutableStateOf("") }

    var adminSubTab by remember(initialCategoryKey, canAccessAdmin) {
        mutableStateOf(
            if (canAccessAdmin && initialCategoryKey?.equals("ADMIN_FEEDBACK", ignoreCase = true) == true) {
                AdminSubTab.FEEDBACK
            } else {
                AdminSubTab.OVERVIEW
            },
        )
    }

    LaunchedEffect(activeTab, adminSubTab, adminUi.signedIn, canAccessAdmin) {
        if (canAccessAdmin && adminUi.signedIn && activeTab == SettingsTab.ADMIN && adminSubTab == AdminSubTab.FEEDBACK) {
            onAdminLoadFeedback(adminUi.feedbackFilterStatus, adminUi.feedbackUnreadOnly)
        }
    }

    var showResetConfirm by remember { mutableStateOf(false) }
    var showAvatarPicker by remember { mutableStateOf(false) }
    val resetBtnFocus = remember { FocusRequester() }
    val changeAvatarBtnFocus = remember { FocusRequester() }
    val tabFocusRequesters = remember { SettingsTab.entries.associateWith { FocusRequester() } }
    val activeTabSidebarFocus = tabFocusRequesters[activeTab] ?: remember { FocusRequester() }
    var rightPaneHasFocus by remember { mutableStateOf(false) }
    val focusTrapRegistry = LocalFocusTrapRegistry.current

    // Android TV Back inside the right Settings pane jumps straight back to the active tab in the left rail;
    // pressing Back while already in the left rail falls through to controller.navigateBack() -> previous tab.
    DisposableEffect(focusTrapRegistry, isTv, activeTab, rightPaneHasFocus) {
        if (!isTv) return@DisposableEffect onDispose { }
        val settingsBackHandler: () -> Boolean = {
            if (rightPaneHasFocus) {
                runCatching { tabFocusRequesters[activeTab]?.requestFocus() }
                true
            } else {
                false
            }
        }
        val prev = focusTrapRegistry.browseBackToNavHandler
        focusTrapRegistry.browseBackToNavHandler = settingsBackHandler
        onDispose {
            if (focusTrapRegistry.browseBackToNavHandler === settingsBackHandler) {
                focusTrapRegistry.browseBackToNavHandler = prev
            }
        }
    }

    RequestInitialFocusEffect(
        focusRequester = activeTabSidebarFocus,
        enabled = isTv,
        key = initialCategoryKey,
    )
    var accentHexDraft by remember(profileState.playerSettings.accentColorHex) {
        mutableStateOf(profileState.playerSettings.accentColorHex)
    }
    var simklClientIdInput by remember(profileState.profile.id, initialSimklClientId) {
        mutableStateOf(initialSimklClientId)
    }
    var showSimklGuide by remember { mutableStateOf(initialSimklClientId.isBlank()) }
    var simklListDraft by remember { mutableStateOf("") }
    var simklListAdding by remember { mutableStateOf(false) }
    var simklListError by remember { mutableStateOf("") }

    // Admin form drafts
    var adminServerUrlDraft by remember(adminUi.cloudBaseUrl) { mutableStateOf(adminUi.cloudBaseUrl) }
    var adminPasscodeDraft by remember { mutableStateOf("") }
    var adminTorboxKeyDraft by remember { mutableStateOf("") }
    var adminTmdbKeyDraft by remember { mutableStateOf("") }
    var adminSportsUrlDraft by remember { mutableStateOf("") }
    var adminNewUsername by remember { mutableStateOf("") }
    var adminNewUserColor by remember { mutableStateOf(AVATAR_COLORS.first()) }

    // Live Sports settings local state
    var liveSportsTeamSearch by remember { mutableStateOf("") }
    var liveSportsTeamSportFilter by remember { mutableStateOf<String?>(null) }
    var liveSportsFocusedTeamCaption by remember { mutableStateOf<String?>(null) }
    val liveSportsFirstTeamFocus = remember { FocusRequester() }

    DisposableEffect(Unit) {
        onDispose { onStopCompanion?.invoke() }
    }

    val prefs = profileState.preferences
    val playerSettings = profileState.playerSettings
    val simkl = profileState.simkl

    Box(modifier = modifier.fillMaxSize()) {
        PixelStarsBackground(intensity = 0.10f)

        // Centered CineLite Two-Column Dark Modal Container
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = TvSafeSpacing.horizontalMargin(isTv),
                    end = TvSafeSpacing.horizontalMargin(isTv),
                    top = if (isTv) 70.dp else 78.dp,
                    bottom = if (isTv) 28.dp else 24.dp,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 1120.dp)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xF709090B))
                    .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(22.dp)),
            ) {
                // Left Fixed Navigation Sidebar
                Column(
                    modifier = Modifier
                        .width(236.dp)
                        .fillMaxHeight()
                        .background(Color(0xFF000000))
                        .padding(horizontal = 14.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        FocusableSurface(
                            onClick = onCloseSettings,
                            modifier = Modifier.size(34.dp),
                            shape = CircleShape,
                            containerColor = Color.Transparent,
                            focusedContainerColor = Color(0x24FFFFFF),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = strings.settingsCloseDesc,
                                tint = CouchColors.TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            text = "ANDROMEDA",
                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.2.sp),
                            color = CouchColors.TextMuted,
                        )
                    }

                    // Active Profile Header Badge in Settings Sidebar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CouchColors.SurfaceDark)
                            .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ProfileAvatar(
                            avatarId = profileState.profile.avatarId,
                            size = 36.dp,
                            cornerRadius = 9.dp,
                            contentDescription = profileState.profile.name,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = profileState.profile.name,
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = ProfileAvatarCatalog.specFor(profileState.profile.avatarId).localizedLabel(strings.isFrench),
                                color = CouchColors.TextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    val tabBounds = remember { mutableStateMapOf<SettingsTab, Pair<Float, Int>>() }
                    val bounds = tabBounds[activeTab]
                    val reduced = LocalReduceAnimations.current
                    val selectionTop by animateFloatAsState(bounds?.first ?: 0f, if (reduced) snap() else tween(210), label = "settingsTab")
                    Column(
                        Modifier.fillMaxWidth().drawWithContent {
                            drawContent()
                            if (bounds != null) drawRoundRect(
                                color = accent.primary,
                                topLeft = Offset(2.dp.toPx(), selectionTop + 8.dp.toPx()),
                                size = Size(2.dp.toPx(), (bounds.second - 16.dp.toPx()).coerceAtLeast(1f)),
                                cornerRadius = CornerRadius(1.dp.toPx()),
                            )
                        },
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        visibleTabs.forEachIndexed { index, tab ->
                            val previousTab = visibleTabs.getOrNull(index - 1)
                            val showGroupDivider = previousTab != null && (
                                (previousTab in setOf(SettingsTab.PROFILE, SettingsTab.APPEARANCE, SettingsTab.GENERAL) &&
                                    tab in setOf(SettingsTab.PLAYER, SettingsTab.LIVE_SPORTS, SettingsTab.LIVE_CREATORS, SettingsTab.LIBRARY)) ||
                                    (previousTab !in setOf(SettingsTab.FEEDBACK, SettingsTab.ADMIN) &&
                                        tab in setOf(SettingsTab.FEEDBACK, SettingsTab.ADMIN))
                                )
                            if (showGroupDivider) {
                                HorizontalDivider(
                                    color = Color(0x14FFFFFF),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                            val selected = activeTab == tab
                            val label = when (tab) {
                                SettingsTab.PROFILE -> strings.settingsProfile
                                SettingsTab.APPEARANCE -> strings.settingsAppearance
                                SettingsTab.GENERAL -> strings.settingsGeneral
                                SettingsTab.PLAYER -> strings.settingsPlayer
                                SettingsTab.LIVE_CREATORS -> strings.navLiveCreators
                                SettingsTab.LIVE_SPORTS -> strings.settingsLiveSports
                                SettingsTab.LIBRARY -> strings.settingsLibrary
                                SettingsTab.FEEDBACK -> strings.settingsFeedback
                                SettingsTab.ADMIN -> strings.settingsAdmin
                            }
                            val badgeCount = if (tab == SettingsTab.ADMIN && canAccessAdmin && adminUi.signedIn) {
                                adminUi.feedbackUnreadCount
                            } else {
                                0
                            }
                            val tabFocusRequester = tabFocusRequesters[tab]
                            FocusableSurface(
                                onClick = { activeTab = tab },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onGloballyPositioned { tabBounds[tab] = it.positionInParent().y to it.size.height }
                                    .then(if (tabFocusRequester != null) Modifier.focusRequester(tabFocusRequester) else Modifier)
                                    .onFocusChanged { if (it.isFocused && isTv) activeTab = tab },
                                shape = RoundedCornerShape(11.dp),
                                containerColor = if (selected) Color(0xFF242429) else Color.Transparent,
                                focusedContainerColor = CouchColors.SurfaceElevated,
                                scaleOnFocus = 1f,
                            ) { focused ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = null,
                                        tint = if (selected || focused) Color.White else CouchColors.TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = label,
                                        color = if (selected || focused) Color.White else CouchColors.TextSecondary,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (badgeCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(Color(0xFFFF3B5C))
                                                .padding(horizontal = 7.dp, vertical = 1.5.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                                                color = Color.White,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                    }

                    Spacer(Modifier.weight(1f))
                    HorizontalDivider(
                        color = Color(0x14FFFFFF),
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                    FocusableSurface(
                        onClick = onLogOut,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(11.dp),
                        containerColor = Color(0x14FF6B6B),
                        focusedContainerColor = Color(0x38FF6B6B),
                        scaleOnFocus = 1.01f,
                    ) { focused ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                tint = if (focused) Color.White else CouchColors.DangerCoral,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = strings.logOutBtn,
                                color = if (focused) Color.White else CouchColors.DangerCoral,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                            )
                        }
                    }
                }

                // Vertical Hairline Divider
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(Color(0x14FFFFFF)),
                )

                // Right Scrollable Settings Panel
                // On Android TV: block Up/Down/Right from escaping into the left sidebar, and redirect
                // Left strictly back to the currently active Settings tab (never an adjacent tab like Admin).
                @OptIn(ExperimentalComposeUiApi::class)
                CompositionLocalProvider(LocalSettingsLeftExitFocus provides tabFocusRequesters[activeTab]) {
                if (activeTab == SettingsTab.LIVE_CREATORS && showCreators) {
                    Box(Modifier.weight(1f).fillMaxHeight()) { creatorsContent?.invoke(true) }
                } else LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .focusGroup()
                        .onFocusChanged { rightPaneHasFocus = it.hasFocus }
                        .focusProperties {
                            if (isTv) {
                                exit = { direction ->
                                    when (direction) {
                                        FocusDirection.Left -> tabFocusRequesters[activeTab] ?: FocusRequester.Default
                                        FocusDirection.Up,
                                        FocusDirection.Down,
                                        FocusDirection.Right -> FocusRequester.Cancel
                                        else -> FocusRequester.Default
                                    }
                                }
                            }
                        }
                        .padding(horizontal = 36.dp),
                    contentPadding = PaddingValues(vertical = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    when (activeTab) {
                        SettingsTab.LIVE_CREATORS -> Unit
                        SettingsTab.PROFILE -> {
                            item {
                                Text(
                                    text = strings.settingsProfile,
                                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp),
                                    color = Color.White,
                                )
                            }
                            item { HorizontalDivider(color = Color(0x14FFFFFF)) }

                            // Profile & Character Avatar Card
                            item {
                                val avatarSpec = remember(profileState.profile.avatarId) {
                                    ProfileAvatarCatalog.specFor(profileState.profile.avatarId)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(CouchColors.SurfaceDark)
                                        .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(14.dp))
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    ProfileAvatar(
                                        avatarId = profileState.profile.avatarId,
                                        size = 56.dp,
                                        cornerRadius = 12.dp,
                                        contentDescription = avatarSpec.localizedLabel(strings.isFrench),
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = profileState.profile.name,
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            AndromedaTag(
                                                text = if (profileState.profile.isAdmin) {
                                                    strings.settingsRoleAdmin
                                                } else {
                                                    strings.settingsRoleMember
                                                },
                                                tone = if (profileState.profile.isAdmin) AndromedaTagTone.AMBER else AndromedaTagTone.SLATE,
                                                mark = if (profileState.profile.isAdmin) AndromedaTagMark.CROWN else AndromedaTagMark.USER,
                                                compact = false,
                                                tilted = false,
                                            )
                                        }
                                        Text(
                                            text = "${avatarSpec.localizedLabel(strings.isFrench)} · ${avatarSpec.category.localizedLabel(strings.isFrench)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = CouchColors.TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    TvActionButton(
                                        label = strings.changeAvatarBtn,
                                        primary = true,
                                        compact = true,
                                        onClick = { showAvatarPicker = true },
                                        modifier = Modifier.focusRequester(changeAvatarBtnFocus),
                                    )
                                }
                            }

                            // Change Username Card (Rate-Limited 14-day cooldown)
                            item {
                                val cooldownMs = 14L * 24L * 60L * 60L * 1000L
                                val lastChanged = profileState.profile.usernameChangedAt
                                val nowMs = currentTimeMillis()
                                val remainingDays = if (!profileState.profile.isAdmin && !profileState.profile.isOwner && lastChanged != null) {
                                    val nextAt = lastChanged + cooldownMs
                                    if (nowMs < nextAt) (((nextAt - nowMs) + 86_399_999L) / 86_400_000L).toInt().coerceAtLeast(1) else 0
                                } else {
                                    0
                                }
                                val onCooldown = remainingDays > 0
                                val cooldownLine = if (onCooldown) {
                                    if (strings.isFrench) {
                                        "Vous pourrez changer votre nom d'utilisateur dans $remainingDays jour(s)."
                                    } else {
                                        "You can change your username again in $remainingDays day${if (remainingDays == 1) "" else "s"}."
                                    }
                                } else {
                                    strings.profileUsernameReady
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(CouchColors.SurfaceDark)
                                        .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(14.dp))
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = strings.profileChangeUsernameTitle,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White,
                                        )
                                        StatusPill(
                                            label = cooldownLine,
                                            positive = !onCooldown,
                                        )
                                    }
                                    Text(
                                        text = strings.profileChangeUsernameHint,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = CouchColors.TextSecondary,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        TvTextField(
                                            value = usernameDraft,
                                            onValueChange = {
                                                usernameDraft = it
                                                usernameStatusMsg = null
                                            },
                                            placeholder = strings.profileUsernamePlaceholder,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TvActionButton(
                                            label = strings.profileUsernameSaveBtn,
                                            primary = !onCooldown,
                                            compact = true,
                                            onClick = {
                                                if (usernameSubmitting || onCooldown) return@TvActionButton
                                                usernameSubmitting = true
                                                usernameStatusMsg = null
                                                onChangeMyUsername(usernameDraft) { res ->
                                                    usernameSubmitting = false
                                                    if (res.success) {
                                                        usernameIsError = false
                                                        usernameStatusMsg = if (strings.isFrench) {
                                                            "Nom d'utilisateur mis à jour : ${res.username}"
                                                        } else {
                                                            "Username updated to ${res.username}"
                                                        }
                                                    } else {
                                                        usernameIsError = true
                                                        usernameStatusMsg = res.error
                                                    }
                                                }
                                            },
                                        )
                                    }
                                    usernameStatusMsg?.let { msg ->
                                        Text(
                                            text = msg,
                                            color = if (usernameIsError) CouchColors.DangerCoral else CouchColors.WatchedEmerald,
                                            fontSize = 12.5.sp,
                                        )
                                    }
                                }
                            }
                        }

                        SettingsTab.APPEARANCE -> {
                            item {
                                Text(
                                    text = strings.settingsAppearance,
                                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp),
                                    color = Color.White,
                                )
                            }
                            item { HorizontalDivider(color = Color(0x14FFFFFF)) }

                            // Custom Accent Color Wheel + Quick Swatches on Pure Black
                            item {
                                AccentColorWheelPicker(
                                    selectedHex = prefs.accentColorHex,
                                    onSelectHex = onSetAccentColorHex,
                                    customSwatches = prefs.customAccentSwatches,
                                    onSaveCustomSwatch = onSaveCustomAccentSwatch,
                                    onRevertCustomSwatch = onRevertCustomAccentSwatch,
                                    onRevertAllCustomSwatches = onRevertAllCustomAccentSwatches,
                                )
                            }

                            item { HorizontalDivider(color = Color(0x14FFFFFF)) }

                            // Menu Language & Reduce Animations
                            item {
                                CineLiteSettingRow(
                                    title = strings.uiLanguageLabel,
                                ) {
                                    SegmentedPillRow(
                                        options = listOf("en" to "English", "fr" to "Français"),
                                        selected = prefs.uiLanguage,
                                        onSelect = { lang -> onUpdatePreferences(prefs.copy(uiLanguage = lang)) },
                                    )
                                }
                            }
                            item { HorizontalDivider(color = Color(0x12FFFFFF)) }

                            item {
                                val reduceAnimEnabled = prefs.effectiveReduceAnimations(isTv)
                                CineLiteSettingRow(
                                    title = strings.reduceAnimationsLabel,
                                    subtitle = strings.reduceAnimationsDesc,
                                ) {
                                    TvToggleSwitch(
                                        checked = reduceAnimEnabled,
                                        onCheckedChange = { checked ->
                                            onUpdatePreferences(prefs.copy(reduceAnimations = checked))
                                        },
                                        accentHex = prefs.accentColorHex,
                                    )
                                }
                            }
                            item { HorizontalDivider(color = Color(0x14FFFFFF)) }

                            // Home Page Row Customization
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = strings.appearanceHomeLayoutTitle,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                    )
                                    Text(
                                        text = strings.homeCustomizeSubtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = CouchColors.TextSecondary,
                                    )
                                }
                            }
                            item {
                                HomeCustomizeContent(
                                    preferences = prefs,
                                    onUpdatePreferences = onUpdatePreferences,
                                )
                            }
                        }

                        SettingsTab.GENERAL -> {
                            item {
                                Text(
                                    text = strings.settingsGeneral,
                                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp),
                                    color = Color.White,
                                )
                            }
                            item { HorizontalDivider(color = Color(0x14FFFFFF)) }

                            // Notifications Summary Card (Silent Dot-Only Inbox)
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(CouchColors.SurfaceDark)
                                        .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(14.dp))
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = accent.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            text = strings.generalNotificationsTitle,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White,
                                        )
                                        Text(
                                            text = strings.generalNotificationsDesc,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = CouchColors.TextSecondary,
                                        )
                                    }
                                    TvActionButton(
                                        label = strings.generalOpenNotificationsBtn,
                                        compact = true,
                                        onClick = {
                                            onCloseSettings()
                                            onOpenNotifications()
                                        },
                                    )
                                }
                            }
                            item { HorizontalDivider(color = Color(0x12FFFFFF)) }

                            // App Version & Cloud Updates (always visible & immediately focusable on Mac, Windows & TV)
                            item {
                                val availableVersion = updateUi.availableManifest?.version?.trim().orEmpty()
                                val hasUpdate = updateUi.hasInstallableUpdate && availableVersion.isNotEmpty()
                                val statusColor = when {
                                    updateUi.lastCheckIsError -> Color(0xFFFDA4AF)
                                    hasUpdate -> accent.primary
                                    !updateUi.lastCheckMessage.isNullOrBlank() && !updateUi.checking -> Color(0xFF6EE7B7)
                                    else -> CouchColors.TextSecondary
                                }
                                val statusLine = buildString {
                                    val statusMsg = updateUi.lastCheckMessage
                                    if (!statusMsg.isNullOrBlank()) {
                                        append(statusMsg)
                                    } else if (updateUi.lastCheckedMs > 0L) {
                                        append("${strings.settingsLastCheckedPrefix} ")
                                        append(formatEpochDateTime(updateUi.lastCheckedMs, strings.isFrench))
                                    } else {
                                        append(strings.settingsAutoUpdatesEnabled)
                                    }
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (hasUpdate) accent.soft else CouchColors.SurfaceDark)
                                        .border(
                                            1.dp,
                                            if (hasUpdate) accent.border else Color(0x18FFFFFF),
                                            RoundedCornerShape(14.dp),
                                        )
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f).padding(end = 14.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text(
                                                    text = strings.appUpdatesTitle,
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = Color.White,
                                                )
                                                AndromedaTag(
                                                    text = "v${updateUi.installedVersionName} (Build ${updateUi.installedVersionCode})",
                                                    tone = AndromedaTagTone.COBALT,
                                                    mark = AndromedaTagMark.PACKAGE_BOX,
                                                    compact = true,
                                                    tilted = false,
                                                )
                                            }
                                            Text(
                                                text = statusLine,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = statusColor,
                                            )
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            if (hasUpdate) {
                                                TvActionButton(
                                                    label = "${strings.updateNowBtn} (v$availableVersion)",
                                                    primary = true,
                                                    compact = true,
                                                    onClick = {
                                                        if (!updateUi.isBusy) {
                                                            onOpenUpdateModal()
                                                        }
                                                    },
                                                )
                                            }
                                            TvActionButton(
                                                label = if (strings.isFrench) "Nouveautés" else "What's New",
                                                leadingIcon = Icons.Rounded.AutoAwesome,
                                                primary = false,
                                                compact = true,
                                                onClick = onOpenWhatsNew,
                                            )
                                            TvActionButton(
                                                label = if (updateUi.checking) strings.checkingUpdatesBtn else strings.checkForUpdatesBtn,
                                                leadingIcon = Icons.Rounded.Sync,
                                                primary = !hasUpdate,
                                                compact = true,
                                                onClick = {
                                                    if (!updateUi.checking && !updateUi.isBusy) {
                                                        onCheckForUpdates()
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            item { HorizontalDivider(color = Color(0x12FFFFFF)) }

                            item {
                                CineLiteSettingRow(
                                    title = strings.settingsHideIpLabel,
                                    subtitle = strings.settingsHideIpDesc,
                                ) {
                                    TvToggleSwitch(
                                        checked = prefs.hideIpEnabled,
                                        onCheckedChange = { checked ->
                                            onUpdatePreferences(prefs.copy(hideIpEnabled = checked))
                                        },
                                        accentHex = prefs.accentColorHex,
                                    )
                                }
                            }
                            item { HorizontalDivider(color = Color(0x12FFFFFF)) }

                            item {
                                CineLiteSettingRow(
                                    title = strings.settingsShowQuebecFilterLabel,
                                    subtitle = strings.settingsShowQuebecFilterDesc,
                                ) {
                                    TvToggleSwitch(
                                        checked = prefs.showQuebecFilmsFilter,
                                        onCheckedChange = { checked ->
                                            onUpdatePreferences(prefs.copy(showQuebecFilmsFilter = checked))
                                        },
                                        accentHex = prefs.accentColorHex,
                                    )
                                }
                            }
                            item { HorizontalDivider(color = Color(0x12FFFFFF)) }

                            item {
                                CineLiteSettingRow(
                                    title = strings.settingsHidePre1995Label,
                                    subtitle = strings.settingsHidePre1995Desc,
                                ) {
                                    TvToggleSwitch(
                                        checked = prefs.hideMoviesBefore1995,
                                        onCheckedChange = { checked ->
                                            onUpdatePreferences(prefs.copy(hideMoviesBefore1995 = checked))
                                        },
                                        accentHex = prefs.accentColorHex,
                                    )
                                }
                            }
                            item { HorizontalDivider(color = Color(0x12FFFFFF)) }

                            // Visual 6-Card Content Categories Picker (identical to onboarding)
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = strings.whatDoYouWantToSee,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                    )
                                    Text(
                                        text = strings.whatDoYouWantToSeeHint,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = CouchColors.TextSecondary,
                                    )
                                    CategoryThumbnailPicker(
                                        enabledCategories = prefs.enabledCategories,
                                        liveSelected = if (showCreators) prefs.showLiveTab else null,
                                        onToggleLive = {
                                            onUpdatePreferences(prefs.copy(showLiveTab = !prefs.showLiveTab))
                                        },
                                        onToggleCategory = { cat ->
                                            val next = if (cat in prefs.enabledCategories) {
                                                prefs.enabledCategories - cat
                                            } else {
                                                prefs.enabledCategories + cat
                                            }
                                            onUpdatePreferences(prefs.copy(enabledCategories = next))
                                        },
                                    )
                                }
                            }
                            item { HorizontalDivider(color = Color(0x12FFFFFF)) }

                            // Reset all settings
                            item {
                                CineLiteSettingRow(
                                    title = strings.resetAllSettings,
                                    subtitle = strings.resetAllSettingsDesc,
                                ) {
                                    TvActionButton(
                                        label = strings.resetBtn,
                                        compact = true,
                                        modifier = Modifier.focusRequester(resetBtnFocus),
                                        onClick = { showResetConfirm = true },
                                    )
                                }
                            }
                        }

                        SettingsTab.LIVE_SPORTS -> {
                            liveSportsSettingsItems(
                                prefs = prefs,
                                accentHex = prefs.accentColorHex,
                                strings = strings,
                                isTv = isTv,
                                espnTeams = espnTeams,
                                espnTeamsLoading = espnTeamsLoading,
                                teamSearchQuery = liveSportsTeamSearch,
                                selectedTeamSportFilter = liveSportsTeamSportFilter,
                                focusedTeamCaption = liveSportsFocusedTeamCaption,
                                firstTeamFocus = liveSportsFirstTeamFocus,
                                onTeamSearchQueryChange = { liveSportsTeamSearch = it },
                                onSelectTeamSportFilter = { liveSportsTeamSportFilter = it },
                                onFocusedTeamCaptionChange = { liveSportsFocusedTeamCaption = it },
                                onRefreshEspnTeams = onRefreshEspnTeams,
                                onUpdatePreferences = onUpdatePreferences,
                                toggleSwitch = { checked, onChecked, hex ->
                                    TvToggleSwitch(
                                        checked = checked,
                                        onCheckedChange = onChecked,
                                        accentHex = hex,
                                    )
                                },
                            )
                        }

                        SettingsTab.LIBRARY -> {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = strings.settingsLibrary,
                                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp),
                                        color = Color.White,
                                    )
                                    Text(
                                        text = strings.settingsLibrarySubtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = CouchColors.TextSecondary,
                                    )
                                }
                            }
                            item { HorizontalDivider(color = Color(0x14FFFFFF)) }

                            // Simkl-Only Connection Row (CineLite 05-settings-connections.png)
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Text(
                                                    text = "Simkl",
                                                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                                                    color = Color.White,
                                                )
                                                AndromedaTag(
                                                    text = if (simkl.connected) {
                                                        if (simkl.username.isNotBlank()) "${strings.statusConnected} · ${simkl.username}" else strings.statusConnected
                                                    } else {
                                                        strings.statusNotConnected
                                                    },
                                                    tone = if (simkl.connected) AndromedaTagTone.EMERALD else AndromedaTagTone.CHARCOAL,
                                                    mark = if (simkl.connected) AndromedaTagMark.LINK else AndromedaTagMark.UNLINK,
                                                    compact = true,
                                                    tilted = false,
                                                )
                                            }
                                            Text(
                                                text = strings.simklDesc,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = CouchColors.TextSecondary,
                                            )
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (simkl.connected) {
                                                TvActionButton(
                                                    label = strings.librarySyncBtn,
                                                    leadingIcon = Icons.Rounded.Refresh,
                                                    compact = true,
                                                    onClick = onSyncSimklNow,
                                                )
                                                TvActionButton(
                                                    label = strings.disconnectBtn,
                                                    compact = true,
                                                    onClick = onDisconnectSimkl,
                                                )
                                            } else if (simklAuthUi.polling) {
                                                TvActionButton(
                                                    label = strings.cancelBtn,
                                                    compact = true,
                                                    onClick = onCancelSimklSignIn,
                                                )
                                            } else {
                                                TvActionButton(
                                                    label = strings.settingsSimklGeneratePinBtn,
                                                    primary = true,
                                                    compact = true,
                                                    onClick = {
                                                        if (simklClientIdInput.isBlank()) showSimklGuide = true
                                                        onStartSimklSignIn(simklClientIdInput)
                                                    },
                                                )
                                            }
                                        }
                                    }

                                    // Personal Simkl Client ID input (keeps every user strictly on their own Simkl account)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .groupedSurface(RoundedCornerShape(14.dp), Color(0xFF242224))
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = strings.settingsSimklPersonalClientIdHeading,
                                                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.9.sp),
                                                color = CouchColors.TextMuted,
                                            )
                                            FocusableSurface(
                                                onClick = { showSimklGuide = !showSimklGuide },
                                                shape = RoundedCornerShape(8.dp),
                                                containerColor = Color.Transparent,
                                                focusedContainerColor = Color.White,
                                            ) { focused ->
                                                Text(
                                                    text = if (showSimklGuide) {
                                                        strings.settingsSimklHideGuide
                                                    } else {
                                                        strings.settingsSimklShowGuide
                                                    },
                                                    color = if (focused) CouchColors.BgVoid else CouchColors.TextPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            TvTextField(
                                                value = simklClientIdInput,
                                                onValueChange = { simklClientIdInput = it },
                                                placeholder = strings.settingsSimklClientIdPlaceholder,
                                                isPassword = false,
                                                modifier = Modifier.weight(1f),
                                            )
                                            TvActionButton(
                                                label = strings.adminSaveBtn,
                                                compact = true,
                                                onClick = { onSaveSimklClientId(simklClientIdInput) },
                                            )
                                            if (!simkl.connected && !simklAuthUi.polling) {
                                                TvActionButton(
                                                    label = strings.settingsSimklGetPinBtn,
                                                    primary = true,
                                                    compact = true,
                                                    onClick = {
                                                        if (simklClientIdInput.isBlank()) showSimklGuide = true
                                                        onStartSimklSignIn(simklClientIdInput)
                                                    },
                                                )
                                            }
                                        }
                                    }

                                    // PIN Authorization Card with scannable QR code (shown right under Client ID so it needs zero scrolling)
                                    SimklPinAuthorizationCard(
                                        simklAuthUi = simklAuthUi,
                                        accentColor = CouchColors.TextPrimary,
                                        onRegenerate = { onStartSimklSignIn(simklClientIdInput) },
                                        onCancel = onCancelSimklSignIn,
                                        onNotifyStatus = onNotifyStatus,
                                    )

                                    if (showSimklGuide && !simkl.connected && !simklAuthUi.polling) {
                                        SimklSetupGuideCard(
                                            compact = true,
                                            onNotifyStatus = onNotifyStatus,
                                        )
                                    }

                                    if (simkl.connected) {
                                        HorizontalDivider(color = Color(0x12FFFFFF))
                                        CineLiteSettingRow(
                                            title = strings.settingsWatchCompletionTitle,
                                            subtitle = strings.settingsWatchCompletionDesc,
                                        ) {
                                            TvToggleSwitch(
                                                checked = simkl.enabled,
                                                onCheckedChange = onSetSimklEnabled,
                                                accentHex = prefs.accentColorHex,
                                            )
                                        }
                                        CineLiteSettingRow(
                                            title = strings.settingsPromptThresholdTitle,
                                            subtitle = strings.settingsPromptThresholdDesc,
                                        ) {
                                            SegmentedPillRow(
                                                options = listOf(80 to "80%", 85 to "85%", 90 to "90%", 95 to "95%"),
                                                selected = simkl.thresholdPct,
                                                onSelect = { onUpdateSimklPrefs(simkl.autoMark, it, simkl.autoDismissSec) },
                                            )
                                        }
                                    }

                                    // Simkl Lists / Hidden Lists management section
                                    HorizontalDivider(color = Color(0x14FFFFFF))
                                    val combinedLists = remember(simklCustomLists, prefs.addedSimklLists) {
                                        val byId = LinkedHashMap<Long, SimklCustomList>()
                                        for (l in simklCustomLists) byId[l.id] = l
                                        for (ref in prefs.addedSimklLists) {
                                            if (!byId.containsKey(ref.listId)) {
                                                byId[ref.listId] = SimklCustomList(
                                                    id = ref.listId,
                                                    name = ref.title.ifBlank { "Simkl List #${ref.listId}" },
                                                    sourceUrl = ref.sourceUrl,
                                                    isManuallyAdded = true,
                                                )
                                            }
                                        }
                                        byId.values.sortedBy { it.name.lowercase() }
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .groupedSurface(RoundedCornerShape(14.dp), Color(0xFF242224))
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                            ) {
                                                Text(
                                                    text = strings.settingsSimklListsTitle,
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = Color.White,
                                                )
                                                Text(
                                                    text = strings.settingsSimklListsDesc,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = CouchColors.TextSecondary,
                                                )
                                            }
                                            TvActionButton(
                                                label = strings.librarySyncBtn,
                                                leadingIcon = Icons.Rounded.Refresh,
                                                compact = true,
                                                onClick = onRefreshSimklLists,
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            TvTextField(
                                                value = simklListDraft,
                                                onValueChange = {
                                                    simklListDraft = it
                                                    simklListError = ""
                                                },
                                                placeholder = strings.addSimklListPlaceholder,
                                                modifier = Modifier.weight(1f),
                                            )
                                            TvActionButton(
                                                label = if (simklListAdding) strings.addingSimklListBtn else strings.addSimklListBtn,
                                                primary = true,
                                                compact = true,
                                                onClick = {
                                                    if (simklListAdding || simklListDraft.isBlank()) return@TvActionButton
                                                    simklListAdding = true
                                                    simklListError = ""
                                                    scope.launch {
                                                        val res = onAddSimklList(simklListDraft)
                                                        simklListAdding = false
                                                        if (res.list != null) {
                                                            simklListDraft = ""
                                                        } else {
                                                            simklListError = res.errorMessage.ifBlank { "Could not load Simkl list." }
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                        if (simklListError.isNotBlank()) {
                                            Text(
                                                text = simklListError,
                                                color = CouchColors.DangerCoral,
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        }
                                        if (combinedLists.isEmpty()) {
                                            Text(
                                                text = strings.settingsSimklListsEmpty,
                                                color = CouchColors.TextMuted,
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        } else {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                combinedLists.forEach { list ->
                                                    val isHidden = list.id in prefs.hiddenSimklListIds
                                                    val count = maxOf(list.itemsCount, list.items.size)
                                                    val countUnit = if (count == 1) strings.listTitlesCountSingular else strings.listTitlesCountPlural
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(Color(0xFF18171B))
                                                            .border(1.dp, Color(0x16FFFFFF), RoundedCornerShape(10.dp))
                                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                            ) {
                                                                Text(
                                                                    text = list.name,
                                                                    color = if (isHidden) CouchColors.TextMuted else Color.White,
                                                                    fontSize = 13.5.sp,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    maxLines = 1,
                                                                )
                                                                if (isHidden) {
                                                                    AndromedaTag(
                                                                        text = strings.listHiddenBadge,
                                                                        tone = AndromedaTagTone.CHARCOAL,
                                                                        mark = AndromedaTagMark.EYE_OFF,
                                                                        compact = true,
                                                                        tilted = false,
                                                                    )
                                                                }
                                                            }
                                                            Text(
                                                                text = "$count $countUnit" + if (list.authorName.isNotBlank()) " · ${list.authorName}" else "",
                                                                color = CouchColors.TextSecondary,
                                                                fontSize = 11.5.sp,
                                                            )
                                                        }
                                                        TvActionButton(
                                                            label = if (isHidden) strings.unhideListAction else strings.hideListAction,
                                                            leadingIcon = if (isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                                            compact = true,
                                                            onClick = { onSetSimklListHidden(list.id, !isHidden) },
                                                        )
                                                        if (list.isManuallyAdded) {
                                                            TvActionButton(
                                                                label = strings.adminRemoveBtn,
                                                                leadingIcon = Icons.Rounded.DeleteOutline,
                                                                compact = true,
                                                                onClick = { onRemoveAddedSimklList(list.id) },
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

                        SettingsTab.PLAYER -> {
                            item {
                                Text(
                                    text = strings.settingsPlayer,
                                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp),
                                    color = Color.White,
                                )
                            }
                            item { HorizontalDivider(color = Color(0x14FFFFFF)) }

                            item {
                                CineLiteSettingRow(
                                    title = strings.suggestionsWhenPaused,
                                    subtitle = strings.suggestionsWhenPausedDesc,
                                ) {
                                    TvToggleSwitch(
                                        checked = playerSettings.suggestionsWhenPaused,
                                        onCheckedChange = {
                                            onUpdatePlayerSettings(playerSettings.copy(suggestionsWhenPaused = it))
                                        },
                                        accentHex = prefs.accentColorHex,
                                    )
                                }
                            }
                            item { HorizontalDivider(color = Color(0x12FFFFFF)) }

                            item {
                                CineLiteSettingRow(
                                    title = strings.playerOneLineSubtitles,
                                    subtitle = strings.playerOneLineSubtitlesDesc,
                                ) {
                                    TvToggleSwitch(
                                        checked = playerSettings.subtitleStyle.oneLineSubtitles,
                                        onCheckedChange = { enabled ->
                                            onUpdatePlayerSettings(
                                                playerSettings.copy(
                                                    subtitleStyle = playerSettings.subtitleStyle.copy(oneLineSubtitles = enabled),
                                                ),
                                            )
                                        },
                                        accentHex = prefs.accentColorHex,
                                    )
                                }
                            }
                            item { HorizontalDivider(color = Color(0x12FFFFFF)) }

                            item {
                                CineLiteSettingRow(
                                    title = strings.settingsPauseCastStripTv,
                                    subtitle = strings.settingsPauseCastStripTvDesc,
                                ) {
                                    TvToggleSwitch(
                                        checked = playerSettings.showPauseCastStripOnTv,
                                        onCheckedChange = { enabled ->
                                            onUpdatePlayerSettings(playerSettings.copy(showPauseCastStripOnTv = enabled))
                                        },
                                        accentHex = prefs.accentColorHex,
                                    )
                                }
                            }
                            item { HorizontalDivider(color = Color(0x12FFFFFF)) }

                            item {
                                CineLiteSettingRow(
                                    title = strings.contentLanguageLabel,
                                ) {
                                    SegmentedPillRow(
                                        options = listOf("en" to "English", "fr" to "Français"),
                                        selected = prefs.contentLanguage,
                                        onSelect = { lang ->
                                            val iso3 = if (lang == "fr") "fre" else "eng"
                                            onUpdatePreferences(prefs.copy(contentLanguage = lang))
                                            onUpdatePlayerSettings(
                                                playerSettings.copy(
                                                    preferredAudioLang = iso3,
                                                    preferredSubLang = iso3,
                                                ),
                                            )
                                        },
                                    )
                                }
                            }
                            item { HorizontalDivider(color = Color(0x12FFFFFF)) }

                            item {
                                CineLiteSettingRow(
                                    title = strings.settingsDefaultStreamQuality,
                                    subtitle = strings.settingsDefaultStreamQualityDesc,
                                ) {
                                    SegmentedPillRow(
                                        options = listOf(
                                            "Auto" to "Auto",
                                            "4K" to "4K",
                                            "1080p" to "1080p",
                                            "720p" to "720p",
                                            "480p" to "480p",
                                        ),
                                        selected = playerSettings.preferredQuality.ifBlank { "Auto" },
                                        onSelect = { q ->
                                            onUpdatePlayerSettings(playerSettings.copy(preferredQuality = q))
                                        },
                                    )
                                }
                            }
                            item { HorizontalDivider(color = Color(0x12FFFFFF)) }

                            // Accent Colour (CineLite 06-settings-player.png: 8 swatches + custom hex)
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = strings.accentColour,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                    )
                                    Text(
                                        text = strings.accentColourDesc,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = CouchColors.TextSecondary,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        PLAYER_ACCENT_SWATCHES.forEach { hex ->
                                            val selected = playerSettings.accentColorHex.equals(hex, ignoreCase = true)
                                            val swatchColor = parseHexColor(hex)
                                            FocusableSurface(
                                                onClick = {
                                                    accentHexDraft = hex
                                                    onUpdatePlayerSettings(playerSettings.copy(accentColorHex = hex))
                                                },
                                                modifier = Modifier.size(34.dp),
                                                shape = CircleShape,
                                                containerColor = swatchColor,
                                                focusedContainerColor = swatchColor,
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (selected) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        tint = if (hex.equals("#FFFFFF", true)) CouchColors.BgVoid else Color.White,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        TvTextField(
                                            value = accentHexDraft,
                                            onValueChange = { raw ->
                                                accentHexDraft = raw
                                                val clean = raw.trim()
                                                if (Regex("^#[0-9A-Fa-f]{6}$").matches(clean)) {
                                                    onUpdatePlayerSettings(playerSettings.copy(accentColorHex = clean.uppercase()))
                                                }
                                            },
                                            placeholder = "#E50914",
                                            modifier = Modifier.width(126.dp),
                                        )
                                    }
                                }
                            }
                            item { HorizontalDivider(color = Color(0x12FFFFFF)) }

                            item {
                                CineLiteSettingRow(
                                    title = strings.settingsAutoPlayNextTitle,
                                    subtitle = strings.settingsAutoPlayNextDesc,
                                ) {
                                    TvToggleSwitch(
                                        checked = playerSettings.autoPlayNext,
                                        onCheckedChange = {
                                            onUpdatePlayerSettings(playerSettings.copy(autoPlayNext = it))
                                        },
                                        accentHex = prefs.accentColorHex,
                                    )
                                }
                            }
                        }

                        SettingsTab.FEEDBACK -> {
                            userFeedbackSettingsItems(
                                strings = strings,
                                isTv = isTv,
                                diagnosticsLabel = feedbackDiagnosticsLabel,
                                submitting = feedbackSubmitting,
                                onSubmitFeedback = onSubmitFeedback,
                            )
                        }

                        SettingsTab.ADMIN -> {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = strings.settingsAdmin,
                                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp),
                                            color = Color.White,
                                        )
                                        Text(
                                            text = strings.adminSubtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = CouchColors.TextSecondary,
                                        )
                                    }
                                    if (adminUi.signedIn) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TvActionButton(
                                                label = if (adminUi.loading) strings.adminRefreshingBtn else strings.adminRefreshBtn,
                                                leadingIcon = Icons.Rounded.Refresh,
                                                compact = true,
                                                onClick = onAdminRefresh,
                                            )
                                            TvActionButton(
                                                label = strings.adminDisconnectBtn,
                                                compact = true,
                                                onClick = onAdminSignOut,
                                            )
                                        }
                                    }
                                }
                            }
                            item { HorizontalDivider(color = Color(0x14FFFFFF)) }

                            if (!adminUi.signedIn) {
                                item {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .groupedSurface(RoundedCornerShape(16.dp), Color(0xFF242224))
                                            .padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text(strings.adminSignInTitle, style = MaterialTheme.typography.titleLarge, color = Color.White)
                                        TvTextField(
                                            value = adminServerUrlDraft,
                                            onValueChange = { adminServerUrlDraft = it },
                                            placeholder = "https://andromeda-cloud.andromeda-cinema.workers.dev",
                                        )
                                        TvTextField(
                                            value = adminPasscodeDraft,
                                            onValueChange = { adminPasscodeDraft = it },
                                            placeholder = strings.adminPasswordPlaceholder,
                                            isPassword = true,
                                        )
                                        if (adminUi.errorMessage.isNotBlank()) {
                                            Text(adminUi.errorMessage, color = CouchColors.DangerCoral, fontSize = 13.sp)
                                        }
                                        TvActionButton(
                                            label = if (adminUi.loading) strings.adminSigningInBtn else strings.adminSignInBtn,
                                            leadingIcon = Icons.Rounded.AdminPanelSettings,
                                            primary = true,
                                            onClick = {
                                                if (!adminUi.loading) {
                                                    onAdminLogin(adminServerUrlDraft, adminPasscodeDraft)
                                                    adminPasscodeDraft = ""
                                                }
                                            },
                                        )
                                    }
                                }
                            } else {
                                if (adminUi.errorMessage.isNotBlank()) {
                                    item { Text(adminUi.errorMessage, color = CouchColors.DangerCoral, fontSize = 13.sp) }
                                }
                                if (adminUi.statusMessage.isNotBlank()) {
                                    item { Text(adminUi.statusMessage, color = CouchColors.WatchedEmerald, fontSize = 13.sp) }
                                }

                                // Admin Sub-Navigation: Overview | Users & Permissions | Announcements | Feedback & Reports
                                item(key = "admin_subtabs") {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        TvActionButton(
                                            label = strings.adminSubtabOverview,
                                            primary = adminSubTab == AdminSubTab.OVERVIEW,
                                            compact = true,
                                            onClick = { adminSubTab = AdminSubTab.OVERVIEW },
                                        )
                                        val usersLabel = if (adminUi.pendingRequests.isNotEmpty()) {
                                            "${strings.adminSubtabUsers} (${adminUi.pendingRequests.size})"
                                        } else {
                                            strings.adminSubtabUsers
                                        }
                                        TvActionButton(
                                            label = usersLabel,
                                            primary = adminSubTab == AdminSubTab.USERS,
                                            compact = true,
                                            onClick = { adminSubTab = AdminSubTab.USERS },
                                        )
                                        TvActionButton(
                                            label = strings.adminSubtabAnnouncements,
                                            primary = adminSubTab == AdminSubTab.ANNOUNCEMENTS,
                                            compact = true,
                                            onClick = { adminSubTab = AdminSubTab.ANNOUNCEMENTS },
                                        )
                                        val fbTabLabel = if (adminUi.feedbackUnreadCount > 0) {
                                            "${strings.adminSubtabFeedback} (${adminUi.feedbackUnreadCount})"
                                        } else {
                                            strings.adminSubtabFeedback
                                        }
                                        TvActionButton(
                                            label = fbTabLabel,
                                            primary = adminSubTab == AdminSubTab.FEEDBACK,
                                            compact = true,
                                            onClick = {
                                                adminSubTab = AdminSubTab.FEEDBACK
                                                onAdminLoadFeedback(adminUi.feedbackFilterStatus, adminUi.feedbackUnreadOnly)
                                            },
                                        )
                                    }
                                }

                                when (adminSubTab) {
                                    AdminSubTab.FEEDBACK -> {
                                        adminFeedbackInboxItems(
                                            adminUi = adminUi,
                                            strings = strings,
                                            isTv = isTv,
                                            onFilterChange = { status, unreadOnly ->
                                                onAdminLoadFeedback(status, unreadOnly)
                                            },
                                            onRefresh = {
                                                onAdminLoadFeedback(adminUi.feedbackFilterStatus, adminUi.feedbackUnreadOnly)
                                            },
                                            onUpdateReport = onAdminUpdateFeedback,
                                            onDeleteReport = onAdminDeleteFeedback,
                                        )
                                    }

                                    AdminSubTab.ANNOUNCEMENTS -> {
                                        item(key = "admin_announcements_compose") {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .groupedSurface(RoundedCornerShape(16.dp), CouchColors.SurfaceDark)
                                                    .padding(20.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Icon(Icons.Rounded.Campaign, null, tint = accent.primary, modifier = Modifier.size(20.dp))
                                                    Text(
                                                        text = strings.adminAnnouncementsTitle,
                                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                        color = Color.White,
                                                    )
                                                }
                                                Text(
                                                    text = strings.adminAnnouncementsSubtitle,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = CouchColors.TextSecondary,
                                                )
                                                TvTextField(
                                                    value = adminAnnTitleDraft,
                                                    onValueChange = { adminAnnTitleDraft = it },
                                                    placeholder = strings.adminAnnouncementTitlePlaceholder,
                                                )
                                                TvTextField(
                                                    value = adminAnnMessageDraft,
                                                    onValueChange = { adminAnnMessageDraft = it },
                                                    placeholder = strings.adminAnnouncementMessagePlaceholder,
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.End,
                                                ) {
                                                    TvActionButton(
                                                        label = strings.adminAnnouncementSendBtn,
                                                        leadingIcon = Icons.Rounded.Campaign,
                                                        primary = true,
                                                        compact = true,
                                                        onClick = {
                                                            val t = adminAnnTitleDraft.trim()
                                                            val m = adminAnnMessageDraft.trim()
                                                            if (t.isNotBlank() && m.isNotBlank() && !adminUi.announcementsLoading) {
                                                                onAdminSendAnnouncement(t, m)
                                                                adminAnnTitleDraft = ""
                                                                adminAnnMessageDraft = ""
                                                            }
                                                        },
                                                    )
                                                }
                                            }
                                        }

                                        item(key = "admin_announcements_list") {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .groupedSurface(RoundedCornerShape(16.dp), CouchColors.SurfaceDark)
                                                    .padding(20.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                if (adminUi.announcements.isEmpty()) {
                                                    Text(
                                                        text = strings.adminAnnouncementsEmpty,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = CouchColors.TextMuted,
                                                    )
                                                } else {
                                                    adminUi.announcements.forEach { ann ->
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clip(RoundedCornerShape(12.dp))
                                                                .background(CouchColors.BgDeep)
                                                                .border(1.dp, Color(0x16FFFFFF), RoundedCornerShape(12.dp))
                                                                .padding(14.dp),
                                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                        ) {
                                                            Column(
                                                                modifier = Modifier.weight(1f),
                                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                                            ) {
                                                                Text(
                                                                    text = ann.title,
                                                                    color = Color.White,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    fontSize = 14.sp,
                                                                )
                                                                Text(
                                                                    text = ann.message,
                                                                    color = CouchColors.TextSecondary,
                                                                    fontSize = 12.5.sp,
                                                                )
                                                                if (ann.createdAt > 0L) {
                                                                    Text(
                                                                        text = formatEpochDateTime(ann.createdAt, strings.isFrench),
                                                                        color = CouchColors.TextMuted,
                                                                        fontSize = 11.sp,
                                                                    )
                                                                }
                                                            }
                                                            TvActionButton(
                                                                label = strings.adminDeleteBtn,
                                                                compact = true,
                                                                onClick = { onAdminDeleteAnnouncement(ann.id) },
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        item(key = "admin_hidden_titles") {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .groupedSurface(RoundedCornerShape(16.dp), CouchColors.SurfaceDark)
                                                    .padding(20.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Icon(Icons.Rounded.VisibilityOff, null, tint = accent.primary, modifier = Modifier.size(20.dp))
                                                    Text(
                                                        text = strings.adminHiddenTitlesTitle,
                                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                        color = Color.White,
                                                    )
                                                }
                                                Text(
                                                    text = strings.adminHiddenTitlesSubtitle,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = CouchColors.TextSecondary,
                                                )
                                                TvTextField(
                                                    value = adminHiddenTitleDraft,
                                                    onValueChange = { adminHiddenTitleDraft = it },
                                                    placeholder = strings.adminHiddenTitlePlaceholder,
                                                )
                                                TvTextField(
                                                    value = adminHiddenIdDraft,
                                                    onValueChange = { adminHiddenIdDraft = it },
                                                    placeholder = strings.adminHiddenTmdbPlaceholder,
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.End,
                                                ) {
                                                    TvActionButton(
                                                        label = strings.adminHiddenAddBtn,
                                                        leadingIcon = Icons.Rounded.VisibilityOff,
                                                        primary = true,
                                                        compact = true,
                                                        onClick = {
                                                            val t = adminHiddenTitleDraft.trim()
                                                            val id = adminHiddenIdDraft.trim()
                                                            if ((t.isNotBlank() || id.isNotBlank()) && !adminUi.hiddenTitlesLoading) {
                                                                onAdminAddHiddenTitle(t, id)
                                                                adminHiddenTitleDraft = ""
                                                                adminHiddenIdDraft = ""
                                                            }
                                                        },
                                                    )
                                                }
                                                if (adminUi.hiddenTitles.isEmpty()) {
                                                    Text(
                                                        text = strings.adminHiddenTitlesEmpty,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = CouchColors.TextMuted,
                                                    )
                                                } else {
                                                    adminUi.hiddenTitles.forEach { rule ->
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clip(RoundedCornerShape(12.dp))
                                                                .background(CouchColors.BgDeep)
                                                                .border(1.dp, Color(0x16FFFFFF), RoundedCornerShape(12.dp))
                                                                .padding(14.dp),
                                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                        ) {
                                                            Column(
                                                                modifier = Modifier.weight(1f),
                                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                                            ) {
                                                                Text(
                                                                    text = rule.title.ifBlank {
                                                                        rule.imdbId.ifBlank { "TMDB ${rule.tmdbId}" }
                                                                    },
                                                                    color = Color.White,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    fontSize = 14.sp,
                                                                )
                                                                val meta = listOfNotNull(
                                                                    rule.tmdbId.takeIf { it.isNotBlank() }?.let { "TMDB $it" },
                                                                    rule.imdbId.takeIf { it.isNotBlank() },
                                                                ).joinToString(" · ")
                                                                if (meta.isNotBlank()) {
                                                                    Text(
                                                                        text = meta,
                                                                        color = CouchColors.TextMuted,
                                                                        fontSize = 11.5.sp,
                                                                    )
                                                                }
                                                            }
                                                            TvActionButton(
                                                                label = strings.adminDeleteBtn,
                                                                compact = true,
                                                                onClick = { onAdminDeleteHiddenTitle(rule.id) },
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    AdminSubTab.USERS -> {
                                        // ── Users & Permissions (Pending Requests, Create User, Rename, Watch Party Host) ──
                                        item {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .groupedSurface(RoundedCornerShape(16.dp), CouchColors.SurfaceDark)
                                                    .padding(20.dp),
                                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Icon(Icons.Rounded.PersonAdd, null, tint = accent.primary, modifier = Modifier.size(18.dp))
                                                    Text(strings.adminUsersTitle, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                                                }

                                                // Pending Code Requests Inbox
                                                if (adminUi.pendingRequests.isNotEmpty()) {
                                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Text(
                                                            "${strings.adminPendingRequests} (${adminUi.pendingRequests.size})",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = CouchColors.TextPrimary,
                                                        )
                                                        adminUi.pendingRequests.forEach { req ->
                                                            Row(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .clip(RoundedCornerShape(12.dp))
                                                                    .background(CouchColors.BgDeep)
                                                                    .padding(12.dp),
                                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                                verticalAlignment = Alignment.CenterVertically,
                                                            ) {
                                                                Column(modifier = Modifier.weight(1f)) {
                                                                    Text(req.requesterName, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                                                    Text(
                                                                        "${if (req.requestType == "returning") strings.adminRequestReturning else strings.adminRequestNew} · ${formatEpochDateTime(req.createdAt, strings.isFrench)}",
                                                                        color = CouchColors.TextMuted,
                                                                        fontSize = 12.sp,
                                                                    )
                                                                }
                                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                                    TvActionButton(
                                                                        label = strings.adminApproveBtn,
                                                                        primary = true,
                                                                        compact = true,
                                                                        onClick = { onAdminApproveRequest(req.id, req.requesterName) },
                                                                    )
                                                                    TvActionButton(
                                                                        label = strings.adminDeclineBtn,
                                                                        compact = true,
                                                                        onClick = { onAdminDeclineRequest(req.id) },
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }

                                                // Create New Viewer Account
                                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    TvTextField(
                                                        value = adminNewUsername,
                                                        onValueChange = { adminNewUsername = it },
                                                        placeholder = strings.adminNewUserPlaceholder,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    TvActionButton(
                                                        label = strings.adminCreateCodeBtn,
                                                        primary = true,
                                                        compact = true,
                                                        onClick = {
                                                            if (adminNewUsername.isNotBlank()) {
                                                                onAdminCreateUser(adminNewUsername, adminNewUserColor)
                                                                adminNewUsername = ""
                                                            }
                                                        },
                                                    )
                                                }

                                                adminUi.latestGeneratedCode?.let { code ->
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .background(Color(0x1F30D158))
                                                            .padding(14.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        Column {
                                                            Text("${strings.adminAccessCodeFor} ${adminUi.latestGeneratedForUsername.orEmpty()}", color = CouchColors.WatchedEmerald, fontSize = 12.sp)
                                                            Text(code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Color.White)
                                                        }
                                                        TvActionButton(
                                                            label = strings.adminCopyBtn,
                                                            leadingIcon = Icons.Rounded.ContentCopy,
                                                            compact = true,
                                                            onClick = {
                                                                clipboardManager.setText(AnnotatedString(code))
                                                                onNotifyStatus("${strings.adminCopiedToast} $code")
                                                            },
                                                        )
                                                    }
                                                }

                                                // Phone Alerts Quick Strip
                                                if (adminUi.notifications.phoneSetupUrl.isNotBlank()) {
                                                    val devCount = adminUi.notifications.subscribedCount
                                                    val devWord = if (devCount == 1) strings.adminDeviceSingular else strings.adminDevicePlural
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .background(CouchColors.BgDeep)
                                                            .padding(12.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            Icon(Icons.Rounded.NotificationsActive, null, tint = accent.primary, modifier = Modifier.size(16.dp))
                                                            Text(
                                                                text = "${strings.adminPhoneAlerts} ($devCount $devWord)",
                                                                color = Color.White,
                                                                fontSize = 13.sp,
                                                            )
                                                        }
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            TvActionButton(
                                                                label = strings.adminCopyLinkBtn,
                                                                compact = true,
                                                                onClick = {
                                                                    clipboardManager.setText(AnnotatedString(adminUi.notifications.phoneSetupUrl))
                                                                    onNotifyStatus(strings.adminPhoneLinkCopiedToast)
                                                                },
                                                            )
                                                            if (adminUi.notifications.enabled) {
                                                                TvActionButton(strings.adminTestBtn, compact = true, onClick = onAdminSendTestPhoneAlert)
                                                            }
                                                        }
                                                    }
                                                }

                                                // Managed Users List
                                                if (adminUi.users.isNotEmpty()) {
                                                    HorizontalDivider(color = Color(0x12FFFFFF))
                                                    adminUi.users.forEach { user ->
                                                        AdminManagedUserRow(
                                                            user = user,
                                                            accentHex = prefs.accentColorHex,
                                                            onCopyCode = { code ->
                                                                clipboardManager.setText(AnnotatedString(code))
                                                                onNotifyStatus("${strings.adminCopiedToast} $code")
                                                            },
                                                            onRename = { newName -> onAdminRenameUser(user.id, newName) },
                                                            onToggleCanHostWatchParty = { canHost ->
                                                                onAdminSetUserCanHostWatchParty(user.id, canHost)
                                                            },
                                                            onGenerateNewCode = { onAdminGenerateNewCode(user.id, user.username) },
                                                            onToggleRevoked = { onAdminSetUserRevoked(user.id, user.status == "active") },
                                                            onDelete = { onAdminDeleteUser(user.id, user.username) },
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    AdminSubTab.OVERVIEW -> {
                                        // ── 0. Compact Overview Summary Cards ─────────────────────────────
                                        item(key = "admin_overview_kpis") {
                                            val totalUsers = adminUi.users.size
                                            val activeUsers = adminUi.users.count { it.status == "active" }
                                            val watchPartyHosts = adminUi.users.count { it.canHostWatchParty } + 1 // +1 for Admin
                                            val openReports = adminUi.feedbackOpenCount
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                AdminKpiCard(
                                                    label = strings.adminOverviewTotalUsers,
                                                    value = totalUsers.toString(),
                                                    accentColor = accent.primary,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                AdminKpiCard(
                                                    label = strings.adminOverviewActiveUsers,
                                                    value = activeUsers.toString(),
                                                    accentColor = CouchColors.WatchedEmerald,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                AdminKpiCard(
                                                    label = strings.adminOverviewWatchPartyHosts,
                                                    value = watchPartyHosts.toString(),
                                                    accentColor = accent.primary,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                AdminKpiCard(
                                                    label = strings.adminOverviewOpenReports,
                                                    value = openReports.toString(),
                                                    accentColor = if (openReports > 0) CouchColors.TextPrimary else CouchColors.WatchedEmerald,
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }

                                        // ── 1. TorBox API Key ─────────────────────────────────────────────────
                                        item {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .groupedSurface(RoundedCornerShape(16.dp), CouchColors.SurfaceDark)
                                                    .padding(20.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(Icons.Rounded.Key, null, tint = CouchColors.TextPrimary, modifier = Modifier.size(18.dp))
                                                Text(strings.adminTorboxTitle, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                                            }
                                            StatusPill(
                                                label = if (adminUi.hasTorboxKey || hasActiveTorBox) strings.statusConnected else strings.adminNotSet,
                                                positive = adminUi.hasTorboxKey || hasActiveTorBox,
                                            )
                                        }
                                        Text(
                                            text = strings.adminTorboxDesc,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = CouchColors.TextSecondary,
                                        )
                                        val torboxConfigured = adminUi.hasTorboxKey || hasActiveTorBox
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            TvTextField(
                                                value = adminTorboxKeyDraft,
                                                onValueChange = { adminTorboxKeyDraft = it },
                                                placeholder = if (torboxConfigured) strings.adminTorboxPlaceholderReplace else strings.adminTorboxPlaceholderPaste,
                                                isPassword = true,
                                                hasSavedSecret = torboxConfigured,
                                                modifier = Modifier.weight(1f),
                                            )
                                            TvActionButton(
                                                label = strings.adminSaveBtn,
                                                primary = true,
                                                compact = true,
                                                onClick = {
                                                    val clean = adminTorboxKeyDraft.trim()
                                                    val isMasked = clean.isNotEmpty() && clean.all { it == '*' || it == '•' }
                                                    if (isMasked) {
                                                        adminTorboxKeyDraft = ""
                                                        onNotifyStatus(strings.adminTorboxKeptToast)
                                                        return@TvActionButton
                                                    }
                                                    if (clean.isNotBlank()) {
                                                        onConnectTorBox(clean, "TorBox")
                                                    }
                                                    onAdminSyncTorBoxKey(clean)
                                                    adminTorboxKeyDraft = ""
                                                },
                                            )
                                        }
                                        HorizontalDivider(color = Color(0x10FFFFFF))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(strings.adminTmdbTitle, fontSize = 12.5.sp, color = CouchColors.TextSecondary)
                                            StatusPill(label = if (adminUi.hasTmdbKey) strings.adminTmdbActive else strings.adminTmdbDefault, positive = adminUi.hasTmdbKey)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            TvTextField(
                                                value = adminTmdbKeyDraft,
                                                onValueChange = { adminTmdbKeyDraft = it },
                                                placeholder = if (adminUi.hasTmdbKey) strings.adminTmdbPlaceholderReplace else strings.adminTmdbPlaceholderPaste,
                                                isPassword = true,
                                                hasSavedSecret = adminUi.hasTmdbKey,
                                                modifier = Modifier.weight(1f),
                                            )
                                            TvActionButton(
                                                label = strings.adminSaveBtn,
                                                compact = true,
                                                onClick = {
                                                    val clean = adminTmdbKeyDraft.trim()
                                                    val isMasked = clean.isNotEmpty() && clean.all { it == '*' || it == '•' }
                                                    if (clean.isBlank() || isMasked) {
                                                        adminTmdbKeyDraft = ""
                                                        onNotifyStatus(
                                                            if (adminUi.hasTmdbKey) strings.adminTmdbKeptToast
                                                            else strings.adminTmdbEmptyToast,
                                                        )
                                                        return@TvActionButton
                                                    }
                                                    onAdminSaveTmdbKey(clean)
                                                    adminTmdbKeyDraft = ""
                                                },
                                            )
                                        }
                                    }
                                }

                                // ── 2. Live Sports Add-ons ────────────────────────────────────────────
                                item {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .groupedSurface(RoundedCornerShape(16.dp), Color(0xFF242224))
                                            .padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        val activeAddonsCount = adminUi.sportsAddons.count { it.enabled }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(Icons.Rounded.SportsHockey, null, tint = Color(0xFFFF4D6D), modifier = Modifier.size(18.dp))
                                                Text(
                                                    strings.adminSportsTitle,
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = Color.White,
                                                )
                                            }
                                            StatusPill(
                                                label = "$activeAddonsCount ${if (activeAddonsCount == 1) strings.adminActiveCountSingular else strings.adminActiveCountPlural}",
                                                positive = activeAddonsCount > 0,
                                            )
                                        }
                                        Text(
                                            text = strings.adminSportsDesc,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = CouchColors.TextSecondary,
                                        )

                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            TvTextField(
                                                value = adminSportsUrlDraft,
                                                onValueChange = { adminSportsUrlDraft = it },
                                                placeholder = strings.adminSportsUrlPlaceholder,
                                                modifier = Modifier.weight(1f),
                                            )
                                            TvActionButton(
                                                label = if (adminUi.sportsAddonVerifying) strings.adminCheckingBtn else strings.adminCheckBtn,
                                                compact = true,
                                                onClick = {
                                                    if (adminSportsUrlDraft.isNotBlank()) {
                                                        onAdminVerifySportsAddon(adminSportsUrlDraft)
                                                    }
                                                },
                                            )
                                            TvActionButton(
                                                label = strings.adminAddBtn,
                                                primary = true,
                                                compact = true,
                                                onClick = {
                                                    if (adminSportsUrlDraft.isNotBlank()) {
                                                        onAdminAddSportsAddon(adminSportsUrlDraft)
                                                        adminSportsUrlDraft = ""
                                                    }
                                                },
                                            )
                                        }

                                        // Add-on Validation Preview Card
                                        adminUi.sportsAddonPreview?.let { preview ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(CouchColors.BgDeep)
                                                    .border(1.dp, Color(0x2830D158), RoundedCornerShape(12.dp))
                                                    .padding(14.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                if (!preview.iconUrl.isNullOrBlank()) {
                                                    AsyncImage(
                                                        model = preview.iconUrl,
                                                        contentDescription = preview.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                                                    )
                                                } else {
                                                    Icon(Icons.Rounded.Extension, null, tint = CouchColors.WatchedEmerald, modifier = Modifier.size(30.dp))
                                                }
                                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                    Text(
                                                        text = "${preview.name} ${if (preview.version.isNotBlank()) "v${preview.version}" else ""}".trim(),
                                                        color = Color.White,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 14.sp,
                                                    )
                                                    if (preview.description.isNotBlank()) {
                                                        Text(preview.description, color = CouchColors.TextSecondary, fontSize = 12.sp, maxLines = 2)
                                                    }
                                                    val catLabel = if (preview.catalogCount == 1) strings.adminCatalogSingular else strings.adminCatalogPlural
                                                    Text(
                                                        text = "${strings.adminReadyLabel} · ${preview.catalogCount} $catLabel",
                                                        color = CouchColors.WatchedEmerald,
                                                        fontSize = 11.5.sp,
                                                    )
                                                }
                                            }
                                        }

                                        // Installed Sports Add-ons List
                                        if (adminUi.sportsAddons.isNotEmpty()) {
                                            HorizontalDivider(color = Color(0x12FFFFFF))
                                            adminUi.sportsAddons.forEach { addon ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(CouchColors.BgDeep)
                                                        .padding(14.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                ) {
                                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        ) {
                                                            Text(addon.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                                            if (addon.version.isNotBlank()) {
                                                                Text("v${addon.version}", color = CouchColors.TextMuted, fontSize = 11.5.sp)
                                                            }
                                                        }
                                                        Text(addon.manifestUrl, color = CouchColors.TextMuted, fontSize = 11.5.sp, maxLines = 1)
                                                    }
                                                    TvToggleSwitch(
                                                        checked = addon.enabled,
                                                        onCheckedChange = { onAdminToggleSportsAddon(addon.id, it) },
                                                        accentHex = prefs.accentColorHex,
                                                    )
                                                    TvActionButton(
                                                        label = strings.adminRefreshBtn,
                                                        compact = true,
                                                        onClick = { onAdminRefreshSportsAddon(addon.id) },
                                                    )
                                                    TvActionButton(
                                                        label = strings.adminRemoveBtn,
                                                        compact = true,
                                                        onClick = { onAdminDeleteSportsAddon(addon.id) },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // ── 4. Stream Routing ─────────────────────────────────────────────────
                                item {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .groupedSurface(RoundedCornerShape(16.dp), CouchColors.SurfaceDark)
                                            .padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(Icons.Rounded.Security, null, tint = CouchColors.WatchedEmerald, modifier = Modifier.size(18.dp))
                                                Text(
                                                    strings.adminStreamRoutingTitle,
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = Color.White,
                                                )
                                            }
                                            StatusPill(
                                                label = if (adminUi.streamRoutingMode == "proxied") strings.adminRoutingProxy else strings.adminRoutingDirect,
                                                positive = adminUi.streamRoutingMode == "proxied",
                                            )
                                        }
                                        CineLiteSettingRow(
                                            title = strings.adminStreamModeLabel,
                                            subtitle = if (adminUi.streamRoutingMode == "proxied") {
                                                strings.adminRoutingProxyDesc
                                            } else {
                                                strings.adminRoutingDirectDesc
                                            },
                                        ) {
                                            SegmentedPillRow(
                                                options = listOf(
                                                    "direct" to strings.adminRoutingDirect,
                                                    "proxied" to strings.adminRoutingProxy,
                                                ),
                                                selected = adminUi.streamRoutingMode,
                                                onSelect = { onAdminSetStreamRoutingMode(it) },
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
                }
            }
        }

        // Character Avatar Picker Modal (focus-trapped; restores focus to Change Avatar button)
        if (showAvatarPicker) {
            CharacterAvatarPickerModal(
                profileName = profileState.profile.name,
                currentAvatarId = profileState.profile.avatarId,
                onSave = { selectedAvatarId ->
                    showAvatarPicker = false
                    onUpdateProfileAvatar(profileState.profile.id, selectedAvatarId)
                },
                onDismiss = { showAvatarPicker = false },
                returnFocusRequester = changeAvatarBtnFocus,
            )
        }

        // Confirmation Dialog for Reset All Settings (focus-trapped; restores focus to Reset button)
        if (showResetConfirm) {
            TvDialogWrapper(
                onDismissRequest = { showResetConfirm = false },
                overlayId = "settings_reset_confirm",
                returnFocusRequester = resetBtnFocus,
            ) {
                val cancelFocus = remember { FocusRequester() }
                TvModalFocusEffect(cancelFocus)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x99000000))
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 460.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(CouchColors.SurfaceDark)
                            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(20.dp))
                            .padding(26.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(strings.resetConfirmTitle, style = MaterialTheme.typography.titleLarge, color = Color.White)
                        Text(strings.resetConfirmBody, style = MaterialTheme.typography.bodyMedium, color = CouchColors.TextSecondary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        ) {
                            TvActionButton(
                                label = strings.cancelBtn,
                                compact = true,
                                onClick = { showResetConfirm = false },
                                modifier = Modifier.focusRequester(cancelFocus),
                            )
                            TvActionButton(
                                label = strings.resetBtn,
                                primary = true,
                                compact = true,
                                onClick = {
                                    showResetConfirm = false
                                    onResetAllSettings()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CineLiteSettingRow(
    title: String,
    subtitle: String? = null,
    control: @Composable () -> Unit,
) {
    val isTv = LocalIsTvDevice.current
    val leftExit = LocalSettingsLeftExitFocus.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
                color = Color.White,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CouchColors.TextSecondary,
                )
            }
        }
        Box(
            modifier = Modifier
                .focusGroup()
                .focusProperties {
                    if (isTv && leftExit != null) {
                        exit = { dir ->
                            if (dir == FocusDirection.Left) leftExit else FocusRequester.Default
                        }
                    }
                },
        ) {
            control()
        }
    }
}

@Composable
private fun ReorderArrowButton(
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    FocusableSurface(
        onClick = { if (enabled) onClick() },
        enabled = enabled,
        modifier = Modifier.size(34.dp),
        shape = CircleShape,
        containerColor = if (enabled) Color(0x18FFFFFF) else Color.Transparent,
        focusedContainerColor = Color.White,
        contentAlignment = Alignment.Center,
    ) { focused ->
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = when {
                !enabled -> Color(0x33FFFFFF)
                focused -> CouchColors.BgVoid
                else -> Color.White
            },
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun StatusPill(label: String, positive: Boolean) {
    AndromedaTag(
        text = label,
        tone = if (positive) AndromedaTagTone.EMERALD else AndromedaTagTone.CHARCOAL,
        mark = if (positive) AndromedaTagMark.CHECK else AndromedaTagMark.UNLINK,
        compact = true,
        tilted = false,
    )
}

@Composable
private fun AdminKpiCard(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(CouchColors.SurfaceDark)
            .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = value,
            color = accentColor,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            color = CouchColors.TextSecondary,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AdminManagedUserRow(
    user: AdminManagedUser,
    accentHex: String,
    onCopyCode: (String) -> Unit,
    onRename: (String) -> Unit,
    onToggleCanHostWatchParty: (Boolean) -> Unit,
    onGenerateNewCode: () -> Unit,
    onToggleRevoked: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val isActive = user.status == "active"
    var renaming by remember(user.id) { mutableStateOf(false) }
    var renameDraft by remember(user.id, user.username) { mutableStateOf(user.username) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CouchColors.BgDeep)
            .border(1.dp, Color(0x16FFFFFF), RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ProfileAvatarView(
                profile = UserProfile(
                    id = user.id,
                    name = user.username,
                    avatarId = user.avatarId,
                    avatarColorHex = user.avatarColorHex,
                    avatarImagePath = user.avatarImageUrl,
                ),
                size = 34.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(user.username, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    if (isActive) {
                        StatusPill(label = strings.adminStatusActive, positive = true)
                    } else {
                        AndromedaTag(
                            text = strings.adminStatusRevoked,
                            tone = AndromedaTagTone.RUBY,
                            mark = AndromedaTagMark.BAN,
                            compact = true,
                            tilted = false,
                        )
                    }
                    if (user.hasSimklConnected) {
                        StatusPill(label = "Simkl: ${user.simklUsername.ifBlank { "OK" }}", positive = true)
                    }
                }
                val codeText = user.activeCode?.let { "${strings.adminUnusedCode} $it" }
                    ?: user.lastCodeGeneratedAt?.let { "${strings.adminLastCode} ${formatEpochDateTime(it, strings.isFrench)}" }
                    ?: strings.adminNoCodeYet
                Text(codeText, color = CouchColors.TextMuted, fontSize = 11.5.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                user.activeCode?.let { code ->
                    TvActionButton(strings.adminCopyBtn, compact = true, onClick = { onCopyCode(code) })
                }
                TvActionButton(
                    label = strings.adminRenameBtn,
                    leadingIcon = Icons.Rounded.Edit,
                    compact = true,
                    onClick = {
                        renameDraft = user.username
                        renaming = !renaming
                    },
                )
                TvActionButton(strings.adminNewCodeBtn, compact = true, onClick = onGenerateNewCode)
                TvActionButton(
                    label = if (isActive) strings.adminRevokeBtn else strings.adminRestoreBtn,
                    compact = true,
                    onClick = onToggleRevoked,
                )
                TvActionButton(strings.adminDeleteBtn, compact = true, onClick = onDelete)
            }
        }

        // Per-user Watch Party Host permission row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(CouchColors.SurfaceDark)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = strings.adminCanHostWatchParty,
                color = CouchColors.TextSecondary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            )
            TvToggleSwitch(
                checked = user.canHostWatchParty,
                onCheckedChange = onToggleCanHostWatchParty,
                accentHex = accentHex,
            )
        }

        // Inline Admin Rename form
        if (renaming) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TvTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    placeholder = strings.adminRenamePlaceholder,
                    modifier = Modifier.weight(1f),
                )
                TvActionButton(
                    label = strings.adminSaveBtn,
                    primary = true,
                    compact = true,
                    onClick = {
                        val trimmed = renameDraft.trim()
                        if (trimmed.length in 3..24) {
                            onRename(trimmed)
                            renaming = false
                        }
                    },
                )
                TvActionButton(
                    label = strings.cancelBtn,
                    compact = true,
                    onClick = { renaming = false },
                )
            }
        }
    }
}

@Composable
private fun TvToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accentHex: String,
    modifier: Modifier = Modifier,
) {
    val accent = remember(accentHex) { AndromedaAccentPalette.fromHexOrId(accentHex) }
    dev.couchplay.shared.ui.components.InsetSwitch(
        checked, onCheckedChange, modifier, accent.primary, accent.onPrimary,
    )
}
