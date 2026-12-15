package dev.couchplay.shared.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.model.CastMember
import dev.couchplay.shared.model.MediaSegment
import dev.couchplay.shared.model.MediaSegmentType
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent

/**
 * Flattens stacked / multi-line subtitle cues into a single crisp horizontal line so subtitles
 * never stack two layers tall or overlap on Android TV, macOS, or Windows.
 */
object SubtitleTextNormalizer {
    private val assPositionTagRegex = Regex("""\{\\(?:an|pos|move|org|fad|fade)[^}]*\}""")
    private val htmlBreakRegex = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val assNewlineRegex = Regex("""\\[Nn]""")
    private val multiSpaceRegex = Regex("""\s{2,}""")

    fun flattenToOneLine(raw: String): String {
        if (raw.isBlank()) return ""
        val cleaned = raw
            .replace(assPositionTagRegex, "")
            .replace(htmlBreakRegex, "\n")
            .replace(assNewlineRegex, "\n")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        val lines = cleaned
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (lines.isEmpty()) return ""
        if (lines.size == 1) return lines.first().replace(multiSpaceRegex, " ")

        val joined = buildString {
            lines.forEachIndexed { idx, line ->
                if (idx > 0) {
                    val prev = lines[idx - 1]
                    val isDialogue = line.startsWith("-") || line.startsWith("–") || line.startsWith("—") ||
                        prev.startsWith("-") || prev.startsWith("–") || prev.startsWith("—")
                    append(if (isDialogue) "  ·  " else " ")
                }
                append(line)
            }
        }
        return joined.replace(multiSpaceRegex, " ").trim()
    }
}

/**
 * Finds the active skippable segment (RECAP or INTRO) at the given playback position.
 */
fun activeSkippableSegment(segments: List<MediaSegment>, positionMs: Long): MediaSegment? {
    if (segments.isEmpty() || positionMs < 0L) return null
    return segments.firstOrNull { seg ->
        (seg.type == MediaSegmentType.RECAP || seg.type == MediaSegmentType.INTRO) &&
            positionMs >= seg.startMs &&
            positionMs < (seg.endMs - 1_000L)
    }
}

/**
 * Finds the credits start timestamp in ms if available, otherwise falls back to duration - 45s.
 */
fun effectiveCreditsStartMs(segments: List<MediaSegment>, durationMs: Long): Long? {
    if (durationMs <= 60_000L) return null
    val creditsSeg = segments.firstOrNull { it.type == MediaSegmentType.CREDITS && it.startMs > 30_000L }
    if (creditsSeg != null && creditsSeg.startMs < durationMs - 5_000L) {
        return creditsSeg.startMs
    }
    return (durationMs - 45_000L).coerceAtLeast(30_000L)
}

/**
 * Compact floating "Skip Recap" / "Skip Intro" pill above the bottom-right corner.
 * Displays the 1-press shortcut hint ("OK" on Android TV, "Space" on Desktop).
 */
@Composable
fun SkipSegmentOverlayPill(
    segment: MediaSegment,
    isTv: Boolean,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val accent = LocalAndromedaAccent.current
    val label = when (segment.type) {
        MediaSegmentType.RECAP -> strings.playerSkipRecap
        else -> strings.playerSkipIntro
    }

    FocusableSurface(
        onClick = onSkip,
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        containerColor = Color(0xEB0A0A0E),
        focusedContainerColor = accent.primary,
        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
        focusedBorder = BorderStroke(2.dp, Color.White),
        scaleOnFocus = 1.05f,
        showGlassSheen = false,
        contentAlignment = Alignment.Center,
    ) { focused ->
        val fg = if (focused) accent.onPrimary else Color.White
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = null,
                tint = if (focused) accent.onPrimary else accent.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                ),
                color = fg,
            )
        }
    }
}

/**
 * Sleek, non-blocking, spoiler-free Pause "X-Ray" Cast Strip showing top-billed 5–6 actors
 * from cached TMDB credits (zero blur, zero network fetch during pause).
 */
@Composable
fun PauseXRayCastStrip(
    castMembers: List<CastMember>,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val actors = castMembers.filterNot { it.isDirectorOrCreator }.take(6)
    if (actors.isEmpty()) return

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xCC0D1018))
            .border(0.75.dp, Color(0x24FFFFFF), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = strings.playerXRayCastTitle,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = CouchColors.TextMuted,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            actors.forEach { actor ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.width(156.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF232736))
                            .border(0.75.dp, Color(0x28FFFFFF), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        val url = actor.profileUrl
                        if (!url.isNullOrBlank()) {
                            ResilientCardImage(
                                url = url,
                                contentDescription = actor.name,
                                tvWidthPx = 96,
                                tvHeightPx = 96,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = actor.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = CouchColors.TextSecondary,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = actor.name,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (actor.role.isNotBlank()) {
                            Text(
                                text = actor.role,
                                fontSize = 10.5.sp,
                                color = CouchColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact Subtitle Delay controls (`-0.5s`, `-0.1s`, `Reset`, `+0.1s`, `+0.5s`) for the player's Subtitle menu.
 */
@Composable
fun SubtitleDelayControlsRow(
    currentOffsetMs: Long,
    onChangeOffsetMs: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val secVal = currentOffsetMs / 1000.0
    val formatted = run {
        val tenths = kotlin.math.round(secVal * 10.0).toInt()
        val sign = if (tenths > 0) "+" else if (tenths < 0) "-" else ""
        val abs = kotlin.math.abs(tenths)
        "$sign${abs / 10}.${abs % 10}s"
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "${strings.playerSubtitleDelayHeading}: $formatted",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = CouchColors.TextMuted,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                "-0.5s" to (currentOffsetMs - 500L),
                "-0.1s" to (currentOffsetMs - 100L),
                "0.0s" to 0L,
                "+0.1s" to (currentOffsetMs + 100L),
                "+0.5s" to (currentOffsetMs + 500L),
            ).forEach { (label, targetMs) ->
                val isResetActive = label == "0.0s" && currentOffsetMs == 0L
                FocusableSurface(
                    onClick = { onChangeOffsetMs(targetMs.coerceIn(-30_000L, 30_000L)) },
                    shape = RoundedCornerShape(10.dp),
                    containerColor = if (isResetActive) Color(0x30FFFFFF) else Color(0x14FFFFFF),
                    focusedContainerColor = CouchColors.FocusWhite,
                    border = BorderStroke(0.75.dp, Color(0x22FFFFFF)),
                    focusedBorder = BorderStroke(1.5.dp, Color.White),
                    scaleOnFocus = 1.04f,
                    showGlassSheen = false,
                    contentAlignment = Alignment.Center,
                ) { focused ->
                    Text(
                        text = label,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (focused) CouchColors.BgVoid else Color.White,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}
