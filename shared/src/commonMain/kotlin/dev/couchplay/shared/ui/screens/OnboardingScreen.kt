package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.rounded.Groups
import dev.couchplay.shared.data.cloud.WatchPartyJoinResult
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.data.simkl.SimklAuthUiState
import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.model.ProfileAvatarCatalog
import dev.couchplay.shared.model.SimklProfileConfig
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.model.UserProfile
import dev.couchplay.shared.ui.OnboardingMode
import dev.couchplay.shared.ui.OnboardingUiState
import dev.couchplay.shared.ui.components.AndromedaEmblem
import dev.couchplay.shared.ui.components.CategoryThumbnailPicker
import dev.couchplay.shared.ui.components.CharacterAvatarPickerContent
import dev.couchplay.shared.ui.components.CrtWarpBackground
import dev.couchplay.shared.ui.components.FocusTrappedOverlay
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.ProfileAvatar
import dev.couchplay.shared.ui.components.ProfileAvatarView
import dev.couchplay.shared.ui.components.SegmentedPillRow
import dev.couchplay.shared.ui.components.SimklPinAuthorizationCard
import dev.couchplay.shared.ui.components.SimklSetupGuideCard
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.TvDialogWrapper
import dev.couchplay.shared.ui.components.TvModalFocusEffect
import dev.couchplay.shared.ui.components.groupedSurface
import dev.couchplay.shared.ui.components.liquidGlassSurface
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.delay

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun OnboardingScreen(
    uiState: OnboardingUiState,
    cloudBaseUrl: String,
    preferences: UserPreferences = UserPreferences(),
    savedProfiles: List<UserProfile> = emptyList(),
    onSelectSavedProfile: (UserProfile) -> Unit = {},
    simklConfig: SimklProfileConfig,
    simklAuthUi: SimklAuthUiState,
    companionUrl: String? = null,
    onStartCompanion: (() -> Unit)? = null,
    onStopCompanion: (() -> Unit)? = null,
    onSelectMode: (OnboardingMode) -> Unit,
    onSetRequestSheetOpen: (Boolean) -> Unit = {},
    onSubmitCodeRequest: (realName: String, mode: OnboardingMode, note: String, serverUrl: String) -> Unit = { _, _, _, _ -> },
    onRedeemCode: (code: String, mode: OnboardingMode, serverUrl: String) -> Unit,
    onAdminSignIn: (serverUrl: String, passcode: String) -> Unit,
    onCompleteAvatarStep: (avatarId: String) -> Unit = {},
    onUpdatePreferences: (UserPreferences) -> Unit = {},
    onContinueToSimklStep: () -> Unit = {},
    onConnectSimklWithKey: (clientId: String) -> Unit,
    onCancelSimklSignIn: () -> Unit,
    onJoinWatchPartyGuest: (roomCode: String, guestName: String, onResult: (WatchPartyJoinResult) -> Unit) -> Unit = { _, _, _ -> },
    onFinish: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTvDevice.current
    val accent = LocalAndromedaAccent.current
    var loginTabIsWatchParty by remember { mutableStateOf(false) }
    var wpRoomCodeDraft by remember { mutableStateOf("") }
    var wpGuestNameDraft by remember { mutableStateOf("") }
    var wpJoining by remember { mutableStateOf(false) }
    var wpError by remember { mutableStateOf<String?>(null) }
    val initialFocus = remember { FocusRequester() }
    val roleSelectorActiveFocus = remember { FocusRequester() }
    val firstFormFieldFocus = remember { FocusRequester() }
    val phoneBtnFocus = remember { FocusRequester() }
    var accessCode by remember { mutableStateOf("") }
    var serverUrlDraft by remember(cloudBaseUrl) { mutableStateOf(cloudBaseUrl) }
    var showServerUrlField by remember(cloudBaseUrl) { mutableStateOf(cloudBaseUrl.isBlank()) }
    var adminPasscode by remember { mutableStateOf("") }
    var requestRealName by remember { mutableStateOf("") }
    var requestNote by remember { mutableStateOf("") }
    var simklApiKey by remember { mutableStateOf("") }
    var showCompanionModal by remember { mutableStateOf(false) }
    var selectedOnboardingAvatarId by remember(uiState.activatedProfileName, uiState.activatedAvatarId) {
        mutableStateOf(ProfileAvatarCatalog.resolveOrDefault(uiState.activatedAvatarId))
    }

    // Guard initial focus so it runs ONCE per step mount/transition — never on uiState.mode
    // switches, text entry, or recompositions (preventing focus from bouncing back to New Viewer).
    var lastFocusedStep by remember { mutableStateOf<Int?>(null) }
    var screenHasFocus by remember { mutableStateOf(false) }
    var roleSelectorHasFocus by remember { mutableStateOf(false) }
    var pendingFocusFormField by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.step) {
        if (lastFocusedStep == uiState.step) return@LaunchedEffect
        lastFocusedStep = uiState.step
        val target = if (uiState.step == 1 && !(uiState.loggedOut && savedProfiles.isNotEmpty())) {
            roleSelectorActiveFocus
        } else {
            initialFocus
        }
        withFrameNanos { }
        runCatching { target.requestFocus() }
        delay(45L)
        if (!screenHasFocus) {
            runCatching { target.requestFocus() }
        }
    }

    LaunchedEffect(pendingFocusFormField, uiState.mode) {
        if (pendingFocusFormField) {
            withFrameNanos { }
            runCatching { firstFormFieldFocus.requestFocus() }
            pendingFocusFormField = false
        }
    }

    DisposableEffect(Unit) {
        onDispose { onStopCompanion?.invoke() }
    }

    val canDismissOnboarding = !uiState.isFirstLaunch && !uiState.loggedOut

    FocusTrappedOverlay(
        overlayId = "onboarding_login",
        onDismissRequest = { if (canDismissOnboarding) onCancel() },
        dismissible = canDismissOnboarding,
        dismissOnClickOutside = false,
        useNativeTvDialog = false,
        onBackPressed = {
            when {
                uiState.step == 1 && uiState.requestSheetOpen -> {
                    onSetRequestSheetOpen(false)
                    true
                }
                uiState.step == 1 && !roleSelectorHasFocus -> {
                    runCatching { roleSelectorActiveFocus.requestFocus() }
                    true
                }
                else -> false
            }
        },
    ) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .onFocusChanged { screenHasFocus = it.hasFocus },
    ) {
        CrtWarpBackground(intensity = 0.22f)

        val isAvatarStep = uiState.step == OnboardingUiState.STEP_AVATAR
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF2000000))
                .padding(
                    horizontal = if (isAvatarStep) 28.dp else 32.dp,
                    vertical = if (isAvatarStep && isTv) 12.dp else if (isAvatarStep) 20.dp else 28.dp,
                ),
            contentAlignment = Alignment.Center,
        ) {
            val strings = LocalAppStrings.current
            Column(
                modifier = Modifier
                    .widthIn(
                        max = when {
                            isAvatarStep && isTv -> 900.dp
                            isAvatarStep -> 860.dp
                            isTv -> 760.dp
                            else -> 660.dp
                        },
                    )
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(CouchColors.BgDeep)
                    .border(1.dp, accent.border.copy(alpha = 0.35f), RoundedCornerShape(26.dp))
                    .then(if (isAvatarStep) Modifier else Modifier.verticalScroll(rememberScrollState()))
                    .padding(
                        horizontal = if (isAvatarStep && isTv) 20.dp else if (isAvatarStep) 24.dp else 30.dp,
                        vertical = if (isAvatarStep && isTv) 14.dp else if (isAvatarStep) 24.dp else 30.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(if (isAvatarStep && isTv) 8.dp else if (isAvatarStep) 14.dp else 18.dp),
            ) {
                // Branded Header + Step Indicators
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AndromedaEmblem(modifier = Modifier.size(38.dp))
                        Column {
                            Text(
                                text = strings.onboardingWelcomeTitle,
                                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp),
                                color = Color.White,
                            )
                            Text(
                                text = when {
                                    uiState.step == OnboardingUiState.STEP_AVATAR -> strings.chooseYourCharacterTitle
                                    uiState.step == OnboardingUiState.STEP_PREFERENCES && uiState.isReturningRestore -> strings.onboardingSubtitleAccountRestored
                                    uiState.step == OnboardingUiState.STEP_PREFERENCES -> strings.onboardingPrefsTitle
                                    uiState.step == OnboardingUiState.STEP_SIMKL -> strings.onboardingSubtitleSimkl
                                    uiState.mode == OnboardingMode.RETURNING_VIEWER -> strings.onboardingSubtitleReturning
                                    uiState.mode == OnboardingMode.ADMIN_LOGIN -> strings.onboardingSubtitleAdmin
                                    else -> strings.onboardingSubtitlePrivateAccess
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = CouchColors.TextSecondary,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StepBadge(
                            label = "1. ${strings.onboardingStepAccess}",
                            active = uiState.step == OnboardingUiState.STEP_ACCESS,
                            completed = uiState.step > OnboardingUiState.STEP_ACCESS,
                        )
                        if (uiState.isAdminSetup) {
                            StepBadge(
                                label = "2. ${strings.onboardingStepAvatar}",
                                active = uiState.step == OnboardingUiState.STEP_AVATAR,
                                completed = uiState.step > OnboardingUiState.STEP_AVATAR,
                            )
                        } else if (uiState.isReturningRestore) {
                            if (uiState.needsAvatarSelection) {
                                StepBadge(
                                    label = "2. ${strings.onboardingStepAvatar}",
                                    active = uiState.step == OnboardingUiState.STEP_AVATAR,
                                    completed = uiState.step > OnboardingUiState.STEP_AVATAR,
                                )
                            }
                            val readyNum = if (uiState.needsAvatarSelection) 3 else 2
                            StepBadge(
                                label = "$readyNum. ${strings.onboardingStepReady}",
                                active = uiState.step >= OnboardingUiState.STEP_PREFERENCES,
                                completed = uiState.step >= OnboardingUiState.STEP_PREFERENCES,
                            )
                        } else {
                            if (uiState.needsAvatarSelection) {
                                StepBadge(
                                    label = "2. ${strings.onboardingStepAvatar}",
                                    active = uiState.step == OnboardingUiState.STEP_AVATAR,
                                    completed = uiState.step > OnboardingUiState.STEP_AVATAR,
                                )
                            }
                            val prefsNum = if (uiState.needsAvatarSelection) 3 else 2
                            val simklNum = if (uiState.needsAvatarSelection) 4 else 3
                            StepBadge(
                                label = "$prefsNum. ${strings.onboardingStepPreferences}",
                                active = uiState.step == OnboardingUiState.STEP_PREFERENCES,
                                completed = uiState.step > OnboardingUiState.STEP_PREFERENCES,
                            )
                            StepBadge(
                                label = "$simklNum. ${strings.onboardingStepSimkl}",
                                active = uiState.step == OnboardingUiState.STEP_SIMKL,
                                completed = uiState.step == OnboardingUiState.STEP_SIMKL && simklConfig.connected,
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color(0x14FFFFFF))

                if (uiState.step == OnboardingUiState.STEP_ACCESS) {
                    val strings = LocalAppStrings.current

                    // Top-level Login Mode Tabs: Sign In | Join a Watch Party (One-Time Guest Access)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TvActionButton(
                            label = strings.loginTabSignIn,
                            leadingIcon = Icons.Rounded.Key,
                            primary = !loginTabIsWatchParty,
                            compact = true,
                            onClick = { loginTabIsWatchParty = false },
                            modifier = Modifier.weight(1f),
                        )
                        TvActionButton(
                            label = strings.loginTabJoinWatchParty,
                            leadingIcon = Icons.Rounded.Groups,
                            primary = loginTabIsWatchParty,
                            compact = true,
                            onClick = { loginTabIsWatchParty = true },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (loginTabIsWatchParty) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(CouchColors.SurfaceDark)
                                .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(18.dp))
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(accent.soft)
                                    .border(1.dp, accent.border, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = strings.wpGuestBadge,
                                    color = accent.primary,
                                    fontSize = 11.5.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = strings.wpRoomCodeLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CouchColors.TextSecondary,
                                )
                                TvTextField(
                                    value = wpRoomCodeDraft,
                                    onValueChange = { raw ->
                                        wpRoomCodeDraft = raw.uppercase().replace(Regex("[^A-Z0-9]"), "").take(6)
                                        wpError = null
                                    },
                                    placeholder = strings.wpRoomCodePlaceholder,
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = strings.wpGuestNameLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CouchColors.TextSecondary,
                                )
                                TvTextField(
                                    value = wpGuestNameDraft,
                                    onValueChange = {
                                        wpGuestNameDraft = it.take(28)
                                        wpError = null
                                    },
                                    placeholder = strings.wpGuestNamePlaceholder,
                                )
                            }

                            wpError?.let { err ->
                                Text(
                                    text = err,
                                    color = CouchColors.DangerCoral,
                                    fontSize = 13.sp,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TvActionButton(
                                    label = if (wpJoining) strings.wpJoiningBtn else strings.wpJoinBtn,
                                    leadingIcon = Icons.Rounded.Groups,
                                    primary = true,
                                    onClick = {
                                        if (wpJoining) return@TvActionButton
                                        val code = wpRoomCodeDraft.trim()
                                        val gName = wpGuestNameDraft.trim()
                                        if (code.length != 6) {
                                            wpError = if (strings.isFrench) {
                                                "Entrez un code de salle de 6 caractères."
                                            } else {
                                                "Please enter a 6-character room code."
                                            }
                                            return@TvActionButton
                                        }
                                        if (gName.length < 2) {
                                            wpError = if (strings.isFrench) {
                                                "Entrez un prénom (2 caractères minimum)."
                                            } else {
                                                "Please enter a display name (at least 2 characters)."
                                            }
                                            return@TvActionButton
                                        }
                                        wpJoining = true
                                        wpError = null
                                        onJoinWatchPartyGuest(code, gName) { res ->
                                            wpJoining = false
                                            if (!res.success) {
                                                wpError = res.error.ifBlank { "Could not join Watch Party." }
                                            }
                                        }
                                    },
                                )
                                if (!uiState.isFirstLaunch && !uiState.loggedOut) {
                                    TvActionButton(
                                        label = strings.cancelBtn,
                                        primary = false,
                                        compact = true,
                                        onClick = onCancel,
                                    )
                                }
                            }
                        }
                    } else {
                    if (savedProfiles.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (uiState.loggedOut) strings.onboardingProfileSwitcherHeading else strings.savedAccountsHeading,
                                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                                color = CouchColors.TextMuted,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                savedProfiles.forEachIndexed { idx, prof ->
                                    FocusableSurface(
                                        onClick = { onSelectSavedProfile(prof) },
                                        modifier = if (uiState.loggedOut && idx == 0) {
                                            Modifier.focusRequester(initialFocus)
                                        } else {
                                            Modifier
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        containerColor = Color(0xFF171A24),
                                        focusedContainerColor = CouchColors.FocusWhite,
                                        border = BorderStroke(1.dp, Color(0x20FFFFFF)),
                                        focusedBorder = BorderStroke(2.dp, Color.White),
                                        scaleOnFocus = 1.03f,
                                    ) { focused ->
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            ProfileAvatarView(profile = prof, size = 30.dp)
                                            Text(
                                                text = prof.name,
                                                color = if (focused) CouchColors.BgVoid else Color.White,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = Color(0x14FFFFFF))
                    }

                    // Clear Invite-Only Admin Request Message
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(accent.soft)
                            .border(1.dp, accent.border.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = accent.primary,
                            modifier = Modifier.padding(top = 1.dp).size(18.dp),
                        )
                        Text(
                            text = strings.onboardingInviteOnlyBanner,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = CouchColors.TextPrimary,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }

                    // Mode Switcher: New Viewer | Returning Viewer | Admin
                    SegmentedPillRow(
                        options = listOf(
                            OnboardingMode.NEW_VIEWER to strings.onboardingModeNewViewer,
                            OnboardingMode.RETURNING_VIEWER to strings.onboardingModeReturningViewer,
                            OnboardingMode.ADMIN_LOGIN to strings.onboardingModeAdmin,
                        ),
                        selected = uiState.mode,
                        onSelect = { onSelectMode(it) },
                        modifier = Modifier.onFocusChanged { roleSelectorHasFocus = it.hasFocus },
                        autoSelectOnFocus = isTv,
                        blockLeftAtStart = true,
                        blockRightAtEnd = true,
                        activeItemFocusRequester = roleSelectorActiveFocus,
                        downFocusRequester = firstFormFieldFocus,
                        onItemActivated = { mode ->
                            onSelectMode(mode)
                            if (isTv) {
                                pendingFocusFormField = true
                            }
                        },
                    )

                    when (uiState.mode) {
                        OnboardingMode.NEW_VIEWER -> {
                            Text(
                                text = strings.onboardingNewCodeDesc,
                                style = MaterialTheme.typography.bodyLarge,
                                color = CouchColors.TextSecondary,
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = strings.onboardingAccessCodeHeading,
                                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                                    color = CouchColors.TextMuted,
                                )
                                TvTextField(
                                    value = accessCode,
                                    onValueChange = { accessCode = it },
                                    placeholder = "ANDR-XXXX-XXXX",
                                    modifier = Modifier
                                        .focusRequester(firstFormFieldFocus)
                                        .focusProperties { up = roleSelectorActiveFocus },
                                )
                            }

                            if (showServerUrlField) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = strings.onboardingServerUrlHeading,
                                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                                        color = CouchColors.TextMuted,
                                    )
                                    TvTextField(
                                        value = serverUrlDraft,
                                        onValueChange = { serverUrlDraft = it },
                                        placeholder = "https://andromeda-cloud.yourname.workers.dev",
                                    )
                                }
                            }
                        }

                        OnboardingMode.RETURNING_VIEWER -> {
                            Text(
                                text = strings.onboardingReturningDesc,
                                style = MaterialTheme.typography.bodyLarge,
                                color = CouchColors.TextSecondary,
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = strings.onboardingReturningCodeHeading,
                                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                                    color = CouchColors.TextMuted,
                                )
                                TvTextField(
                                    value = accessCode,
                                    onValueChange = { accessCode = it },
                                    placeholder = "ANDR-XXXX-XXXX",
                                    modifier = Modifier
                                        .focusRequester(firstFormFieldFocus)
                                        .focusProperties { up = roleSelectorActiveFocus },
                                )
                            }

                            if (showServerUrlField) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = strings.onboardingServerUrlHeading,
                                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                                        color = CouchColors.TextMuted,
                                    )
                                    TvTextField(
                                        value = serverUrlDraft,
                                        onValueChange = { serverUrlDraft = it },
                                        placeholder = "https://andromeda-cloud.yourname.workers.dev",
                                    )
                                }
                            }
                        }

                        OnboardingMode.ADMIN_LOGIN -> {
                            Text(
                                text = strings.onboardingAdminDesc,
                                style = MaterialTheme.typography.bodyLarge,
                                color = CouchColors.TextSecondary,
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = strings.onboardingServerUrlHeading,
                                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                                    color = CouchColors.TextMuted,
                                )
                                TvTextField(
                                    value = serverUrlDraft,
                                    onValueChange = { serverUrlDraft = it },
                                    placeholder = "https://andromeda-cloud.yourname.workers.dev",
                                    modifier = Modifier
                                        .focusRequester(firstFormFieldFocus)
                                        .focusProperties { up = roleSelectorActiveFocus },
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = strings.onboardingAdminPasscodeHeading,
                                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                                    color = CouchColors.TextMuted,
                                )
                                TvTextField(
                                    value = adminPasscode,
                                    onValueChange = { adminPasscode = it },
                                    placeholder = strings.onboardingAdminPasscodePlaceholder,
                                    isPassword = true,
                                )
                            }
                        }
                    }

                    if (uiState.errorMessage.isNotBlank()) {
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = Color(0xFFFF6B6B),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when (uiState.mode) {
                            OnboardingMode.NEW_VIEWER -> {
                                TvActionButton(
                                    label = if (uiState.verifying) strings.onboardingActivatingBtn else strings.onboardingActivateAccountBtn,
                                    leadingIcon = Icons.Rounded.Key,
                                    primary = true,
                                    onClick = {
                                        if (!uiState.verifying) {
                                            onRedeemCode(accessCode, OnboardingMode.NEW_VIEWER, serverUrlDraft)
                                        }
                                    },
                                )
                            }

                            OnboardingMode.RETURNING_VIEWER -> {
                                TvActionButton(
                                    label = if (uiState.verifying) strings.onboardingRestoringBtn else strings.onboardingRestoreAccountBtn,
                                    leadingIcon = Icons.Rounded.Restore,
                                    primary = true,
                                    onClick = {
                                        if (!uiState.verifying) {
                                            onRedeemCode(accessCode, OnboardingMode.RETURNING_VIEWER, serverUrlDraft)
                                        }
                                    },
                                )
                            }

                            OnboardingMode.ADMIN_LOGIN -> {
                                TvActionButton(
                                    label = if (uiState.verifying) strings.adminSigningInBtn else strings.onboardingSignInAsAdminBtn,
                                    leadingIcon = Icons.Rounded.AdminPanelSettings,
                                    primary = true,
                                    onClick = {
                                        if (!uiState.verifying) {
                                            onAdminSignIn(serverUrlDraft, adminPasscode)
                                        }
                                    },
                                )
                            }
                        }

                        if (uiState.mode != OnboardingMode.ADMIN_LOGIN) {
                            TvActionButton(
                                label = if (uiState.requestSheetOpen) strings.onboardingHideRequestBtn else strings.onboardingRequestCodeBtn,
                                leadingIcon = Icons.Rounded.NotificationsActive,
                                primary = false,
                                compact = true,
                                onClick = { onSetRequestSheetOpen(!uiState.requestSheetOpen) },
                            )
                        }

                        if (onStartCompanion != null && uiState.mode != OnboardingMode.ADMIN_LOGIN) {
                            TvActionButton(
                                label = strings.onboardingUsePhoneBtn,
                                leadingIcon = Icons.Rounded.QrCode2,
                                primary = false,
                                compact = true,
                                modifier = Modifier.focusRequester(phoneBtnFocus),
                                onClick = {
                                    onStartCompanion()
                                    showCompanionModal = true
                                },
                            )
                        }

                        if (cloudBaseUrl.isNotBlank() && uiState.mode != OnboardingMode.ADMIN_LOGIN) {
                            TvActionButton(
                                label = if (showServerUrlField) strings.onboardingHideServerBtn else strings.onboardingServerUrlBtn,
                                primary = false,
                                compact = true,
                                onClick = { showServerUrlField = !showServerUrlField },
                            )
                        }

                        Spacer(Modifier.weight(1f))

                        if (!uiState.isFirstLaunch && !uiState.loggedOut) {
                            TvActionButton(
                                label = strings.cancelBtn,
                                primary = false,
                                compact = true,
                                onClick = onCancel,
                            )
                        }
                    }

                    if (uiState.requestSheetOpen && uiState.mode != OnboardingMode.ADMIN_LOGIN) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .groupedSurface(RoundedCornerShape(16.dp), CouchColors.SurfaceDark)
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = if (uiState.mode == OnboardingMode.RETURNING_VIEWER) {
                                    strings.onboardingRequestModalTitle
                                } else {
                                    strings.onboardingRequestNewAccountTitle
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                            Text(
                                text = strings.onboardingRequestModalDesc,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CouchColors.TextSecondary,
                            )
                            TvTextField(
                                value = requestRealName,
                                onValueChange = { requestRealName = it },
                                placeholder = strings.onboardingRequestNamePlaceholder,
                            )
                            TvTextField(
                                value = requestNote,
                                onValueChange = { requestNote = it },
                                placeholder = strings.onboardingRequestNotePlaceholder,
                            )
                            if (uiState.requestErrorMessage.isNotBlank()) {
                                Text(
                                    text = uiState.requestErrorMessage,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = Color(0xFFFF6B6B),
                                )
                            }
                            if (uiState.requestSuccessMessage.isNotBlank()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0x1F30D158))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = CouchColors.WatchedEmerald,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = uiState.requestSuccessMessage,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = CouchColors.WatchedEmerald,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TvActionButton(
                                    label = if (uiState.requestSubmitting) strings.onboardingSendingBtn else strings.onboardingSendRequestBtn,
                                    leadingIcon = Icons.Rounded.Send,
                                    primary = true,
                                    compact = true,
                                    onClick = {
                                        if (!uiState.requestSubmitting) {
                                            onSubmitCodeRequest(
                                                requestRealName,
                                                uiState.mode,
                                                requestNote,
                                                serverUrlDraft,
                                            )
                                        }
                                    },
                                )
                                TvActionButton(
                                    label = strings.closeBtn,
                                    compact = true,
                                    onClick = { onSetRequestSheetOpen(false) },
                                )
                            }
                        }
                    }
                    }
                } else if (uiState.step == OnboardingUiState.STEP_AVATAR) {
                    // Step 2 (First Login / No Avatar Set): Choose Your Character
                    CharacterAvatarPickerContent(
                        profileName = uiState.activatedProfileName,
                        selectedAvatarId = selectedOnboardingAvatarId,
                        onSelectAvatar = { selectedOnboardingAvatarId = it },
                        primaryActionLabel = strings.continueBtn,
                        onPrimaryAction = { onCompleteAvatarStep(selectedOnboardingAvatarId) },
                        secondaryActionLabel = strings.skipForNowBtn,
                        onSecondaryAction = { onCompleteAvatarStep(ProfileAvatarCatalog.DEFAULT_AVATAR_ID) },
                        title = if (isTv) null else strings.chooseYourCharacterTitle,
                        subtitle = if (isTv) null else strings.chooseYourCharacterSubtitle,
                        initialFocusRequester = initialFocus,
                        gridMaxHeight = if (isTv) null else 390.dp,
                    )
                } else if (uiState.isReturningRestore) {
                    // Returning Viewer Summary (after hydrating synced avatar or completing avatar step)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0x2230D158))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ProfileAvatar(
                            avatarId = uiState.activatedAvatarId,
                            size = 44.dp,
                            cornerRadius = 10.dp,
                            contentDescription = uiState.activatedProfileName,
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = strings.onboardingWelcomeBackTemplate.replace("{name}", uiState.activatedProfileName),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                            Text(
                                text = strings.onboardingRestoredSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CouchColors.WatchedEmerald,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = null,
                            tint = CouchColors.WatchedEmerald,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .groupedSurface(RoundedCornerShape(14.dp), Color(0x990A0C12))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RestoreCheckRow(
                            label = if (uiState.streamingActivated) {
                                strings.onboardingRestoredStreaming
                            } else {
                                strings.onboardingRestoredProfile
                            },
                        )
                        RestoreCheckRow(label = strings.onboardingRestoredPlayback)
                        if (uiState.restoredProgressCount > 0) {
                            RestoreCheckRow(
                                label = strings.onboardingRestoredHistoryTemplate.replace("{count}", uiState.restoredProgressCount.toString()),
                            )
                        }
                        if (uiState.restoredSimklConnected) {
                            val uname = uiState.restoredSimklUsername.ifBlank { strings.onboardingSimklMemberFallback }
                            RestoreCheckRow(label = strings.onboardingRestoredSimklTemplate.replace("{user}", uname))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TvActionButton(
                            label = strings.onboardingStartWatchingBtn,
                            primary = true,
                            onClick = onFinish,
                            modifier = Modifier.focusRequester(initialFocus),
                        )
                    }
                } else if (uiState.step == OnboardingUiState.STEP_PREFERENCES) {
                    // New Viewer: Preferred Content Language, UI Language & Visual Category Picker (SPEC §3)
                    val strings = LocalAppStrings.current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x1F30D158))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = CouchColors.WatchedEmerald,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (uiState.streamingActivated) {
                                strings.onboardingWelcomeReadyTemplate.replace("{name}", uiState.activatedProfileName)
                            } else {
                                strings.onboardingWelcomeActiveTemplate.replace("{name}", uiState.activatedProfileName)
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = CouchColors.WatchedEmerald,
                        )
                    }

                    Text(
                        text = strings.onboardingPrefsSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CouchColors.TextSecondary,
                    )

                    // Language selectors
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = strings.contentLanguageLabel.uppercase(),
                                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.8.sp),
                                color = CouchColors.TextMuted,
                            )
                            SegmentedPillRow(
                                options = listOf("en" to "English", "fr" to "Français"),
                                selected = preferences.contentLanguage,
                                onSelect = { lang ->
                                    onUpdatePreferences(preferences.copy(contentLanguage = lang))
                                },
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = strings.uiLanguageLabel.uppercase(),
                                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.8.sp),
                                color = CouchColors.TextMuted,
                            )
                            SegmentedPillRow(
                                options = listOf("en" to "English", "fr" to "Français"),
                                selected = preferences.uiLanguage,
                                onSelect = { lang ->
                                    onUpdatePreferences(preferences.copy(uiLanguage = lang))
                                },
                            )
                        }
                    }

                    // Visual Content Categories Picker ("What do you want to see?")
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            enabledCategories = preferences.enabledCategories,
                            onToggleCategory = { cat ->
                                val next = if (cat in preferences.enabledCategories) {
                                    preferences.enabledCategories - cat
                                } else {
                                    preferences.enabledCategories + cat
                                }
                                onUpdatePreferences(
                                    preferences.copy(
                                        enabledCategories = next,
                                        preferencesCompleted = true,
                                    ),
                                )
                            },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TvActionButton(
                            label = strings.continueBtn,
                            primary = true,
                            onClick = {
                                onUpdatePreferences(preferences.copy(preferencesCompleted = true))
                                onContinueToSimklStep()
                            },
                            modifier = Modifier.focusRequester(initialFocus),
                        )
                    }
                } else {
                    // Step 3 (New Viewer): Optional Personal Simkl Setup with Guide
                    val strings = LocalAppStrings.current
                    Text(
                        text = strings.onboardingSimklDesc,
                        style = MaterialTheme.typography.bodyLarge,
                        color = CouchColors.TextSecondary,
                    )

                    if (!simklAuthUi.polling) {
                        SimklSetupGuideCard(compact = true)
                    }

                    if (simklConfig.connected) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x1F30D158))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = CouchColors.WatchedEmerald,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = strings.onboardingSimklConnectedTemplate.replace(
                                    "{user}",
                                    simklConfig.username.ifBlank { strings.onboardingSimklMemberFallback },
                                ),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = CouchColors.WatchedEmerald,
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TvTextField(
                                value = simklApiKey,
                                onValueChange = { simklApiKey = it },
                                placeholder = strings.settingsSimklClientIdPlaceholder,
                                isPassword = false,
                                modifier = Modifier.weight(1f),
                            )
                            if (simklAuthUi.polling) {
                                TvActionButton(
                                    label = strings.cancelBtn,
                                    compact = true,
                                    onClick = onCancelSimklSignIn,
                                )
                            } else {
                                TvActionButton(
                                    label = strings.settingsSimklGeneratePinBtn,
                                    leadingIcon = Icons.Rounded.AutoAwesome,
                                    primary = true,
                                    compact = true,
                                    onClick = { onConnectSimklWithKey(simklApiKey) },
                                )
                            }
                        }

                        SimklPinAuthorizationCard(
                            simklAuthUi = simklAuthUi,
                            onRegenerate = { onConnectSimklWithKey(simklApiKey) },
                            onCancel = onCancelSimklSignIn,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TvActionButton(
                            label = if (simklConfig.connected) strings.onboardingStartWatchingBtn else strings.skipForNowBtn,
                            primary = simklConfig.connected,
                            onClick = onFinish,
                            modifier = Modifier.focusRequester(initialFocus),
                        )
                    }
                }
            }
        }

        if (showCompanionModal && onStopCompanion != null) {
            val doneFocus = remember { FocusRequester() }
            TvDialogWrapper(
                overlayId = "onboarding_companion",
                returnFocusRequester = phoneBtnFocus,
                onDismissRequest = {
                    showCompanionModal = false
                    onStopCompanion()
                },
            ) {
                TvModalFocusEffect(doneFocus)
                val strings = LocalAppStrings.current
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.78f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .width(520.dp)
                            .liquidGlassSurface(shape = RoundedCornerShape(22.dp), tint = Color(0xEA12141C))
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(strings.onboardingPhoneSignInTitle, style = MaterialTheme.typography.titleLarge)
                        Text(
                            strings.onboardingPhoneSignInBody,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .groupedSurface(RoundedCornerShape(12.dp), Color(0xFF0A0B0F))
                                .padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = companionUrl ?: strings.onboardingStartingServer,
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        TvActionButton(
                            label = strings.updateDoneBtn,
                            primary = true,
                            onClick = {
                                showCompanionModal = false
                                onStopCompanion()
                            },
                            modifier = Modifier.focusRequester(doneFocus),
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun RestoreCheckRow(label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = CouchColors.WatchedEmerald,
            modifier = Modifier.size(17.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = Color.White,
        )
    }
}

@Composable
private fun StepBadge(
    label: String,
    active: Boolean,
    completed: Boolean,
) {
    val bg = when {
        completed -> Color(0x2630D158)
        active -> Color(0x26FFFFFF)
        else -> Color(0x10FFFFFF)
    }
    val fg = when {
        completed -> CouchColors.WatchedEmerald
        active -> Color.White
        else -> CouchColors.TextMuted
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
