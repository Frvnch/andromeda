package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.data.storage.LocalProfileStore
import dev.couchplay.shared.model.MediaSourceConfig
import dev.couchplay.shared.model.SourceType
import dev.couchplay.shared.platform.rememberPlatformImeController
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.RegisterTvTextEditBackHandler
import dev.couchplay.shared.ui.components.SegmentedPillRow
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.TvDialogWrapper
import dev.couchplay.shared.ui.components.TvIconCircleButton
import dev.couchplay.shared.ui.components.TvModalFocusEffect
import dev.couchplay.shared.ui.components.groupedSurface
import dev.couchplay.shared.ui.components.isTvSelectKey
import dev.couchplay.shared.ui.components.liquidGlassSurface
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.delay

private enum class StandaloneSourceTab { TORBOX, STREMIO, JELLYFIN }

@Composable
fun SourcesScreen(
    sources: List<MediaSourceConfig>,
    companionUrl: String? = null,
    onToggleSource: (String, Boolean) -> Unit,
    onRemoveSource: (String) -> Unit,
    onConnectTorBox: (apiKey: String, name: String) -> Unit,
    onAddStremioAddon: (url: String, name: String) -> Unit,
    onAddJellyfin: (url: String, name: String, user: String, pass: String) -> Unit,
    onStartCompanion: (() -> Unit)? = null,
    onStopCompanion: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    var activeAddTab by remember { mutableStateOf(StandaloneSourceTab.TORBOX) }

    var torboxApiKey by remember { mutableStateOf("") }
    var torboxName by remember { mutableStateOf("TorBox Cloud") }

    var stremioUrl by remember { mutableStateOf("") }
    var stremioName by remember { mutableStateOf("") }

    var jfUrl by remember { mutableStateOf("") }
    var jfName by remember { mutableStateOf("Home Jellyfin") }
    var jfUser by remember { mutableStateOf("") }
    var jfPass by remember { mutableStateOf("") }

    var showCompanionModal by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { onStopCompanion?.invoke() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CouchColors.BgVoid),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 80.dp, bottom = 52.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            item(key = "sources_header") {
                Row(
                    modifier = Modifier
                        .widthIn(max = 920.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.sourcesTitle, style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            strings.sourcesSubtitle,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    if (onStartCompanion != null) {
                        Spacer(Modifier.width(12.dp))
                        TvActionButton(
                            label = strings.sourcesPhoneSetupBtn,
                            leadingIcon = Icons.Rounded.QrCode2,
                            primary = false,
                            compact = true,
                            onClick = {
                                onStartCompanion()
                                showCompanionModal = true
                            },
                        )
                    }
                }
            }

            // Grouped Connected Sources Card
            item(key = "connected_sources") {
                Column(modifier = Modifier.widthIn(max = 920.dp).fillMaxWidth()) {
                    Text(
                        strings.sourcesConnectedHeading,
                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                        color = CouchColors.TextMuted,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .groupedSurface(),
                    ) {
                        val visibleSources = sources.filterNot {
                            LocalProfileStore.isBuiltInCatalogSource(it) || it.type == SourceType.DEMO
                        }
                        visibleSources.forEachIndexed { idx, src ->
                            val icon = when (src.type) {
                                SourceType.TORBOX -> Icons.Rounded.Cloud
                                SourceType.STREMIO_ADDON -> Icons.Rounded.Extension
                                SourceType.JELLYFIN -> Icons.Rounded.Dns
                                SourceType.DEMO -> Icons.Rounded.Cloud
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0x16FFFFFF)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        src.name,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    val sub = if (src.type == SourceType.TORBOX && src.torboxUserEmail.isNotBlank()) {
                                        "${src.torboxUserEmail} · ${src.baseUrl}"
                                    } else {
                                        src.baseUrl
                                    }
                                    Text(sub, style = MaterialTheme.typography.bodyMedium, color = CouchColors.TextMuted)
                                }

                                Switch(
                                    checked = src.enabled,
                                    onCheckedChange = { onToggleSource(src.id, it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = CouchColors.BgVoid,
                                        checkedTrackColor = Color.White,
                                        uncheckedThumbColor = CouchColors.TextSecondary,
                                        uncheckedTrackColor = Color(0xFF262936),
                                        uncheckedBorderColor = Color(0x28FFFFFF),
                                    ),
                                )

                                if (src.type != SourceType.DEMO) {
                                    TvIconCircleButton(
                                        icon = Icons.Rounded.DeleteOutline,
                                        contentDescription = strings.adminRemoveBtn,
                                        sizeDp = 34,
                                        onClick = { onRemoveSource(src.id) },
                                    )
                                }
                            }
                            if (idx < visibleSources.lastIndex) {
                                HorizontalDivider(
                                    color = Color(0x12FFFFFF),
                                    modifier = Modifier.padding(start = 70.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Tabbed Add Source Card
            item(key = "add_source_panel") {
                Column(modifier = Modifier.widthIn(max = 920.dp).fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            strings.sourcesAddConnectionHeading,
                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                            color = CouchColors.TextMuted,
                        )
                        SegmentedPillRow(
                            options = listOf(
                                StandaloneSourceTab.TORBOX to "TorBox",
                                StandaloneSourceTab.STREMIO to if (strings.isFrench) "Module Stremio" else "Stremio Addon",
                                StandaloneSourceTab.JELLYFIN to "Jellyfin",
                            ),
                            selected = activeAddTab,
                            onSelect = { activeAddTab = it },
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .groupedSurface()
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        when (activeAddTab) {
                            StandaloneSourceTab.TORBOX -> {
                                Text(strings.sourcesTorboxTitle, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    strings.sourcesTorboxDesc,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                TvTextField(
                                    value = torboxApiKey,
                                    onValueChange = { torboxApiKey = it },
                                    placeholder = strings.adminTorboxTitle,
                                    isPassword = true,
                                )
                                TvTextField(
                                    value = torboxName,
                                    onValueChange = { torboxName = it },
                                    placeholder = strings.sourcesTorboxNamePlaceholder,
                                )
                                Spacer(Modifier.height(2.dp))
                                TvActionButton(
                                    label = strings.sourcesVerifyTorboxBtn,
                                    leadingIcon = Icons.Rounded.Add,
                                    primary = true,
                                    onClick = {
                                        onConnectTorBox(torboxApiKey, torboxName)
                                        torboxApiKey = ""
                                    },
                                )
                            }

                            StandaloneSourceTab.STREMIO -> {
                                Text(strings.sourcesStremioTitle, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    strings.sourcesStremioDesc,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                TvTextField(
                                    value = stremioUrl,
                                    onValueChange = { stremioUrl = it },
                                    placeholder = strings.sourcesStremioUrlPlaceholder,
                                )
                                TvTextField(
                                    value = stremioName,
                                    onValueChange = { stremioName = it },
                                    placeholder = strings.sourcesStremioNamePlaceholder,
                                )
                                Spacer(Modifier.height(2.dp))
                                TvActionButton(
                                    label = strings.sourcesAddStremioBtn,
                                    leadingIcon = Icons.Rounded.Add,
                                    primary = true,
                                    onClick = {
                                        onAddStremioAddon(stremioUrl, stremioName)
                                        stremioUrl = ""
                                        stremioName = ""
                                    },
                                )
                            }

                            StandaloneSourceTab.JELLYFIN -> {
                                Text(strings.sourcesJellyfinTitle, style = MaterialTheme.typography.titleLarge)
                                TvTextField(
                                    value = jfUrl,
                                    onValueChange = { jfUrl = it },
                                    placeholder = strings.sourcesJellyfinUrlPlaceholder,
                                )
                                TvTextField(
                                    value = jfName,
                                    onValueChange = { jfName = it },
                                    placeholder = strings.sourcesJellyfinNamePlaceholder,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    TvTextField(
                                        value = jfUser,
                                        onValueChange = { jfUser = it },
                                        placeholder = strings.sourcesUsernamePlaceholder,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TvTextField(
                                        value = jfPass,
                                        onValueChange = { jfPass = it },
                                        placeholder = strings.sourcesPasswordPlaceholder,
                                        isPassword = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                TvActionButton(
                                    label = strings.sourcesConnectJellyfinBtn,
                                    leadingIcon = Icons.Rounded.Add,
                                    primary = true,
                                    onClick = {
                                        onAddJellyfin(jfUrl, jfName, jfUser, jfPass)
                                        jfPass = ""
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showCompanionModal && onStopCompanion != null) {
            val doneFocus = remember { FocusRequester() }
            TvDialogWrapper(
                onDismissRequest = {
                    showCompanionModal = false
                    onStopCompanion()
                },
            ) {
                TvModalFocusEffect(doneFocus)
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
                        Text(strings.sourcesQuickSetupTitle, style = MaterialTheme.typography.titleLarge)
                        Text(
                            strings.sourcesQuickSetupDesc,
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

@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    isPassword: Boolean = false,
    hasSavedSecret: Boolean = false,
    singleLine: Boolean = true,
    minHeight: Dp = 44.dp,
    maxLines: Int = if (singleLine) 1 else 6,
    maxChars: Int? = null,
) {
    val isTv = LocalIsTvDevice.current
    val effectiveOnChange: (String) -> Unit = { next ->
        val trimmed = if (maxChars != null && next.length > maxChars) next.take(maxChars) else next
        onValueChange(trimmed)
    }
    if (!isTv) {
        var focused by remember { mutableStateOf(false) }
        val desktopHeightMod = if (singleLine) {
            Modifier.height(42.dp)
        } else {
            Modifier.heightIn(min = minHeight)
        }
        Box(
            modifier = modifier
                .fillMaxWidth()
                .then(desktopHeightMod)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0C0D12))
                .border(
                    BorderStroke(
                        width = if (focused) 1.5.dp else 0.75.dp,
                        color = if (focused) Color.White else Color(0x1CFFFFFF),
                    ),
                    RoundedCornerShape(10.dp),
                )
                .padding(horizontal = 14.dp, vertical = if (singleLine) 0.dp else 11.dp),
            contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
        ) {
            if (value.isEmpty()) {
                if (hasSavedSecret && !focused) {
                    Text(
                        text = "****************",
                        color = CouchColors.TextSecondary,
                        fontSize = 14.sp,
                        letterSpacing = 1.5.sp,
                    )
                } else {
                    Text(placeholder, color = CouchColors.TextMuted, fontSize = 13.5.sp)
                }
            }
            BasicTextField(
                value = value,
                onValueChange = effectiveOnChange,
                singleLine = singleLine,
                maxLines = maxLines,
                visualTransformation = if (isPassword) PasswordVisualTransformation('*') else VisualTransformation.None,
                textStyle = TextStyle(color = CouchColors.TextPrimary, fontSize = 14.sp, lineHeight = 20.sp),
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
            )
        }
        return
    }

    // Android TV Click-to-Edit mode:
    // Moving focus onto this box never opens the soft keyboard until OK/Center is clicked.
    var isEditing by remember { mutableStateOf(false) }
    var containerFocused by remember { mutableStateOf(false) }
    var selectDownArmed by remember { mutableStateOf(false) }
    var hadInputFocus by remember(isEditing) { mutableStateOf(false) }
    var imeSettled by remember(isEditing) { mutableStateOf(false) }
    var restoreContainerFocus by remember { mutableStateOf(false) }
    var tvFieldValue by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (tvFieldValue.text != value) {
        tvFieldValue = TextFieldValue(value, TextRange(value.length))
    }
    val containerFocus = remember { FocusRequester() }
    val inputFocus = remember { FocusRequester() }
    val interactionSource = remember { MutableInteractionSource() }
    val imeController = rememberPlatformImeController()

    RegisterTvTextEditBackHandler(isEditing = isEditing) {
        imeController.hideSoftKeyboard()
        restoreContainerFocus = true
        isEditing = false
    }

    LaunchedEffect(isEditing) {
        if (isEditing) {
            tvFieldValue = TextFieldValue(value, TextRange(value.length))
            withFrameNanos { }
            runCatching { inputFocus.requestFocus() }
            withFrameNanos { }
            imeController.showSoftKeyboard()
            delay(120L)
            if (isEditing) {
                runCatching { inputFocus.requestFocus() }
                imeController.showSoftKeyboard()
            }
            delay(280L)
            if (isEditing) {
                imeSettled = true
            }
        } else {
            imeController.hideSoftKeyboard()
            if (restoreContainerFocus) {
                restoreContainerFocus = false
                withFrameNanos { }
                runCatching { containerFocus.requestFocus() }
                delay(55L)
                runCatching { containerFocus.requestFocus() }
            }
        }
    }

    val borderColor = when {
        isEditing -> CouchColors.AccentStarlight
        containerFocused -> Color.White
        else -> Color(0x1CFFFFFF)
    }
    val borderWidth = if (isEditing || containerFocused) 3.dp else 0.75.dp

    val tvHeightMod = if (singleLine) Modifier.height(44.dp) else Modifier.heightIn(min = minHeight)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(tvHeightMod)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isEditing) Color(0xFF141722) else Color(0xFF0C0D12))
            .border(BorderStroke(borderWidth, borderColor), RoundedCornerShape(10.dp))
            .then(
                if (!isEditing) {
                    Modifier
                        .focusRequester(containerFocus)
                        .onFocusChanged {
                            containerFocused = it.isFocused
                            if (!it.isFocused) selectDownArmed = false
                        }
                        .onPreviewKeyEvent { ev ->
                            if (!isTvSelectKey(ev.key)) return@onPreviewKeyEvent false
                            when (ev.type) {
                                KeyEventType.KeyDown -> {
                                    selectDownArmed = true
                                    true
                                }
                                KeyEventType.KeyUp -> {
                                    val shouldOpen = selectDownArmed
                                    selectDownArmed = false
                                    if (shouldOpen) isEditing = true
                                    true
                                }
                                else -> false
                            }
                        }
                        .clickable(interactionSource = interactionSource, indication = null) {
                            isEditing = true
                        }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 14.dp, vertical = if (singleLine) 0.dp else 11.dp),
        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
    ) {
        if (!isEditing) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val displayText = when {
                    value.isEmpty() && hasSavedSecret -> "****************"
                    value.isEmpty() -> placeholder
                    isPassword -> "*".repeat(value.length)
                    else -> value
                }
                Text(
                    text = displayText,
                    color = when {
                        value.isNotEmpty() -> CouchColors.TextPrimary
                        hasSavedSecret -> CouchColors.TextSecondary
                        else -> CouchColors.TextMuted
                    },
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    maxLines = if (singleLine) 1 else maxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (containerFocused) {
                    val tvStrings = LocalAppStrings.current
                    Text(
                        text = tvStrings.okToTypeHint,
                        color = CouchColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0x24FFFFFF))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        } else {
            if (value.isEmpty()) {
                Text(placeholder, color = CouchColors.TextMuted, fontSize = 13.5.sp)
            }
            BasicTextField(
                value = tvFieldValue,
                onValueChange = { nextVal ->
                    val clampedText = if (maxChars != null && nextVal.text.length > maxChars) {
                        nextVal.text.take(maxChars)
                    } else {
                        nextVal.text
                    }
                    val clampedVal = if (clampedText.length != nextVal.text.length) {
                        TextFieldValue(clampedText, TextRange(clampedText.length))
                    } else {
                        nextVal
                    }
                    tvFieldValue = clampedVal
                    if (clampedVal.text != value) {
                        onValueChange(clampedVal.text)
                    }
                },
                singleLine = singleLine,
                maxLines = maxLines,
                visualTransformation = if (isPassword) PasswordVisualTransformation('*') else VisualTransformation.None,
                textStyle = TextStyle(color = CouchColors.TextPrimary, fontSize = 14.sp, lineHeight = 20.sp),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        imeController.hideSoftKeyboard()
                        restoreContainerFocus = true
                        isEditing = false
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(inputFocus)
                    .onFocusChanged { state ->
                        if (state.isFocused) {
                            hadInputFocus = true
                            imeController.showSoftKeyboard()
                        } else if (hadInputFocus && imeSettled) {
                            restoreContainerFocus = true
                            isEditing = false
                            imeController.hideSoftKeyboard()
                        }
                    }
                    .onPreviewKeyEvent { ev ->
                        if (ev.key == Key.Back || ev.key == Key.Escape) {
                            if (ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) {
                                imeController.hideSoftKeyboard()
                                restoreContainerFocus = true
                                isEditing = false
                            }
                            true
                        } else {
                            false
                        }
                    },
            )
        }
    }
}
