package dev.couchplay.shared.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.couchplay.shared.model.ProfileAvatarCatalog
import dev.couchplay.shared.model.ProfileAvatarSpec
import dev.couchplay.shared.resources.Res
import dev.couchplay.shared.resources.avatar_char_alien
import dev.couchplay.shared.resources.avatar_char_astronaut
import dev.couchplay.shared.resources.avatar_char_bear
import dev.couchplay.shared.resources.avatar_char_cat
import dev.couchplay.shared.resources.avatar_char_cyber
import dev.couchplay.shared.resources.avatar_char_dragon
import dev.couchplay.shared.resources.avatar_char_fox
import dev.couchplay.shared.resources.avatar_char_ghost
import dev.couchplay.shared.resources.avatar_char_hero
import dev.couchplay.shared.resources.avatar_char_knight
import dev.couchplay.shared.resources.avatar_char_monster
import dev.couchplay.shared.resources.avatar_char_ninja
import dev.couchplay.shared.resources.avatar_char_owl
import dev.couchplay.shared.resources.avatar_char_panda
import dev.couchplay.shared.resources.avatar_char_penguin
import dev.couchplay.shared.resources.avatar_char_pirate
import dev.couchplay.shared.resources.avatar_char_robot
import dev.couchplay.shared.resources.avatar_char_wizard
import dev.couchplay.shared.resources.avatar_classic_blue_cool
import dev.couchplay.shared.resources.avatar_classic_coral_star
import dev.couchplay.shared.resources.avatar_classic_gold_joy
import dev.couchplay.shared.resources.avatar_classic_purple_chill
import dev.couchplay.shared.resources.avatar_classic_red_smile
import dev.couchplay.shared.resources.avatar_classic_teal_wink
import dev.couchplay.shared.resources.avatar_dune_chani
import dev.couchplay.shared.resources.avatar_dune_feyd
import dev.couchplay.shared.resources.avatar_dune_jessica
import dev.couchplay.shared.resources.avatar_dune_paul
import dev.couchplay.shared.resources.avatar_dune_sandworm
import dev.couchplay.shared.resources.avatar_dune_stilgar
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Bundled 30-character avatar drawable registry.
 * Maps strictly to the 30 pre-generated PNG character assets in `composeResources/drawable/`.
 */
object ProfileAvatarAssets {
    private val BY_AVATAR_ID: Map<String, DrawableResource> = mapOf(
        // Dune / Arrakis
        "dune_paul" to Res.drawable.avatar_dune_paul,
        "dune_sandworm" to Res.drawable.avatar_dune_sandworm,
        "dune_chani" to Res.drawable.avatar_dune_chani,
        "dune_stilgar" to Res.drawable.avatar_dune_stilgar,
        "dune_jessica" to Res.drawable.avatar_dune_jessica,
        "dune_feyd" to Res.drawable.avatar_dune_feyd,
        // Classic Faces
        "classic_red_smile" to Res.drawable.avatar_classic_red_smile,
        "classic_blue_cool" to Res.drawable.avatar_classic_blue_cool,
        "classic_teal_wink" to Res.drawable.avatar_classic_teal_wink,
        "classic_gold_joy" to Res.drawable.avatar_classic_gold_joy,
        "classic_purple_chill" to Res.drawable.avatar_classic_purple_chill,
        "classic_coral_star" to Res.drawable.avatar_classic_coral_star,
        // Animals
        "char_fox" to Res.drawable.avatar_char_fox,
        "char_cat" to Res.drawable.avatar_char_cat,
        "char_panda" to Res.drawable.avatar_char_panda,
        "char_owl" to Res.drawable.avatar_char_owl,
        "char_bear" to Res.drawable.avatar_char_bear,
        "char_penguin" to Res.drawable.avatar_char_penguin,
        // Sci-Fi & Cosmic
        "char_astronaut" to Res.drawable.avatar_char_astronaut,
        "char_alien" to Res.drawable.avatar_char_alien,
        "char_robot" to Res.drawable.avatar_char_robot,
        "char_cyber" to Res.drawable.avatar_char_cyber,
        "char_monster" to Res.drawable.avatar_char_monster,
        "char_ghost" to Res.drawable.avatar_char_ghost,
        // Heroes & Legends
        "char_ninja" to Res.drawable.avatar_char_ninja,
        "char_wizard" to Res.drawable.avatar_char_wizard,
        "char_pirate" to Res.drawable.avatar_char_pirate,
        "char_dragon" to Res.drawable.avatar_char_dragon,
        "char_knight" to Res.drawable.avatar_char_knight,
        "char_hero" to Res.drawable.avatar_char_hero,
    )

