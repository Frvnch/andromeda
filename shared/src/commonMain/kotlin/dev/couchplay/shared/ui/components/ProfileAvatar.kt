package dev.couchplay.shared.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.couchplay.shared.model.ProfileAvatarCatalog
import dev.couchplay.shared.model.ProfileAvatarSpec
import dev.couchplay.shared.resources.Res
import dev.couchplay.shared.resources.avatar_char_astronaut
import dev.couchplay.shared.resources.avatar_char_dragon
import dev.couchplay.shared.resources.avatar_char_fox
import dev.couchplay.shared.resources.avatar_char_knight
import dev.couchplay.shared.resources.avatar_char_ninja
import dev.couchplay.shared.resources.avatar_char_alien
import dev.couchplay.shared.resources.avatar_char_wizard
import dev.couchplay.shared.resources.avatar_dune_paul
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import dev.seyfarth.tablericons.TablerIcons
import dev.seyfarth.tablericons.outlined.Check as TablerCheck
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Curated 8-character avatar drawable registry.
 */
object ProfileAvatarAssets {
    private val BY_AVATAR_ID: Map<String, DrawableResource> = mapOf(
        "dune_paul" to Res.drawable.avatar_dune_paul,
        "char_wizard" to Res.drawable.avatar_char_wizard,
        "char_fox" to Res.drawable.avatar_char_fox,
        "char_knight" to Res.drawable.avatar_char_knight,
        "char_ninja" to Res.drawable.avatar_char_ninja,
        "char_astronaut" to Res.drawable.avatar_char_astronaut,
        "char_alien" to Res.drawable.avatar_char_alien,
        "char_dragon" to Res.drawable.avatar_char_dragon,
    )

    fun drawableFor(avatarId: String?): DrawableResource {
        val resolved = ProfileAvatarCatalog.resolveOrDefault(avatarId)
        return BY_AVATAR_ID[resolved] ?: Res.drawable.avatar_dune_paul
    }
}

/**
 * Shared borderless circular character avatar renderer.
 */
