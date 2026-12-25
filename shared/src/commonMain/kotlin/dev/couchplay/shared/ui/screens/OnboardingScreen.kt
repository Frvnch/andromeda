package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.data.cloud.WatchPartyJoinResult
import dev.couchplay.shared.data.simkl.SimklAuthUiState
import dev.couchplay.shared.model.ProfileAvatarCatalog
import dev.couchplay.shared.model.SimklProfileConfig
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.model.UserProfile
import dev.couchplay.shared.ui.OnboardingMode
import dev.couchplay.shared.ui.OnboardingUiState
import dev.couchplay.shared.ui.components.AccessCodeInput
import dev.couchplay.shared.ui.components.accessCodeSuffix
import dev.couchplay.shared.ui.components.AndromedaEmblem
import dev.couchplay.shared.ui.components.CategoryThumbnailPicker
import dev.couchplay.shared.ui.components.CharacterAvatarPickerContent
import dev.couchplay.shared.ui.components.FocusTrappedOverlay
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.ProfileAvatar
import dev.couchplay.shared.ui.components.ProfileAvatarView
import dev.couchplay.shared.ui.components.RequestInitialFocusEffect
import dev.couchplay.shared.ui.components.SegmentedPillRow
import dev.couchplay.shared.ui.components.SimklPinAuthorizationCard
import dev.couchplay.shared.ui.components.SimklSetupGuideCard
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.groupedSurface
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent

private enum class AccessPage {
    WELCOME, CODE, REQUEST, PARTY, ADMIN,
}