    fun drawableFor(avatarId: String?): DrawableResource {
        val resolved = ProfileAvatarCatalog.resolveOrDefault(avatarId)
        return BY_AVATAR_ID[resolved] ?: Res.drawable.avatar_classic_red_smile
    }
}

/**
 * Shared Netflix-style rounded-square character avatar renderer.
 * Falls back cleanly to `classic_red_smile` for legacy profiles with no `avatarId`.
 */
@Composable
fun ProfileAvatar(
    avatarId: String?,
    size: Dp,
    contentDescription: String? = null,
    cornerRadius: Dp = if (size <= 36.dp) 9.dp else 12.dp,
    modifier: Modifier = Modifier,
) {
    val drawable = remember(avatarId) { ProfileAvatarAssets.drawableFor(avatarId) }
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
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
 * Reusable character-only avatar picker content used both inside first-login Account Setup
 * (Onboarding) and inside the Settings / Profile Switcher modal.
 * Strictly zero custom uploads, zero file pickers, zero URL inputs, and zero blur effects.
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
    val avatarRows = remember { ProfileAvatarCatalog.byCategory.map { (_, avatars) -> avatars } }
    val selectedId = ProfileAvatarCatalog.resolveOrDefault(selectedAvatarId)
    val primaryFocus = remember { FocusRequester() }
    val secondaryFocus = remember { FocusRequester() }
    val gridFocus = remember { avatarRows.map { row -> row.map { FocusRequester() } } }
    val initialAvatarId = remember { selectedId }

    var lastFocusedColumn by remember { mutableStateOf(avatarRows.first { row ->
        row.any { it.id == initialAvatarId }
    }.indexOfFirst { it.id == initialAvatarId }) }
    var focusedAvatarId by remember { mutableStateOf<String?>(null) }
    val preview = ProfileAvatarCatalog.specFor(focusedAvatarId ?: selectedId)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF292929))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ProfileAvatar(
                avatarId = preview.id,
                size = 38.dp,
                cornerRadius = 8.dp,
                contentDescription = null,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 2,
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
            TvActionButton(
                label = secondaryActionLabel,
                compact = true,
                onClick = onSecondaryAction,
                modifier = Modifier.focusRequester(secondaryFocus).focusProperties {
                    down = gridFocus.first()[lastFocusedColumn]
                    right = primaryFocus
                },
            )
            TvActionButton(
                label = primaryActionLabel,
                leadingIcon = Icons.Rounded.Check,
                primary = true,
                compact = true,
                onClick = onPrimaryAction,
                modifier = Modifier.focusRequester(primaryFocus).focusProperties {
                    down = gridFocus.first()[lastFocusedColumn]
                    left = secondaryFocus
                },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            avatarRows.forEachIndexed { rowIndex, avatars ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
    isFrench: Boolean,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val image = remember(spec.id) { ProfileAvatarAssets.drawableFor(spec.id) }
    FocusableSurface(
        onClick = onSelect,
        onFocusedChange = onFocusChanged,
        modifier = modifier.size(42.dp).semantics { selected = isSelected },
        shape = RoundedCornerShape(10.dp),
        containerColor = Color(0xFF252525),
        focusedContainerColor = Color(0xFF252525),
        scaleOnFocus = 1f,
        recomposeContentOnFocus = false,
    ) {
        Image(
            painter = painterResource(image),
            contentDescription = spec.localizedLabel(isFrench),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = CouchColors.WatchedEmerald,
                modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).size(16.dp)
                    .background(Color(0xFF181818), CircleShape),
            )
        }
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

    TvDialogWrapper(
        onDismissRequest = onDismiss,
        overlayId = "character_avatar_picker",
        returnFocusRequester = returnFocusRequester,
    ) {
        TvModalFocusEffect(initialFocus)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.78f))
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
                    horizontal = if (isTv) 36.dp else 32.dp,
                    vertical = if (isTv) 18.dp else 24.dp,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF202020))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(
                        horizontal = if (isTv) 20.dp else 24.dp,
                        vertical = if (isTv) 14.dp else 20.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(if (isTv) 8.dp else 12.dp),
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