@Composable
fun ProfileAvatar(
    avatarId: String?,
    size: Dp,
    contentDescription: String? = null,
    cornerRadius: Dp = if (size <= 36.dp) 9.dp else 12.dp,
    modifier: Modifier = Modifier,
) {
    val _unused = cornerRadius
    val drawable = remember(avatarId) { ProfileAvatarAssets.drawableFor(avatarId) }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(CouchColors.SurfaceDark),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(drawable),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Spacious 4×2 showcase avatar picker with large circular portraits, unclipped selection badge,
 * and live hero preview. Used consistently across PC, Mac, and Android TV (Onboarding & Settings).
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CharacterAvatarPickerContent(
    profileName: String,
    selectedAvatarId: String,
    onSelectAvatar: (String) -> Unit,
    primaryActionLabel: String,
    onPrimaryAction: () -> Unit,
    secondaryActionLabel: String,
    onSecondaryAction: () -> Unit,
    title: String,
    initialFocusRequester: FocusRequester,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val accent = LocalAndromedaAccent.current
    val avatarRows = remember { ProfileAvatarCatalog.all.chunked(4) }
    val selectedId = ProfileAvatarCatalog.resolveOrDefault(selectedAvatarId)
    val primaryFocus = remember { FocusRequester() }
    val secondaryFocus = remember { FocusRequester() }
    val gridFocus = remember { avatarRows.map { row -> row.map { FocusRequester() } } }
    val initialAvatarId = remember { selectedId }

    var lastFocusedColumn by remember {
        mutableStateOf(
            avatarRows.firstOrNull { row -> row.any { it.id == initialAvatarId } }
                ?.indexOfFirst { it.id == initialAvatarId }
                ?.coerceAtLeast(0)
                ?: 0,
        )
    }
    var focusedAvatarId by remember { mutableStateOf<String?>(null) }
    val preview = ProfileAvatarCatalog.specFor(focusedAvatarId ?: selectedId)

    val tileSize = if (isTv) 104.dp else 118.dp
    val previewSize = if (isTv) 68.dp else 76.dp

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (isTv) 18.dp else 22.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF18181F))
                .border(1.dp, Color(0x16FFFFFF), RoundedCornerShape(16.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ProfileAvatar(
                avatarId = preview.id,
                size = previewSize,
                contentDescription = preview.localizedLabel(strings.isFrench),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = accent.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = preview.localizedLabel(strings.isFrench),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (profileName.isNotBlank()) {
                    Text(
                        text = profileName,
                        style = MaterialTheme.typography.bodySmall,
                        color = CouchColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TvActionButton(
                    label = secondaryActionLabel,
                    compact = true,
                    onClick = onSecondaryAction,
                    modifier = Modifier.focusRequester(secondaryFocus).focusProperties {
                        down = gridFocus.first()[lastFocusedColumn.coerceIn(0, gridFocus.first().lastIndex)]
                        right = primaryFocus
                    },
                )
                TvActionButton(
                    label = primaryActionLabel,
                    leadingIcon = TablerIcons.Outlined.TablerCheck,
                    primary = true,
                    compact = true,
                    onClick = onPrimaryAction,
                    modifier = Modifier.focusRequester(primaryFocus).focusProperties {
                        down = gridFocus.first()[lastFocusedColumn.coerceIn(0, gridFocus.first().lastIndex)]
                        left = secondaryFocus
                    },
                )
            }
        }

        HorizontalDivider(color = Color(0x14FFFFFF))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 20.dp),
        ) {
            avatarRows.forEachIndexed { rowIndex, avatars ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 20.dp else 26.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    avatars.forEachIndexed { columnIndex, avatar ->
                        val rowFocus = gridFocus[rowIndex]
                        val focusModifier = Modifier
                            .focusRequester(rowFocus[columnIndex])
                            .then(
                                if (avatar.id == initialAvatarId) Modifier.focusRequester(initialFocusRequester)
                                else Modifier,
                            )
                            .focusProperties {
                                up = gridFocus.getOrNull(rowIndex - 1)?.getOrNull(columnIndex) ?: primaryFocus
                                down = gridFocus.getOrNull(rowIndex + 1)?.getOrNull(columnIndex) ?: FocusRequester.Cancel
                                left = rowFocus.getOrNull(columnIndex - 1) ?: FocusRequester.Cancel
                                right = rowFocus.getOrNull(columnIndex + 1) ?: FocusRequester.Cancel
                            }

                        CharacterAvatarTile(
                            spec = avatar,
                            size = tileSize,
                            isFrench = strings.isFrench,
                            isSelected = avatar.id == selectedId,
                            onSelect = { onSelectAvatar(avatar.id) },
                            onFocusChanged = { focused ->
                                if (focused) {
                                    lastFocusedColumn = columnIndex
                                    focusedAvatarId = avatar.id
                                } else if (focusedAvatarId == avatar.id) {
                                    focusedAvatarId = null
                                }
                            },
                            modifier = focusModifier,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterAvatarTile(
    spec: ProfileAvatarSpec,
    size: Dp,
    isFrench: Boolean,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val accent = LocalAndromedaAccent.current
    val image = remember(spec.id) { ProfileAvatarAssets.drawableFor(spec.id) }
    var isFocused by remember { mutableStateOf(false) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.width(size + 8.dp),
    ) {
        // Outer unclipped Box so the selected checkmark badge is NEVER clipped by CircleShape
        Box(
            modifier = Modifier.size(size),
            contentAlignment = Alignment.Center,
        ) {
            FocusableSurface(
                onClick = onSelect,
                onFocusedChange = { focused ->
                    isFocused = focused
                    onFocusChanged(focused)
                },
                modifier = modifier.fillMaxSize().semantics { selected = isSelected },
                shape = CircleShape,
                containerColor = Color.Transparent,
                focusedContainerColor = Color.Transparent,
                scaleOnFocus = 1.07f,
                contentAlignment = Alignment.Center,
            ) { focused ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(CouchColors.SurfaceDark)
                        .then(
                            when {
                                focused -> Modifier.border(3.dp, accent.primary, CircleShape)
                                isSelected -> Modifier.border(2.5.dp, Color.White, CircleShape)
                                else -> Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(image),
                        contentDescription = spec.localizedLabel(isFrench),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                    )
                }
            }
            if (isSelected) {
                Icon(
                    imageVector = TablerIcons.Outlined.TablerCheck,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 2.dp, y = 2.dp)
                        .size(20.dp),
                )
            }
        }
        Text(
            text = spec.localizedLabel(isFrench),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (isSelected || isFocused) FontWeight.SemiBold else FontWeight.Medium,
            color = if (isSelected || isFocused) Color.White else CouchColors.TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Reusable Character Avatar Picker Modal for Settings & Profile Switcher.
 * Focus-trapped via [TvDialogWrapper], zero blur, restores D-pad focus to [returnFocusRequester] on close.
 */
@Composable
fun CharacterAvatarPickerModal(
    profileName: String,
    currentAvatarId: String?,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    returnFocusRequester: FocusRequester? = null,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    var draftAvatarId by remember(currentAvatarId) {
        mutableStateOf(ProfileAvatarCatalog.resolveOrDefault(currentAvatarId))
    }
    val initialFocus = remember { FocusRequester() }
    val modalShape = RoundedCornerShape(22.dp)

    TvDialogWrapper(
        onDismissRequest = onDismiss,
        overlayId = "character_avatar_picker",
        returnFocusRequester = returnFocusRequester,
    ) {
        TvModalFocusEffect(initialFocus)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.80f))
                .then(
                    if (isTv) {
                        Modifier
                    } else {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        )
                    },
                )
                .padding(
                    horizontal = if (isTv) 48.dp else 32.dp,
                    vertical = if (isTv) 28.dp else 24.dp,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .then(
                        if (!isTv) Modifier.shadow(18.dp, modalShape, ambientColor = Color.Black, spotColor = Color.Black)
                        else Modifier,
                    )
                    .clip(modalShape)
                    .background(Color(0xFF121216))
                    .border(1.dp, Color(0x1CFFFFFF), modalShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(
                        horizontal = if (isTv) 28.dp else 30.dp,
                        vertical = if (isTv) 22.dp else 26.dp,
                    ),
            ) {
                CharacterAvatarPickerContent(
                    profileName = profileName,
                    selectedAvatarId = draftAvatarId,
                    onSelectAvatar = { draftAvatarId = it },
                    primaryActionLabel = strings.saveAvatarBtn,
                    onPrimaryAction = { onSave(draftAvatarId) },
                    secondaryActionLabel = strings.cancelBtn,
                    onSecondaryAction = onDismiss,
                    title = strings.chooseYourCharacterTitle,
                    initialFocusRequester = initialFocus,
                )
            }
        }
    }
}
