package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.couchplay.shared.data.sources.EspnSportsDirectory
import dev.couchplay.shared.data.sources.EspnTeam
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.platform.rememberPlatformImeController
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.RegisterTvTextEditBackHandler
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.isTvSelectKey
import dev.couchplay.shared.ui.i18n.AppStrings
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.delay

/**
 * Dedicated Settings > Live Sports section:
 * 1. Compact toggle switches for each of the 8 allowed sports.
 * 2. Favorite Country selector (populates the `[Country Name]` tab beside Favorites).
 * 3. Cached ESPN API logo-only Favorite Teams picker with compact TV/Desktop search bar.
 */
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.liveSportsSettingsItems(
    prefs: UserPreferences,
    accentHex: String,
    strings: AppStrings,
    isTv: Boolean,
    espnTeams: List<EspnTeam>,
    espnTeamsLoading: Boolean,
    teamSearchQuery: String,
    selectedTeamSportFilter: String?,
    focusedTeamCaption: String?,
    firstTeamFocus: FocusRequester,
    onTeamSearchQueryChange: (String) -> Unit,
    onSelectTeamSportFilter: (String?) -> Unit,
    onFocusedTeamCaptionChange: (String?) -> Unit,
    onRefreshEspnTeams: () -> Unit,
    onUpdatePreferences: (UserPreferences) -> Unit,
    toggleSwitch: @Composable (checked: Boolean, onCheckedChange: (Boolean) -> Unit, accentHex: String) -> Unit,
) {
    val enabledSports = prefs.normalizedEnabledLiveSports()
    val favoriteTeamIds = prefs.favoriteSportsTeamIds

    val filteredTeams = espnTeams
        .asSequence()
        .filter { selectedTeamSportFilter == null || it.sportId.equals(selectedTeamSportFilter, ignoreCase = true) }
        .filter { EspnSportsDirectory.matchesQuery(it, teamSearchQuery) }
        .sortedWith(
            compareByDescending<EspnTeam> { it.id in favoriteTeamIds }
                .thenBy { UserPreferences.ALLOWED_LIVE_SPORTS.indexOf(it.sportId).let { i -> if (i < 0) 99 else i } }
                .thenBy { it.displayName.lowercase() },
        )
        .toList()

    val tilesPerRow = if (isTv) 8 else 9
    val teamRows = filteredTeams.chunked(tilesPerRow)

    // Header
    item(key = "ls_settings_header") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = strings.settingsLiveSports,
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp),
                color = Color.White,
            )
            Text(
                text = strings.settingsLiveSportsSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = CouchColors.TextSecondary,
            )
        }
    }
    item(key = "ls_div_0") { HorizontalDivider(color = Color(0x14FFFFFF)) }

    // 1. Toggle Only the Sports You Watch (compact 2-column grid for all 8 sports)
    item(key = "ls_visible_sports") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = strings.settingsVisibleSportsTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
                Text(
                    text = strings.settingsVisibleSportsDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CouchColors.TextSecondary,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                UserPreferences.ALLOWED_LIVE_SPORTS.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        pair.forEach { sportId ->
                            val isEnabled = sportId in enabledSports
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0x0DFFFFFF))
                                    .border(
                                        1.dp,
                                        if (isEnabled) Color(0x28FFFFFF) else Color(0x10FFFFFF),
                                        RoundedCornerShape(12.dp),
                                    )
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = strings.sportLabel(sportId),
                                    color = if (isEnabled) Color.White else CouchColors.TextMuted,
                                    fontSize = 14.sp,
                                    fontWeight = if (isEnabled) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                                )
                                toggleSwitch(
                                    isEnabled,
                                    { checked ->
                                        val next = if (checked) enabledSports + sportId else enabledSports - sportId
                                        onUpdatePreferences(prefs.copy(enabledLiveSports = next))
                                    },
                                    accentHex,
                                )
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
    item(key = "ls_div_1") { HorizontalDivider(color = Color(0x12FFFFFF)) }

    // 2. Favorite Country Picker
    item(key = "ls_favorite_country") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = strings.settingsFavoriteCountryTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
                Text(
                    text = strings.settingsFavoriteCountryDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CouchColors.TextSecondary,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val noneSelected = prefs.favoriteSportsCountry.isNullOrBlank()
                CountryChoicePill(
                    label = strings.settingsCountryNone,
                    selected = noneSelected,
                    onClick = { onUpdatePreferences(prefs.copy(favoriteSportsCountry = null)) },
                )
                EspnSportsDirectory.COUNTRY_OPTIONS.forEach { country ->
                    val selected = prefs.favoriteSportsCountry.equals(country.code, ignoreCase = true)
                    CountryChoicePill(
                        label = if (strings.isFrench) country.nameFr else country.nameEn,
                        selected = selected,
                        onClick = {
                            val next = if (selected) null else country.code
                            onUpdatePreferences(prefs.copy(favoriteSportsCountry = next))
                        },
                    )
                }
            }
        }
    }
    item(key = "ls_div_2") { HorizontalDivider(color = Color(0x12FFFFFF)) }

    // 3. Favorite Teams Picker Header + Sport Filter + Search Bar
    item(key = "ls_favorite_teams_controls") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = strings.settingsFavoriteTeamsTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                        if (favoriteTeamIds.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color(0x2630D158))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "${favoriteTeamIds.size}",
                                    color = CouchColors.WatchedEmerald,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                    Text(
                        text = strings.settingsFavoriteTeamsDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CouchColors.TextSecondary,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (favoriteTeamIds.isNotEmpty()) {
                        TvActionButton(
                            label = strings.settingsClearTeamsBtn,
                            compact = true,
                            onClick = { onUpdatePreferences(prefs.copy(favoriteSportsTeamIds = emptySet())) },
                        )
                    }
                    TvActionButton(
                        label = strings.sportsRefreshBtn,
                        leadingIcon = Icons.Rounded.Refresh,
                        compact = true,
                        onClick = onRefreshEspnTeams,
                    )
                }
            }

            // Team-sport filter chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CountryChoicePill(
                    label = strings.discoverAll,
                    selected = selectedTeamSportFilter == null,
                    onClick = { onSelectTeamSportFilter(null) },
                )
                UserPreferences.ALLOWED_LIVE_SPORTS
                    .filter { it in UserPreferences.TEAM_LIVE_SPORTS }
                    .forEach { sportId ->
                        CountryChoicePill(
                            label = strings.sportLabel(sportId),
                            selected = selectedTeamSportFilter == sportId,
                            onClick = { onSelectTeamSportFilter(sportId) },
                        )
                    }
            }

            // Built-in Search Bar (native Android TV keyboard + Desktop keyboard)
            LiveSportsTeamSearchBar(
                query = teamSearchQuery,
                placeholder = strings.settingsTeamSearchPlaceholder,
                tvHint = strings.settingsTeamSearchTvHint,
                resultsFocusRequester = firstTeamFocus,
                onQueryChange = onTeamSearchQueryChange,
            )

            // Focused team subtle single-line caption (keeps logo grid completely free of walls of text)
            if (!focusedTeamCaption.isNullOrBlank()) {
                Text(
                    text = focusedTeamCaption,
                    color = CouchColors.AccentStarlight,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    // Team Logo Grid (compact, logo-only tiles with selected checkmark & accent ring)
    if (espnTeamsLoading && espnTeams.isEmpty()) {
        item(key = "ls_teams_loading") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 22.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(strings.settingsLoadingTeams, color = CouchColors.TextSecondary, fontSize = 13.5.sp)
            }
        }
    } else if (filteredTeams.isEmpty()) {
        item(key = "ls_teams_empty") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 22.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(strings.settingsNoTeamsMatch, color = CouchColors.TextSecondary, fontSize = 13.5.sp)
            }
        }
    } else {
        items(teamRows, key = { row -> "ls_team_row_${row.first().id}" }) { rowTeams ->
            val isFirstRow = rowTeams.firstOrNull()?.id == filteredTeams.firstOrNull()?.id
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowTeams.forEachIndexed { colIdx, team ->
                    val isSelected = team.id in favoriteTeamIds
                    CompactTeamLogoTile(
                        team = team,
                        selected = isSelected,
                        focusRequester = if (isFirstRow && colIdx == 0) firstTeamFocus else null,
                        onClick = {
                            val next = if (isSelected) favoriteTeamIds - team.id else favoriteTeamIds + team.id
                            onUpdatePreferences(prefs.copy(favoriteSportsTeamIds = next))
                        },
                        onFocusedChange = { focused ->
                            if (focused) {
                                onFocusedTeamCaptionChange("${team.displayName} · ${team.league}")
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(tilesPerRow - rowTeams.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CountryChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val isTv = LocalIsTvDevice.current
    FocusableSurface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        containerColor = if (selected) Color.White else Color(0xFF171923),
        focusedContainerColor = Color.White,
        border = BorderStroke(1.dp, if (selected) Color.White else Color(0x20FFFFFF)),
        focusedBorder = BorderStroke(if (isTv) 2.5.dp else 1.5.dp, CouchColors.AccentStarlight),
        scaleOnFocus = 1.03f,
    ) { focused ->
        Text(
            text = label,
            color = if (selected || focused) CouchColors.BgVoid else CouchColors.TextSecondary,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun CompactTeamLogoTile(
    team: EspnTeam,
    selected: Boolean,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
    onFocusedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTvDevice.current
    FocusableSurface(
        onClick = onClick,
        modifier = modifier
            .height(58.dp)
            .semantics { contentDescription = "${team.displayName} (${team.league})" }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
        shape = RoundedCornerShape(12.dp),
        containerColor = if (selected) Color(0x2830D158) else Color(0xFF171924),
        focusedContainerColor = Color(0xFF282D40),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) CouchColors.WatchedEmerald else Color(0x1AFFFFFF),
        ),
        focusedBorder = BorderStroke(if (isTv) 2.5.dp else 2.dp, Color.White),
        scaleOnFocus = 1.07f,
        showGlassSheen = false,
        onFocusedChange = onFocusedChange,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = team.logoUrl,
                contentDescription = team.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(9.dp),
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(CouchColors.WatchedEmerald),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color(0xFF0A0B0F),
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveSportsTeamSearchBar(
    query: String,
    placeholder: String,
    tvHint: String,
    resultsFocusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val imeController = rememberPlatformImeController()
    var inputFocused by remember { mutableStateOf(false) }
    var tvEditing by remember { mutableStateOf(false) }
    var tvSelectDownArmed by remember { mutableStateOf(false) }
    var tvHadInputFocus by remember { mutableStateOf(false) }
    var tvImeSettled by remember { mutableStateOf(false) }
    var tvRestoreContainerFocus by remember { mutableStateOf(false) }
    var tvMoveToResultsAfterEdit by remember { mutableStateOf(false) }
    var tvFieldValue by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    val tvSearchBoxFocus = remember { FocusRequester() }
    val tvInputFocus = remember { FocusRequester() }
    val tvSearchInteraction = remember { MutableInteractionSource() }

    LaunchedEffect(query) {
        if (!tvEditing && tvFieldValue.text != query) {
            tvFieldValue = TextFieldValue(query, TextRange(query.length))
        }
    }

    if (isTv) {
        RegisterTvTextEditBackHandler(isEditing = tvEditing) {
            imeController.hideSoftKeyboard()
            tvRestoreContainerFocus = true
            tvEditing = false
        }
        LaunchedEffect(tvEditing) {
            if (tvEditing) {
                tvHadInputFocus = false
                tvImeSettled = false
                tvFieldValue = TextFieldValue(query, TextRange(query.length))
                withFrameNanos { }
                runCatching { tvInputFocus.requestFocus() }
                withFrameNanos { }
                imeController.showSoftKeyboard()
                delay(120L)
                if (tvEditing) {
                    runCatching { tvInputFocus.requestFocus() }
                    imeController.showSoftKeyboard()
                }
                delay(280L)
                if (tvEditing) {
                    tvImeSettled = true
                }
            } else {
                imeController.hideSoftKeyboard()
                if (tvMoveToResultsAfterEdit) {
                    tvMoveToResultsAfterEdit = false
                    withFrameNanos { }
                    val moved = runCatching { resultsFocusRequester.requestFocus(); true }.getOrDefault(false)
                    if (!moved) {
                        runCatching { tvSearchBoxFocus.requestFocus() }
                    }
                } else if (tvRestoreContainerFocus) {
                    tvRestoreContainerFocus = false
                    withFrameNanos { }
                    runCatching { tvSearchBoxFocus.requestFocus() }
                }
            }
        }
    }

    if (!isTv) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF10121B))
                .border(
                    width = if (inputFocused) 1.5.dp else 1.dp,
                    color = if (inputFocused) Color.White else Color(0x20FFFFFF),
                    shape = RoundedCornerShape(12.dp),
                )
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = CouchColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        color = CouchColors.TextMuted,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onQueryChange(query) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { inputFocused = it.isFocused },
                )
            }
            if (query.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color(0x24FFFFFF))
                        .clickable { onQueryChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.clearBtn,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val borderColor = when {
                tvEditing -> CouchColors.AccentStarlight
                inputFocused -> Color.White
                else -> Color(0x26FFFFFF)
            }
            val borderWidth = if (inputFocused || tvEditing) 2.5.dp else 1.dp
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (tvEditing) Color(0xFF181C28) else Color(0xFF10121B))
                    .border(borderWidth, borderColor, RoundedCornerShape(12.dp))
                    .then(
                        if (!tvEditing) {
                            Modifier
                                .focusRequester(tvSearchBoxFocus)
                                .onFocusChanged {
                                    inputFocused = it.isFocused
                                    if (!it.isFocused) tvSelectDownArmed = false
                                }
                                .onPreviewKeyEvent { ev ->
                                    if (!isTvSelectKey(ev.key)) return@onPreviewKeyEvent false
                                    when (ev.type) {
                                        KeyEventType.KeyDown -> {
                                            tvSelectDownArmed = true
                                            true
                                        }
                                        KeyEventType.KeyUp -> {
                                            val shouldOpen = tvSelectDownArmed
                                            tvSelectDownArmed = false
                                            if (shouldOpen) tvEditing = true
                                            true
                                        }
                                        else -> false
                                    }
                                }
                                .clickable(
                                    interactionSource = tvSearchInteraction,
                                    indication = null,
                                ) { tvEditing = true }
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = if (inputFocused || tvEditing) Color.White else CouchColors.TextMuted,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (!tvEditing) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = query.ifEmpty { placeholder },
                                color = if (query.isEmpty()) CouchColors.TextMuted else Color.White,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (inputFocused) {
                                Text(
                                    text = tvHint,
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
                        if (tvFieldValue.text.isEmpty()) {
                            Text(
                                text = placeholder,
                                color = CouchColors.TextMuted,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                            )
                        }
                        BasicTextField(
                            value = tvFieldValue,
                            onValueChange = { nextVal ->
                                tvFieldValue = nextVal
                                if (nextVal.text != query) {
                                    onQueryChange(nextVal.text)
                                }
                            },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                            cursorBrush = SolidColor(Color.White),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    onQueryChange(tvFieldValue.text)
                                    imeController.hideSoftKeyboard()
                                    tvMoveToResultsAfterEdit = true
                                    tvEditing = false
                                },
                                onDone = {
                                    onQueryChange(tvFieldValue.text)
                                    imeController.hideSoftKeyboard()
                                    tvMoveToResultsAfterEdit = true
                                    tvEditing = false
                                },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(tvInputFocus)
                                .onFocusChanged { state ->
                                    if (state.isFocused) {
                                        tvHadInputFocus = true
                                        imeController.showSoftKeyboard()
                                    } else if (tvHadInputFocus && tvImeSettled) {
                                        tvRestoreContainerFocus = true
                                        tvEditing = false
                                        imeController.hideSoftKeyboard()
                                    }
                                }
                                .onPreviewKeyEvent { ev ->
                                    if (ev.key == Key.Back || ev.key == Key.Escape) {
                                        if (ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) {
                                            imeController.hideSoftKeyboard()
                                            tvRestoreContainerFocus = true
                                            tvEditing = false
                                        }
                                        true
                                    } else if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                                        imeController.hideSoftKeyboard()
                                        tvMoveToResultsAfterEdit = true
                                        tvEditing = false
                                        true
                                    } else {
                                        false
                                    }
                                },
                        )
                    }
                }
            }
            if (query.isNotEmpty() && !tvEditing) {
                FocusableSurface(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(36.dp),
                    shape = CircleShape,
                    containerColor = Color(0xFF171923),
                    focusedContainerColor = Color.White,
                    border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                    focusedBorder = BorderStroke(2.dp, Color.White),
                    scaleOnFocus = 1.06f,
                    contentAlignment = Alignment.Center,
                ) { highlighted ->
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.clearBtn,
                        tint = if (highlighted) CouchColors.BgVoid else Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
