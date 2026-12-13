package dev.couchplay.shared.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.model.ProfileAvatarCatalog
import dev.couchplay.shared.model.ProfileAvatarCategory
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
            .background(Color(0xFF181B24)),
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
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    title: String? = null,
    subtitle: String? = null,
    initialFocusRequester: FocusRequester? = null,
    gridMaxHeight: Dp? = null,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val density = LocalDensity.current
    val categories = ProfileAvatarCatalog.byCategory
    val selectedSpec = remember(selectedAvatarId) { ProfileAvatarCatalog.specFor(selectedAvatarId) }

    val primaryBtnFocus = remember { FocusRequester() }
    val secondaryBtnFocus = remember { FocusRequester() }

    val gridRequesters = remember {
        categories.map { (_, specs) ->
            specs.map { FocusRequester() }
        }
    }

    val selectedCoords = remember(selectedAvatarId) {
        var found = 0 to 0
        categories.forEachIndexed { rIdx, (_, specs) ->
            val cIdx = specs.indexOfFirst { it.id == selectedSpec.id }
            if (cIdx >= 0) found = rIdx to cIdx
        }
        found
    }

    val gridScrollState = rememberScrollState()
    var focusedRowIdx by remember { mutableStateOf(-1) }
    var focusedSpec by remember { mutableStateOf<ProfileAvatarSpec?>(null) }
    val previewSpec = focusedSpec ?: selectedSpec

    // Smoothly scroll the 5-category grid when D-pad moves between rows on TV/keyboard
    LaunchedEffect(focusedRowIdx) {
        if (focusedRowIdx >= 0) {
            val approxRowHeightPx = with(density) { (if (isTv) 136.dp else 132.dp).toPx() }
            val targetPx = (focusedRowIdx * approxRowHeightPx - approxRowHeightPx * 0.45f)
                .toInt()
                .coerceIn(0, gridScrollState.maxValue)
            gridScrollState.animateScrollTo(targetPx)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (!title.isNullOrBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = if (isTv) 22.sp else 23.sp),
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
        }

        // Live Preview Bar + Primary / Secondary Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF151822))
                .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .border(2.dp, Color(0x55FFFFFF), RoundedCornerShape(14.dp)),
            ) {
                ProfileAvatar(
                    avatarId = selectedSpec.id,
                    size = if (isTv) 68.dp else 72.dp,
                    cornerRadius = 12.dp,
                    contentDescription = selectedSpec.localizedLabel(strings.isFrench),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = profileName.ifBlank { "Andromeda" },
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = previewSpec.localizedLabel(strings.isFrench),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = CouchColors.AccentStarlight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0x18FFFFFF))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = previewSpec.category.localizedLabel(strings.isFrench),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = CouchColors.TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!secondaryActionLabel.isNullOrBlank() && onSecondaryAction != null) {
                    TvActionButton(
                        label = secondaryActionLabel,
                        primary = false,
                        compact = true,
                        onClick = onSecondaryAction,
                        modifier = Modifier
                            .focusRequester(secondaryBtnFocus)
                            .focusProperties {
                                down = gridRequesters[0][0]
                                right = primaryBtnFocus
                            },
                    )
                }
                TvActionButton(
                    label = primaryActionLabel,
                    leadingIcon = Icons.Rounded.Check,
                    primary = true,
                    compact = true,
                    onClick = onPrimaryAction,
                    modifier = Modifier
                        .focusRequester(primaryBtnFocus)
                        .focusProperties {
                            down = gridRequesters[0][selectedCoords.second.coerceIn(0, 5)]
                            if (!secondaryActionLabel.isNullOrBlank() && onSecondaryAction != null) {
                                left = secondaryBtnFocus
                            }
                        },
                )
            }
        }

        // 5 Categorized Character Rows (6 characters per row = 30 characters total)
        val gridModifier = Modifier
            .fillMaxWidth()
            .then(if (gridMaxHeight != null) Modifier.height(gridMaxHeight) else Modifier.weight(1f, fill = false))
            .verticalScroll(gridScrollState)

        Column(
            modifier = gridModifier,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            categories.forEachIndexed { rowIdx, (category, specs) ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = category.localizedLabel(strings.isFrench).uppercase(),
                        style = MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 1.1.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (category == ProfileAvatarCategory.DUNE) {
                            Color(0xFFF5B864)
                        } else {
                            CouchColors.TextMuted
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 12.dp),
                    ) {
                        specs.forEachIndexed { colIdx, spec ->
                            val isSelected = spec.id == selectedSpec.id
                            val cellRequester = gridRequesters[rowIdx][colIdx]
                            val isInitialFocusCell = rowIdx == selectedCoords.first && colIdx == selectedCoords.second
                            val upTarget = if (rowIdx == 0) {
                                primaryBtnFocus
                            } else {
                                gridRequesters[rowIdx - 1][colIdx.coerceAtMost(gridRequesters[rowIdx - 1].lastIndex)]
                            }
                            val downTarget = if (rowIdx < categories.lastIndex) {
                                gridRequesters[rowIdx + 1][colIdx.coerceAtMost(gridRequesters[rowIdx + 1].lastIndex)]
                            } else {
                                FocusRequester.Cancel
                            }
                            val leftTarget = if (colIdx > 0) gridRequesters[rowIdx][colIdx - 1] else FocusRequester.Cancel
                            val rightTarget = if (colIdx < specs.lastIndex) gridRequesters[rowIdx][colIdx + 1] else FocusRequester.Cancel

                            CharacterAvatarTile(
                                spec = spec,
                                isFrench = strings.isFrench,
                                selected = isSelected,
                                onSelect = { onSelectAvatar(spec.id) },
                                onFocusStateChanged = { focused ->
                                    if (focused) {
                                        focusedRowIdx = rowIdx
                                        focusedSpec = spec
                                    } else if (focusedSpec?.id == spec.id) {
                                        focusedSpec = null
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(cellRequester)
                                    .then(
                                        if (isInitialFocusCell && initialFocusRequester != null) {
                                            Modifier.focusRequester(initialFocusRequester)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .focusProperties {
                                        up = upTarget
                                        down = downTarget
                                        left = leftTarget
                                        right = rightTarget
                                    },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun CharacterAvatarTile(
    spec: ProfileAvatarSpec,
    isFrench: Boolean,
    selected: Boolean,
    onSelect: () -> Unit,
    onFocusStateChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTvDevice.current
    val shape = RoundedCornerShape(12.dp)
    val drawable = remember(spec.id) { ProfileAvatarAssets.drawableFor(spec.id) }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        FocusableSurface(
            onClick = onSelect,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .onFocusChanged { onFocusStateChanged(it.isFocused) },
            shape = shape,
            containerColor = Color(0xFF171A24),
            focusedContainerColor = Color(0xFF171A24),
            border = if (selected) {
                BorderStroke(2.5.dp, CouchColors.WatchedEmerald)
            } else {
                BorderStroke(1.dp, Color(0x22FFFFFF))
            },
            focusedBorder = BorderStroke(if (isTv) 3.dp else 2.5.dp, Color.White),
            scaleOnFocus = if (isTv) 1.07f else 1.04f,
            showGlassSheen = false,
            contentAlignment = Alignment.Center,
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(drawable),
                    contentDescription = spec.localizedLabel(isFrench),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color(0xE60B0D14)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = CouchColors.WatchedEmerald,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        Text(
            text = spec.localizedLabel(isFrench),
            color = if (selected) Color.White else CouchColors.TextSecondary,
            fontSize = if (isTv) 11.5.sp else 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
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
                .padding(horizontal = if (isTv) 42.dp else 32.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = if (isTv) 880.dp else 820.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(0.90f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xF810131C))
                    .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(22.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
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
                    subtitle = strings.chooseYourCharacterSubtitle,
                    initialFocusRequester = initialFocus,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
