package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.data.cloud.AdminFeedbackToastState
import dev.couchplay.shared.data.cloud.AdminUiState
import dev.couchplay.shared.data.cloud.FeedbackReportDto
import dev.couchplay.shared.data.cloud.SubmitFeedbackResult
import dev.couchplay.shared.platform.formatEpochDateTime
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.groupedSurface
import dev.couchplay.shared.ui.i18n.AppStrings
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class FeedbackCategoryOption(
    val id: String,
    val label: (AppStrings) -> String,
)

private val FEEDBACK_CATEGORY_OPTIONS = listOf(
    FeedbackCategoryOption("bug") { it.feedbackCatBug },
    FeedbackCategoryOption("playback") { it.feedbackCatPlayback },
    FeedbackCategoryOption("live_sports") { it.feedbackCatLiveSports },
    FeedbackCategoryOption("feature") { it.feedbackCatFeature },
    FeedbackCategoryOption("other") { it.feedbackCatOther },
)

private data class FeedbackQuickPreset(
    val categoryId: String,
    val label: (AppStrings) -> String,
)

private val FEEDBACK_QUICK_PRESETS = listOf(
    FeedbackQuickPreset("playback") { it.feedbackQuickStreamWontLoad },
    FeedbackQuickPreset("bug") { it.feedbackQuickAppLagging },
    FeedbackQuickPreset("playback") { it.feedbackQuickAudioSubtitles },
    FeedbackQuickPreset("live_sports") { it.feedbackQuickLiveSportsDown },
    FeedbackQuickPreset("bug") { it.feedbackQuickRemoteIssue },
)

internal fun feedbackCategoryDisplayName(category: String, strings: AppStrings): String = when (category.lowercase()) {
    "bug" -> strings.feedbackCatBug
    "playback" -> strings.feedbackCatPlayback
    "live_sports" -> strings.feedbackCatLiveSports
    "feature" -> strings.feedbackCatFeature
    else -> strings.feedbackCatOther
}

internal fun feedbackPlatformDisplayName(platform: String): String = when (platform.lowercase()) {
    "android-tv" -> "Android TV"
    "macos" -> "macOS"
    "windows" -> "Windows"
    else -> platform.ifBlank { "Andromeda" }
}