@Composable
fun OnboardingScreen(
    uiState: OnboardingUiState,
    cloudBaseUrl: String,
    preferences: UserPreferences = UserPreferences(),
    liveAvailable: Boolean = false,
    savedProfiles: List<UserProfile> = emptyList(),
    onSelectSavedProfile: (UserProfile) -> Unit = {},
    simklConfig: SimklProfileConfig,
    simklAuthUi: SimklAuthUiState,
    onSelectMode: (OnboardingMode) -> Unit,
    onSubmitCodeRequest: (realName: String, mode: OnboardingMode, note: String, serverUrl: String) -> Unit,
    onRedeemCode: (code: String, serverUrl: String) -> Unit,
    onAdminSignIn: (serverUrl: String, passcode: String) -> Unit,
    onCompleteAvatarStep: (avatarId: String) -> Unit = {},
    onUpdatePreferences: (UserPreferences) -> Unit = {},
    onBackToPreferences: () -> Unit,
    onContinueToSimklStep: () -> Unit = {},
    onConnectSimklWithKey: (clientId: String) -> Unit,
    onCancelSimklSignIn: () -> Unit,
    onJoinWatchPartyGuest: (roomCode: String, guestName: String, onResult: (WatchPartyJoinResult) -> Unit) -> Unit,
    onFinish: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    returnFocusRequester: FocusRequester? = null,
) {
    val isTv = LocalIsTvDevice.current
    val strings = LocalAppStrings.current
    val accent = LocalAndromedaAccent.current
    val initialFocus = remember { FocusRequester() }
    val access = uiState.step == OnboardingUiState.STEP_ACCESS
    val avatar = uiState.step == OnboardingUiState.STEP_AVATAR
    var page by remember {
        mutableStateOf(
            when (uiState.mode) {
                OnboardingMode.NEW_VIEWER -> AccessPage.WELCOME
                OnboardingMode.RETURNING_VIEWER -> AccessPage.CODE
                OnboardingMode.ADMIN_LOGIN -> AccessPage.ADMIN
            },
        )
    }
    var accessCode by remember { mutableStateOf("") }
    var adminPasscode by remember { mutableStateOf("") }
    var requestFromCode by remember { mutableStateOf(false) }
    var requestRealName by remember { mutableStateOf("") }
    var requestNote by remember { mutableStateOf("") }
    var roomCode by remember { mutableStateOf("") }
    var guestName by remember { mutableStateOf("") }
    var joining by remember { mutableStateOf(false) }
    var partyError by remember { mutableStateOf<String?>(null) }
    var simklApiKey by remember { mutableStateOf("") }
    var showSimklGuide by remember { mutableStateOf(false) }
    var selectedOnboardingAvatarId by remember(uiState.activatedProfileName, uiState.activatedAvatarId) {
        mutableStateOf(ProfileAvatarCatalog.resolveOrDefault(uiState.activatedAvatarId))
    }

    fun openPage(next: AccessPage, mode: OnboardingMode = OnboardingMode.NEW_VIEWER) {
        if (page == AccessPage.ADMIN) adminPasscode = ""
        if (page == AccessPage.CODE || next == AccessPage.CODE) accessCode = ""
        onSelectMode(mode)
        page = next
    }

    val busy = uiState.verifying || uiState.requestSubmitting || joining
    val canDismissOnboarding = !uiState.isFirstLaunch && !uiState.loggedOut
    val back: (() -> Unit)? = when {
        access && page == AccessPage.REQUEST && requestFromCode ->
            ({ openPage(AccessPage.CODE, uiState.mode) })
        access && page != AccessPage.WELCOME -> ({ openPage(AccessPage.WELCOME) })
        uiState.step == OnboardingUiState.STEP_SIMKL -> onBackToPreferences
        canDismissOnboarding -> onCancel
        else -> null
    }

    LaunchedEffect(uiState.codeRequestCompleted, page) {
        if (page == AccessPage.REQUEST && uiState.codeRequestCompleted) {
            requestRealName = ""
            requestNote = ""
            accessCode = ""
            page = AccessPage.CODE
        }
    }
    RequestInitialFocusEffect(initialFocus, key = uiState.step to if (access) page else null)

    FocusTrappedOverlay(
        overlayId = "onboarding_login",
        onDismissRequest = { if (canDismissOnboarding && !busy) onCancel() },
        dismissible = canDismissOnboarding && !busy,
        dismissOnClickOutside = false,
        useNativeTvDialog = false,
        returnFocusRequester = returnFocusRequester,
        onBackPressed = {
            if (!busy) back?.invoke()
            busy || back != null
        },
    ) {
        BoxWithConstraints(modifier.fillMaxSize().background(Color.Black)) {
            val split = access && maxWidth >= 820.dp
            Row(Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier.weight(if (split) 1.15f else 1f).fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    key(uiState.step, if (access) page else null) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = if (avatar) 1080.dp else if (access) 500.dp else 720.dp)
                                .fillMaxWidth()
                                .then(if (avatar && isTv) Modifier else Modifier.verticalScroll(rememberScrollState()))
                                .padding(horizontal = if (isTv) 28.dp else 34.dp, vertical = if (isTv) 14.dp else 24.dp),
                            verticalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 14.dp),
                        ) {
                            if (!avatar || back != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        AndromedaEmblem(Modifier.size(31.dp))
                                        Text(
                                            text = "ANDROMEDA",
                                            style = MaterialTheme.typography.labelMedium,
                                            letterSpacing = 2.sp,
                                            color = CouchColors.TextPrimary,
                                        )
                                    }
                                    if (back != null) {
                                        TvActionButton(
                                            label = strings.backBtn,
                                            leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                                            compact = true,
                                            modifier = if (access && page == AccessPage.CODE && uiState.codeRequestCompleted && !isTv) {
                                                Modifier.focusRequester(initialFocus)
                                            } else Modifier,
                                            onClick = { if (!busy) back() },
                                        )
                                    }
                                }
                            }

                            if (!access && !uiState.isReturningRestore && !uiState.isAdminSetup) {
                                val setup = listOf(
                                    OnboardingUiState.STEP_AVATAR to strings.onboardingStepAvatar,
                                    OnboardingUiState.STEP_PREFERENCES to strings.onboardingStepPreferences,
                                    OnboardingUiState.STEP_SIMKL to strings.onboardingStepSimkl,
                                ).filter { it.first != OnboardingUiState.STEP_AVATAR || uiState.needsAvatarSelection }
                                Row(horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                                    setup.forEach { (step, label) ->
                                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text(
                                                label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (step <= uiState.step) accent.primary else CouchColors.TextSecondary,
                                            )
                                            Box(Modifier.size(26.dp, 3.dp).background(
                                                if (step <= uiState.step) accent.primary else CouchColors.GlassRimTop,
                                                RoundedCornerShape(2.dp),
                                            ))
                                        }
                                    }
                                }
                            }

                            when {
                                access -> when (page) {
                                    AccessPage.WELCOME -> {
                                        OnboardingHeading(strings.onboardingWelcomeTitle, strings.onboardingEntryDescription)
                                        val focusSavedProfile = uiState.loggedOut && savedProfiles.isNotEmpty()
                                        OnboardingAction(
                                            label = strings.loginTabSignIn,
                                            onClick = { openPage(AccessPage.CODE, OnboardingMode.RETURNING_VIEWER) },
                                            modifier = if (focusSavedProfile) Modifier else Modifier.focusRequester(initialFocus),
                                            primary = true,
                                        )
                                        OnboardingAction(strings.onboardingSignUp, {
                                            requestFromCode = false
                                            openPage(AccessPage.REQUEST)
                                        })
                                        OnboardingAction(strings.loginTabJoinWatchParty, { openPage(AccessPage.PARTY) })
                                        if (savedProfiles.isNotEmpty()) {
                                            HorizontalDivider(color = CouchColors.GlassRimTop)
                                            Text(
                                                if (uiState.loggedOut) strings.onboardingProfileSwitcherHeading else strings.savedAccountsHeading,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = CouchColors.TextSecondary,
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                savedProfiles.forEachIndexed { index, profile ->
                                                    FocusableSurface(
                                                        onClick = { onSelectSavedProfile(profile) },
                                                        modifier = if (focusSavedProfile && index == 0) {
                                                            Modifier.focusRequester(initialFocus)
                                                        } else Modifier,
                                                        containerColor = CouchColors.SurfaceDark,
                                                        focusedContainerColor = accent.soft,
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                        ) {
                                                            ProfileAvatarView(profile = profile, size = 28.dp)
                                                            Text(profile.name, color = CouchColors.TextPrimary)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        TvActionButton(
                                            label = strings.onboardingAdminTitle,
                                            compact = true,
                                            modifier = Modifier.align(Alignment.End),
                                            onClick = { openPage(AccessPage.ADMIN, OnboardingMode.ADMIN_LOGIN) },
                                        )
                                    }

                                    AccessPage.CODE -> {
                                        val activating = uiState.codeRequestCompleted && uiState.mode == OnboardingMode.NEW_VIEWER
                                        OnboardingHeading(
                                            if (activating) strings.onboardingActivateAccountBtn else strings.loginTabSignIn,
                                            strings.onboardingCodeDescription,
                                        )
                                        if (uiState.codeRequestCompleted) {
                                            Text(
                                                strings.onboardingRequestSent,
                                                color = CouchColors.TextPrimary,
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.fillMaxWidth()
                                                    .background(accent.soft, RoundedCornerShape(9.dp)).padding(12.dp),
                                            )
                                        }
                                        Text(strings.onboardingAccessCodeHeading, style = MaterialTheme.typography.labelLarge)
                                        if (isTv) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text("ANDR –", color = CouchColors.TextSecondary)
                                                TvTextField(
                                                    value = accessCode,
                                                    onValueChange = { accessCode = accessCodeSuffix(it) },
                                                    placeholder = "XXXX – XXXX",
                                                    modifier = Modifier.weight(1f).focusRequester(initialFocus),
                                                )
                                            }
                                        } else {
                                            AccessCodeInput(
                                                value = accessCode,
                                                label = strings.onboardingAccessCodeHeading,
                                                onValueChange = { accessCode = it },
                                                modifier = if (uiState.codeRequestCompleted) Modifier else Modifier.focusRequester(initialFocus),
                                            )
                                        }
                                        OnboardingError(uiState.errorMessage)
                                        OnboardingAction(
                                            label = if (uiState.verifying) strings.onboardingActivatingBtn else strings.continueBtn,
                                            onClick = { onRedeemCode("ANDR-$accessCode", cloudBaseUrl) },
                                            primary = true,
                                            enabled = !busy && accessCode.length == 8,
                                        )
                                        OnboardingAction(
                                            label = strings.onboardingNeedCode,
                                            onClick = {
                                                requestFromCode = true
                                                openPage(AccessPage.REQUEST, uiState.mode)
                                            },
                                            enabled = !busy,
                                        )
                                    }

                                    AccessPage.REQUEST -> {
                                        OnboardingHeading(
                                            if (uiState.mode == OnboardingMode.NEW_VIEWER) {
                                                strings.onboardingRequestNewAccountTitle
                                            } else strings.onboardingRequestModalTitle,
                                            strings.onboardingRequestModalDesc,
                                        )
                                        TvTextField(
                                            value = requestRealName,
                                            onValueChange = { requestRealName = it },
                                            placeholder = strings.onboardingRequestNamePlaceholder,
                                            modifier = Modifier.focusRequester(initialFocus),
                                        )
                                        TvTextField(
                                            value = requestNote,
                                            onValueChange = { requestNote = it },
                                            placeholder = strings.onboardingRequestNotePlaceholder,
                                        )
                                        OnboardingError(uiState.requestErrorMessage)
                                        OnboardingAction(
                                            label = if (busy) strings.onboardingSendingBtn else strings.onboardingSendRequestBtn,
                                            onClick = { onSubmitCodeRequest(requestRealName, uiState.mode, requestNote, cloudBaseUrl) },
                                            primary = true,
                                            enabled = !busy,
                                        )
                                    }

                                    AccessPage.PARTY -> {
                                        OnboardingHeading(strings.loginTabJoinWatchParty, strings.onboardingPartyDescription)
                                        OnboardingField(
                                            label = strings.wpRoomCodeLabel,
                                            value = roomCode,
                                            onValueChange = { input ->
                                                roomCode = input.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(6)
                                                partyError = null
                                            },
                                            placeholder = strings.wpRoomCodePlaceholder,
                                            modifier = Modifier.focusRequester(initialFocus),
                                        )
                                        OnboardingField(
                                            label = strings.wpGuestNameLabel,
                                            value = guestName,
                                            onValueChange = {
                                                guestName = it.take(28)
                                                partyError = null
                                            },
                                            placeholder = strings.wpGuestNamePlaceholder,
                                        )
                                        OnboardingError(partyError.orEmpty())
                                        OnboardingAction(
                                            label = if (joining) strings.wpJoiningBtn else strings.wpJoinBtn,
                                            onClick = {
                                                val name = guestName.trim()
                                                when {
                                                    roomCode.length != 6 -> partyError = strings.onboardingRoomCodeError
                                                    name.length < 2 -> partyError = strings.onboardingGuestNameError
                                                    else -> {
                                                        joining = true
                                                        partyError = null
                                                        onJoinWatchPartyGuest(roomCode, name) { result ->
                                                            joining = false
                                                            if (!result.success) {
                                                                partyError = result.error.ifBlank { strings.onboardingPartyJoinError }
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                            primary = true,
                                            enabled = !busy,
                                        )
                                    }

                                    AccessPage.ADMIN -> {
                                        OnboardingHeading(strings.onboardingAdminTitle, strings.onboardingSubtitleAdmin)
                                        OnboardingField(
                                            label = strings.onboardingAdminPasscodeHeading,
                                            value = adminPasscode,
                                            onValueChange = { adminPasscode = it },
                                            placeholder = strings.onboardingAdminPasscodePlaceholder,
                                            modifier = Modifier.focusRequester(initialFocus),
                                            isPassword = true,
                                        )
                                        OnboardingError(uiState.errorMessage)
                                        OnboardingAction(
                                            label = if (busy) strings.adminSigningInBtn else strings.onboardingSignInAsAdminBtn,
                                            onClick = { onAdminSignIn(cloudBaseUrl, adminPasscode) },
                                            primary = true,
                                            enabled = !busy,
                                        )
                                    }
                                }
                                avatar -> {
                                    CharacterAvatarPickerContent(
                                        profileName = uiState.activatedProfileName,
                                        selectedAvatarId = selectedOnboardingAvatarId,
                                        onSelectAvatar = { selectedOnboardingAvatarId = it },
                                        primaryActionLabel = strings.continueBtn,
                                        onPrimaryAction = { onCompleteAvatarStep(selectedOnboardingAvatarId) },
                                        secondaryActionLabel = strings.skipForNowBtn,
                                        onSecondaryAction = { onCompleteAvatarStep(ProfileAvatarCatalog.DEFAULT_AVATAR_ID) },
                                        title = strings.chooseYourCharacterTitle,
                                        initialFocusRequester = initialFocus,
                                    )
                                }
                                uiState.isReturningRestore -> {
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
                                            .groupedSurface(RoundedCornerShape(14.dp), Color(0x9909090B))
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
                                }
                                uiState.step == OnboardingUiState.STEP_PREFERENCES -> {
                                    OnboardingHeading(strings.onboardingPrefsTitle, strings.onboardingPrefsSubtitle)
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
                                                activeItemFocusRequester = initialFocus,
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
                                            liveSelected = if (liveAvailable) preferences.showLiveTab else null,
                                            onToggleLive = {
                                                onUpdatePreferences(preferences.copy(showLiveTab = !preferences.showLiveTab, preferencesCompleted = true))
                                            },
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
                                        )
                                    }
                                }
                                else -> {
                                    OnboardingHeading(strings.onboardingOptionalSimkl, strings.onboardingSimklDesc)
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
                                            accentColor = CouchColors.TextPrimary,
                                            onRegenerate = { onConnectSimklWithKey(simklApiKey) },
                                            onCancel = onCancelSimklSignIn,
                                        )
                                        if (!simklAuthUi.polling) {
                                            TvActionButton(
                                                label = if (showSimklGuide) strings.settingsSimklHideGuide else strings.settingsSimklShowGuide,
                                                compact = true,
                                                onClick = { showSimklGuide = !showSimklGuide },
                                            )
                                            if (showSimklGuide) {
                                                SimklSetupGuideCard(compact = true)
                                            }
                                        }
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
                    }
                }
                if (split) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight().background(Color(0xFF080809)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AndromedaEmblem(Modifier.size(252.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingHeading(title: String, description: String) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = CouchColors.TextPrimary)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = CouchColors.TextSecondary)
    }
}

@Composable
private fun OnboardingField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    isPassword: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = CouchColors.TextSecondary)
        TvTextField(value, onValueChange, placeholder, modifier, isPassword = isPassword)
    }
}

@Composable
private fun OnboardingAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    val accent = LocalAndromedaAccent.current
    FocusableSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 44.dp),
        enabled = enabled,
        shape = RoundedCornerShape(9.dp),
        containerColor = if (primary) accent.primary else CouchColors.SurfaceDark,
        focusedContainerColor = if (primary) accent.primary else accent.soft,
        scaleOnFocus = 1f,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = when {
                primary -> accent.onPrimary
                enabled -> CouchColors.TextPrimary
                else -> CouchColors.TextMuted
            },
        )
    }
}

@Composable
private fun OnboardingError(message: String) {
    if (message.isNotBlank()) {
        dev.couchplay.shared.ui.components.InsetError(message)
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
        Text(label, style = MaterialTheme.typography.bodyMedium, color = CouchColors.TextPrimary)
    }
}
