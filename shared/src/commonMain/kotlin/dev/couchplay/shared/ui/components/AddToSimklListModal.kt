package dev.couchplay.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.couchplay.shared.data.simkl.SimklCustomList
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.screens.TvTextField
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent

private val ListGreen = Color(0xFF22C55E)
private val ListGreenInk = Color(0xFF051A0C)

/**
 * Pure OLED modal for adding/removing a Movie or TV Show across any of the user's Simkl custom lists,
 * with an inline expandable **Create New List** form that creates and adds in one click.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AddToSimklListModal(
    item: MediaItem,
    lists: List<SimklCustomList>,
    containingListIds: Set<Long>,
    simklConnected: Boolean,
    onToggleList: (listId: Long, listName: String) -> Unit,
    onCreateListAndAdd: (name: String, description: String, privacy: String, onDone: (Boolean) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val accent = LocalAndromedaAccent.current
    val focusTrapRegistry = LocalFocusTrapRegistry.current
    val overlayId = remember(item) { focusTrapRegistry.nextOverlayId("add_to_list_modal") }

    var showCreateForm by remember(lists.isEmpty()) { mutableStateOf(lists.isEmpty()) }
    var newName by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }
    var newPrivacy by remember { mutableStateOf("public") }
    var creating by remember { mutableStateOf(false) }

    val sortedLists = remember(lists) {
        lists.sortedWith(compareByDescending<SimklCustomList> { it.isOwnedByUser }.thenBy { it.name.lowercase() })
    }
    val initialFocus = remember { FocusRequester() }

    DisposableEffect(focusTrapRegistry, overlayId) {
        focusTrapRegistry.pushOverlay(
            OverlayTrapEntry(
                id = overlayId,
                dismissible = true,
                onDismiss = onDismiss,
                returnFocusRequester = null,
                blocksAppRoot = true,
            ),
        )
        onDispose { focusTrapRegistry.popOverlay(overlayId) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(96f)
            .background(Color.Black.copy(alpha = 0.78f))
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
            .clickable(enabled = !isTv, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 380.dp, max = 500.dp)
                .fillMaxWidth(0.9f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF0B0B0E))
                .border(1.dp, Color(0x2AFFFFFF), RoundedCornerShape(20.dp))
                .clickable(enabled = !isTv, onClick = {})
                .padding(horizontal = 24.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = strings.addToListModalTitle,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                    )
                    val subtitle = buildString {
                        append(item.title)
                        item.year?.let { append(" ($it)") }
                        append(" · ")
                        append(if (item.type == MediaType.SERIES) strings.mediaTypeTvShow else strings.mediaTypeMovie)
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = CouchColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FocusableSurface(
                    onClick = onDismiss,
                    modifier = Modifier.size(34.dp),
                    shape = CircleShape,
                    containerColor = Color(0x1CFFFFFF),
                    focusedContainerColor = accent.primary,
                    scaleOnFocus = 1.06f,
                    contentAlignment = Alignment.Center,
                ) { focused ->
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.closeBtn,
                        tint = if (focused) accent.onPrimary else Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            if (!simklConnected) {
                Text(
                    text = strings.listConnectSimklHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = accent.primary,
                )
            }

            HorizontalDivider(color = Color(0x18FFFFFF))

            if (sortedLists.isEmpty()) {
                Text(
                    text = strings.addToListEmptyHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CouchColors.TextSecondary,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(sortedLists, key = { it.id }) { list ->
                        val isInList = list.id in containingListIds
                        val count = maxOf(list.itemsCount, list.items.size)
                        val countText = if (count == 1) "1 ${strings.listTitlesCountSingular}" else "$count ${strings.listTitlesCountPlural}"
                        FocusableSurface(
                            onClick = { onToggleList(list.id, list.name) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (list.id == sortedLists.first().id) Modifier.focusRequester(initialFocus) else Modifier),
                            shape = RoundedCornerShape(12.dp),
                            containerColor = if (isInList) ListGreen.copy(alpha = 0.16f) else Color(0xFF15151A),
                            focusedContainerColor = if (isInList) ListGreen else accent.primary,
                            scaleOnFocus = 1.02f,
                        ) { focused ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (isInList && !focused) {
                                            Modifier.border(1.dp, ListGreen.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = list.name,
                                        color = when {
                                            focused && isInList -> ListGreenInk
                                            focused -> accent.onPrimary
                                            else -> Color.White
                                        },
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = countText,
                                        color = when {
                                            focused && isInList -> ListGreenInk.copy(alpha = 0.78f)
                                            focused -> accent.onPrimary.copy(alpha = 0.78f)
                                            else -> CouchColors.TextMuted
                                        },
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                focused && isInList -> ListGreenInk.copy(alpha = 0.18f)
                                                isInList -> ListGreen
                                                focused -> accent.onPrimary.copy(alpha = 0.16f)
                                                else -> Color(0x1CFFFFFF)
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (isInList) Icons.Rounded.Check else Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = when {
                                            focused && isInList -> ListGreenInk
                                            isInList -> ListGreenInk
                                            focused -> accent.onPrimary
                                            else -> Color.White
                                        },
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = Color(0x18FFFFFF))

            if (!showCreateForm) {
                TvActionButton(
                    label = strings.addToListNewBtn,
                    leadingIcon = Icons.Rounded.PlaylistAdd,
                    compact = true,
                    onClick = { showCreateForm = true },
                )
            } else {
                CreateListFormFields(
                    name = newName,
                    onNameChange = { newName = it },
                    description = newDesc,
                    onDescriptionChange = { newDesc = it },
                    privacy = newPrivacy,
                    onPrivacyChange = { newPrivacy = it },
                    submitting = creating,
                    submitLabel = strings.createListSubmitBtn,
                    onCancel = if (sortedLists.isNotEmpty()) ({ showCreateForm = false }) else onDismiss,
                    onSubmit = {
                        if (newName.trim().isNotEmpty() && !creating) {
                            creating = true
                            onCreateListAndAdd(newName.trim(), newDesc.trim(), newPrivacy) { ok ->
                                creating = false
                                if (ok) {
                                    newName = ""
                                    newDesc = ""
                                    showCreateForm = false
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}

/**
 * Reusable pure OLED dialog for creating a new custom list synced to Simkl.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CreateSimklListDialog(
    onCreate: (name: String, description: String, privacy: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val accent = LocalAndromedaAccent.current
    val focusTrapRegistry = LocalFocusTrapRegistry.current
    val overlayId = remember { focusTrapRegistry.nextOverlayId("create_simkl_list_dialog") }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf("public") }

    DisposableEffect(focusTrapRegistry, overlayId) {
        focusTrapRegistry.pushOverlay(
            OverlayTrapEntry(
                id = overlayId,
                dismissible = true,
                onDismiss = onDismiss,
                returnFocusRequester = null,
                blocksAppRoot = true,
            ),
        )
        onDispose { focusTrapRegistry.popOverlay(overlayId) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(96f)
            .background(Color.Black.copy(alpha = 0.78f))
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
            .clickable(enabled = !isTv, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 380.dp, max = 500.dp)
                .fillMaxWidth(0.9f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF0B0B0E))
                .border(1.dp, Color(0x2AFFFFFF), RoundedCornerShape(20.dp))
                .clickable(enabled = !isTv, onClick = {})
                .padding(horizontal = 24.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = strings.createListDialogTitle,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                )
                FocusableSurface(
                    onClick = onDismiss,
                    modifier = Modifier.size(34.dp),
                    shape = CircleShape,
                    containerColor = Color(0x1CFFFFFF),
                    focusedContainerColor = accent.primary,
                    scaleOnFocus = 1.06f,
                    contentAlignment = Alignment.Center,
                ) { focused ->
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.closeBtn,
                        tint = if (focused) accent.onPrimary else Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            CreateListFormFields(
                name = name,
                onNameChange = { name = it },
                description = description,
                onDescriptionChange = { description = it },
                privacy = privacy,
                onPrivacyChange = { privacy = it },
                submitting = false,
                submitLabel = strings.createListSubmitBtn,
                onCancel = onDismiss,
                onSubmit = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) {
                        onCreate(trimmed, description.trim(), privacy)
                        onDismiss()
                    }
                },
            )
        }
    }
}

@Composable
private fun CreateListFormFields(
    name: String,
    onNameChange: (String) -> Unit,
    description: String,
    onDescriptionChange: (String) -> Unit,
    privacy: String,
    onPrivacyChange: (String) -> Unit,
    submitting: Boolean,
    submitLabel: String,
    onCancel: () -> Unit,
    onSubmit: () -> Unit,
) {
    val strings = LocalAppStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = strings.createListNameLabel,
            color = CouchColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        TvTextField(
            value = name,
            onValueChange = onNameChange,
            placeholder = strings.createListNamePlaceholder,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = strings.createListDescLabel,
            color = CouchColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        TvTextField(
            value = description,
            onValueChange = onDescriptionChange,
            placeholder = strings.createListDescPlaceholder,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = strings.createListPrivacyLabel,
            color = CouchColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        SegmentedPillRow(
            options = listOf(
                "public" to strings.privacyPublic,
                "unlisted" to strings.privacyUnlisted,
                "private" to strings.privacyPrivate,
            ),
            selected = privacy,
            onSelect = onPrivacyChange,
        )
        Spacer(Modifier.size(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TvActionButton(
                label = strings.cancelBtn,
                compact = true,
                onClick = onCancel,
            )
            Spacer(Modifier.size(8.dp))
            val canSubmit = name.trim().isNotEmpty() && !submitting
            TvActionButton(
                label = if (submitting) "..." else submitLabel,
                primary = true,
                compact = true,
                modifier = Modifier.alpha(if (canSubmit) 1f else 0.45f),
                onClick = { if (canSubmit) onSubmit() },
            )
        }
    }
}