internal fun feedbackStatusDisplayName(status: String, strings: AppStrings): String = when (status.lowercase()) {
    "in_progress" -> strings.adminFeedbackStatusInProgress
    "resolved" -> strings.adminFeedbackStatusResolved
    else -> strings.adminFeedbackStatusOpen
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.userFeedbackSettingsItems(
    strings: AppStrings,
    isTv: Boolean,
    diagnosticsLabel: String,
    submitting: Boolean,
    onSubmitFeedback: suspend (category: String, subject: String, message: String) -> SubmitFeedbackResult,
) {
    item(key = "feedback_header", contentType = "feedback_header") {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = strings.feedbackTitle,
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp),
                color = Color.White,
            )
            Text(
                text = strings.feedbackSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = CouchColors.TextSecondary,
            )
        }
    }
    item(key = "feedback_divider", contentType = "divider") {
        HorizontalDivider(color = Color(0x14FFFFFF))
    }
    item(key = "feedback_form", contentType = "feedback_form") {
        val scope = rememberCoroutineScope()
        var selectedCategory by remember { mutableStateOf("playback") }
        var subjectDraft by remember { mutableStateOf("") }
        var messageDraft by remember { mutableStateOf("") }
        var feedbackError by remember { mutableStateOf<String?>(null) }
        var feedbackSuccess by remember { mutableStateOf<String?>(null) }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .groupedSurface(RoundedCornerShape(16.dp), Color(0xFF171822))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Category Selector Pills (clickable + D-pad focusable)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.feedbackCategoryLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FEEDBACK_CATEGORY_OPTIONS.forEach { option ->
                        val active = selectedCategory == option.id
                        FeedbackSelectableChip(
                            label = option.label(strings),
                            selected = active,
                            isTv = isTv,
                            onClick = {
                                selectedCategory = option.id
                                feedbackError = null
                            },
                        )
                    }
                }
            }

            // Quick-Pick Issue Chips (especially convenient on Android TV remote)
            if (isTv) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.feedbackQuickPickLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = CouchColors.TextSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FEEDBACK_QUICK_PRESETS.forEach { preset ->
                            val presetText = preset.label(strings)
                            FeedbackSelectableChip(
                                label = presetText,
                                selected = subjectDraft == presetText,
                                isTv = true,
                                subtle = true,
                                onClick = {
                                    selectedCategory = preset.categoryId
                                    subjectDraft = presetText
                                    if (messageDraft.isBlank()) {
                                        messageDraft = presetText
                                    } else if (!messageDraft.contains(presetText, ignoreCase = true)) {
                                        messageDraft = "$presetText — $messageDraft".take(2000)
                                    }
                                    feedbackError = null
                                    feedbackSuccess = null
                                },
                            )
                        }
                    }
                }
            }

            // Optional Short Title
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = strings.feedbackSubjectLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
                TvTextField(
                    value = subjectDraft,
                    onValueChange = {
                        subjectDraft = it
                        feedbackError = null
                        feedbackSuccess = null
                    },
                    placeholder = strings.feedbackSubjectPlaceholder,
                    maxChars = 140,
                )
            }

            // Required Description (multiline, works with Android TV native IME + desktop typing)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = strings.feedbackMessageLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                    Text(
                        text = "${messageDraft.length} / 2000",
                        fontSize = 11.5.sp,
                        color = if (messageDraft.length >= 1900) CouchColors.AccentStarlight else CouchColors.TextMuted,
                    )
                }
                TvTextField(
                    value = messageDraft,
                    onValueChange = {
                        messageDraft = it
                        feedbackError = null
                        feedbackSuccess = null
                    },
                    placeholder = strings.feedbackMessagePlaceholder,
                    singleLine = false,
                    minHeight = if (isTv) 96.dp else 120.dp,
                    maxLines = 6,
                    maxChars = 2000,
                )
            }

            // Subtle Safe Auto-Attached Diagnostics Line (no secrets/tokens)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = CouchColors.TextMuted,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "${strings.feedbackDiagnosticsNote} ($diagnosticsLabel)",
                    fontSize = 12.sp,
                    color = CouchColors.TextMuted,
                )
            }

            if (!feedbackError.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x22FF6B6B))
                        .border(1.dp, Color(0x4DFF6B6B), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = feedbackError.orEmpty(),
                        color = CouchColors.DangerCoral,
                        fontSize = 13.sp,
                    )
                }
            }

            if (!feedbackSuccess.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x2230D158))
                        .border(1.dp, Color(0x4D30D158), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = CouchColors.WatchedEmerald,
                        modifier = Modifier.size(17.dp),
                    )
                    Text(
                        text = feedbackSuccess.orEmpty(),
                        color = CouchColors.WatchedEmerald,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TvActionButton(
                    label = if (submitting) strings.feedbackSubmittingBtn else strings.feedbackSubmitBtn,
                    leadingIcon = Icons.AutoMirrored.Rounded.Send,
                    primary = true,
                    onClick = {
                        if (submitting) return@TvActionButton
                        if (messageDraft.trim().isEmpty()) {
                            feedbackError = strings.feedbackErrorEmptyMsg
                            feedbackSuccess = null
                            return@TvActionButton
                        }
                        feedbackError = null
                        feedbackSuccess = null
                        scope.launch {
                            val res = onSubmitFeedback(selectedCategory, subjectDraft, messageDraft)
                            if (res.success) {
                                subjectDraft = ""
                                messageDraft = ""
                                feedbackSuccess = strings.feedbackSuccessMsg
                            } else {
                                feedbackError = when {
                                    res.rateLimited -> strings.feedbackRateLimitedMsg
                                    res.error.isNotBlank() -> res.error
                                    else -> strings.feedbackErrorEmptyMsg
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.adminFeedbackInboxItems(
    adminUi: AdminUiState,
    strings: AppStrings,
    isTv: Boolean,
    onFilterChange: (status: String, unreadOnly: Boolean) -> Unit,
    onRefresh: () -> Unit,
    onUpdateReport: (reportId: String, isRead: Boolean?, status: String?, adminNote: String?) -> Unit,
    onDeleteReport: (reportId: String) -> Unit,
) {
    item(key = "admin_fb_toolbar", contentType = "admin_fb_toolbar") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .groupedSurface(RoundedCornerShape(16.dp), Color(0xFF171822))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = strings.adminFeedbackTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Text(
                        text = strings.adminFeedbackSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = CouchColors.TextSecondary,
                    )
                }
                TvActionButton(
                    label = if (adminUi.feedbackLoading) strings.adminRefreshingBtn else strings.adminRefreshBtn,
                    leadingIcon = Icons.Rounded.Refresh,
                    compact = true,
                    onClick = onRefresh,
                )
            }

            // Summary / Filter Pills: All | Unread | Open | In Progress | Resolved
            val isAll = !adminUi.feedbackUnreadOnly && adminUi.feedbackFilterStatus.equals("all", ignoreCase = true)
            val isUnread = adminUi.feedbackUnreadOnly
            val isOpen = !adminUi.feedbackUnreadOnly && adminUi.feedbackFilterStatus.equals("open", ignoreCase = true)
            val isInProg = !adminUi.feedbackUnreadOnly && adminUi.feedbackFilterStatus.equals("in_progress", ignoreCase = true)
            val isResolved = !adminUi.feedbackUnreadOnly && adminUi.feedbackFilterStatus.equals("resolved", ignoreCase = true)
            val displayedReports = adminUi.feedbackReports.filter { report ->
                val st = report.status.trim().lowercase()
                val isSolved = st == "resolved" || st == "solved" || st == "résolu" || st == "resolu"
                when {
                    isResolved -> isSolved
                    adminUi.feedbackFilterStatus.equals("all", ignoreCase = true) -> !isSolved
                    else -> st == adminUi.feedbackFilterStatus.trim().lowercase()
                }
            }.let { list ->
                if (isUnread) list.filter { !it.isRead } else list
            }
            val activeBadgeCount = when {
                adminUi.feedbackActiveCount > 0 -> adminUi.feedbackActiveCount
                isAll -> displayedReports.size
                else -> 0
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FeedbackSelectableChip(
                    label = if (activeBadgeCount > 0) {
                        "${strings.adminFeedbackFilterAll} ($activeBadgeCount)"
                    } else {
                        strings.adminFeedbackFilterAll
                    },
                    selected = isAll,
                    isTv = isTv,
                    onClick = { onFilterChange("all", false) },
                )
                FeedbackSelectableChip(
                    label = if (adminUi.feedbackUnreadCount > 0) {
                        "${strings.adminFeedbackFilterUnread} (${adminUi.feedbackUnreadCount})"
                    } else {
                        strings.adminFeedbackFilterUnread
                    },
                    selected = isUnread,
                    isTv = isTv,
                    highlightAccent = adminUi.feedbackUnreadCount > 0,
                    onClick = { onFilterChange("all", true) },
                )
                FeedbackSelectableChip(
                    label = if (adminUi.feedbackOpenCount > 0) {
                        "${strings.adminFeedbackFilterOpen} (${adminUi.feedbackOpenCount})"
                    } else {
                        strings.adminFeedbackFilterOpen
                    },
                    selected = isOpen,
                    isTv = isTv,
                    onClick = { onFilterChange("open", false) },
                )
                FeedbackSelectableChip(
                    label = strings.adminFeedbackFilterInProgress,
                    selected = isInProg,
                    isTv = isTv,
                    onClick = { onFilterChange("in_progress", false) },
                )
                FeedbackSelectableChip(
                    label = if (adminUi.feedbackResolvedCount > 0) {
                        "${strings.adminFeedbackFilterResolved} (${adminUi.feedbackResolvedCount})"
                    } else {
                        strings.adminFeedbackFilterResolved
                    },
                    selected = isResolved,
                    isTv = isTv,
                    onClick = { onFilterChange("resolved", false) },
                )
            }
        }
    }

    val isAllTab = !adminUi.feedbackUnreadOnly && adminUi.feedbackFilterStatus.equals("all", ignoreCase = true)
    val isResolvedTab = !adminUi.feedbackUnreadOnly && adminUi.feedbackFilterStatus.equals("resolved", ignoreCase = true)
    val visibleReports = adminUi.feedbackReports.filter { report ->
        val st = report.status.trim().lowercase()
        val isSolved = st == "resolved" || st == "solved" || st == "résolu" || st == "resolu"
        when {
            adminUi.feedbackUnreadOnly && report.isRead -> false
            isResolvedTab -> isSolved
            isAllTab -> !isSolved
            adminUi.feedbackUnreadOnly -> !isSolved
            else -> st == adminUi.feedbackFilterStatus.trim().lowercase()
        }
    }

    when {
        adminUi.feedbackLoading && visibleReports.isEmpty() -> {
            item(key = "admin_fb_loading", contentType = "loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
        visibleReports.isEmpty() -> {
            item(key = "admin_fb_empty", contentType = "empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .groupedSurface(RoundedCornerShape(16.dp), Color(0xFF171822))
                        .padding(28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = strings.adminFeedbackEmpty,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CouchColors.TextSecondary,
                    )
                }
            }
        }
        else -> {
            items(
                items = visibleReports,
                key = { "fb_${it.id}" },
                contentType = { "admin_feedback_card" },
            ) { report ->
                AdminFeedbackReportCard(
                    report = report,
                    strings = strings,
                    isTv = isTv,
                    onUpdate = { isRead, status, note ->
                        onUpdateReport(report.id, isRead, status, note)
                    },
                    onDelete = { onDeleteReport(report.id) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminFeedbackReportCard(
    report: FeedbackReportDto,
    strings: AppStrings,
    isTv: Boolean,
    onUpdate: (isRead: Boolean?, status: String?, adminNote: String?) -> Unit,
    onDelete: () -> Unit,
) {
    var noteDraft by remember(report.id, report.adminNote) { mutableStateOf(report.adminNote) }
    var confirmDelete by remember(report.id) { mutableStateOf(false) }

    val accent = LocalAndromedaAccent.current
    val statusColor = when (report.status.lowercase()) {
        "resolved" -> CouchColors.WatchedEmerald
        "in_progress" -> accent.primary
        else -> CouchColors.AccentStarlight
    }
    val statusBg = when (report.status.lowercase()) {
        "resolved" -> Color(0x2430D158)
        "in_progress" -> accent.soft
        else -> Color(0x24F5C518)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .groupedSurface(RoundedCornerShape(16.dp), CouchColors.SurfaceDark)
            .border(
                width = if (!report.isRead) 1.25.dp else 1.dp,
                color = if (!report.isRead) Color(0x66FF5B6E) else Color(0x16FFFFFF),
                shape = RoundedCornerShape(16.dp),
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Header Row: Unread Dot + Submitter + Status Badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                if (!report.isRead) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF5B6E)),
                    )
                }
                val submitter = buildString {
                    append(report.username.ifBlank { report.profileName }.ifBlank { "User" })
                    if (report.profileName.isNotBlank() &&
                        !report.profileName.equals(report.username, ignoreCase = true)
                    ) {
                        append(" (${report.profileName})")
                    }
                }
                Text(
                    text = submitter,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(statusBg)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = feedbackStatusDisplayName(report.status, strings),
                    color = statusColor,
                    fontSize = 11.5.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Metadata Pills: Category · Platform · Version · Timestamp
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FeedbackMetaBadge(feedbackCategoryDisplayName(report.category, strings), accent.soft, accent.primary)
            FeedbackMetaBadge(
                buildString {
                    append(feedbackPlatformDisplayName(report.platform))
                    if (report.appVersion.isNotBlank()) append(" · v${report.appVersion}")
                },
                Color(0x1CFFFFFF),
                CouchColors.TextSecondary,
            )
            if (report.createdAt > 0L) {
                FeedbackMetaBadge(
                    formatEpochDateTime(report.createdAt, strings.isFrench),
                    Color(0x14FFFFFF),
                    CouchColors.TextMuted,
                )
            }
        }

        if (report.subject.isNotBlank()) {
            Text(
                text = report.subject,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
        }

        Text(
            text = report.message,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFE6EAF5),
        )

        // Internal Admin Note Editor
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TvTextField(
                value = noteDraft,
                onValueChange = { noteDraft = it },
                placeholder = strings.adminFeedbackNotePlaceholder,
                maxChars = 1000,
                modifier = Modifier.weight(1f),
            )
            TvActionButton(
                label = strings.adminFeedbackSaveNoteBtn,
                compact = true,
                onClick = { onUpdate(true, null, noteDraft.trim()) },
            )
        }

        // Action Row: Mark Read/Unread · Status Switcher · Delete (with confirmation)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FeedbackSelectableChip(
                label = if (report.isRead) strings.adminFeedbackMarkUnread else strings.adminFeedbackMarkRead,
                selected = false,
                isTv = isTv,
                onClick = { onUpdate(!report.isRead, null, null) },
            )
            FeedbackSelectableChip(
                label = strings.adminFeedbackStatusOpen,
                selected = report.status == "open",
                isTv = isTv,
                onClick = { onUpdate(true, "open", null) },
            )
            FeedbackSelectableChip(
                label = strings.adminFeedbackStatusInProgress,
                selected = report.status == "in_progress",
                isTv = isTv,
                onClick = { onUpdate(true, "in_progress", null) },
            )
            FeedbackSelectableChip(
                label = strings.adminFeedbackStatusResolved,
                selected = report.status == "resolved",
                isTv = isTv,
                onClick = { onUpdate(true, "resolved", null) },
            )

            if (!confirmDelete) {
                FocusableSurface(
                    onClick = { confirmDelete = true },
                    shape = RoundedCornerShape(999.dp),
                    containerColor = Color(0x1CFF6B6B),
                    focusedContainerColor = Color(0x40FF6B6B),
                    border = BorderStroke(1.dp, Color(0x38FF6B6B)),
                    focusedBorder = BorderStroke(if (isTv) 2.5.dp else 1.5.dp, Color.White),
                    scaleOnFocus = 1.03f,
                    showGlassSheen = false,
                    recomposeContentOnFocus = false,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = CouchColors.DangerCoral,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = strings.adminFeedbackDeleteBtn,
                            color = CouchColors.DangerCoral,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            } else {
                FocusableSurface(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    shape = RoundedCornerShape(999.dp),
                    containerColor = CouchColors.DangerCoral,
                    focusedContainerColor = Color.White,
                    border = null,
                    focusedBorder = BorderStroke(if (isTv) 2.5.dp else 1.5.dp, Color.White),
                    scaleOnFocus = 1.04f,
                    showGlassSheen = false,
                ) { focused ->
                    Text(
                        text = strings.adminFeedbackConfirmDeleteBtn,
                        color = if (focused) CouchColors.BgVoid else Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                FeedbackSelectableChip(
                    label = strings.cancelBtn,
                    selected = false,
                    isTv = isTv,
                    onClick = { confirmDelete = false },
                )
            }
        }
    }
}

@Composable
private fun FeedbackMetaBadge(
    text: String,
    bgColor: Color,
    fgColor: Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = fgColor,
            fontSize = 11.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FeedbackSelectableChip(
    label: String,
    selected: Boolean,
    isTv: Boolean,
    subtle: Boolean = false,
    highlightAccent: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = when {
        selected -> Color.White
        highlightAccent -> Color(0x2AFF5B6E)
        subtle -> Color(0x12FFFFFF)
        else -> Color(0xFF1D202E)
    }
    val borderColor = when {
        selected -> Color.White
        highlightAccent -> Color(0x66FF5B6E)
        else -> Color(0x20FFFFFF)
    }
    FocusableSurface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        containerColor = bg,
        focusedContainerColor = if (selected) Color.White else Color(0xFF2B3044),
        border = BorderStroke(1.dp, borderColor),
        focusedBorder = BorderStroke(if (isTv) 2.5.dp else 1.5.dp, Color.White),
        scaleOnFocus = 1.03f,
        showGlassSheen = false,
    ) { focused ->
        val fg = when {
            selected -> CouchColors.BgVoid
            focused -> Color.White
            highlightAccent -> Color(0xFFFF8E9B)
            else -> CouchColors.TextSecondary
        }
        Text(
            text = label,
            color = fg,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

/**
 * Non-blocking in-app admin notification banner for newly arrived feedback / problem reports.
 * Shown strictly to verified admins outside active video playback; supports mouse click and TV D-pad.
 */
@Composable
fun AdminFeedbackToastBanner(
    toast: AdminFeedbackToastState,
    onView: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current

    // Auto-dismiss after 12s while leaving the unread badge intact in Settings / Admin
    LaunchedEffect(toast.report.id) {
        delay(12_000L)
        onDismiss()
    }

    val who = toast.report.username.ifBlank { toast.report.profileName }.ifBlank { "User" }
    val platformName = feedbackPlatformDisplayName(toast.report.platform)
    val headline = strings.adminFeedbackToastTitleTemplate
        .replace("{user}", who)
        .replace("{platform}", platformName)
    val subline = toast.report.subject.ifBlank {
        feedbackCategoryDisplayName(toast.report.category, strings)
    }

    Row(
        modifier = modifier
            .widthIn(max = 520.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xF5141723))
            .border(1.dp, Color(0x55FF5B6E), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color(0x2BFF5B6E)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = Color(0xFFFF6B7D),
                modifier = Modifier.size(18.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = headline,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subline,
                color = CouchColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        TvActionButton(
            label = strings.adminFeedbackToastViewBtn,
            primary = true,
            compact = true,
            onClick = onView,
        )

        FocusableSurface(
            onClick = onDismiss,
            modifier = Modifier.size(30.dp),
            shape = CircleShape,
            containerColor = Color(0x18FFFFFF),
            focusedContainerColor = Color.White,
            border = null,
            focusedBorder = BorderStroke(if (isTv) 2.dp else 1.5.dp, Color.White),
            contentAlignment = Alignment.Center,
        ) { focused ->
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = strings.adminFeedbackToastDismissBtn,
                tint = if (focused) CouchColors.BgVoid else CouchColors.TextSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
