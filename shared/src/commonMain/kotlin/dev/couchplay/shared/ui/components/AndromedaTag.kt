package dev.couchplay.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seyfarth.tablericons.TablerIcons
import dev.seyfarth.tablericons.outlined.BadgeCc
import dev.seyfarth.tablericons.outlined.Ban
import dev.seyfarth.tablericons.outlined.Bolt
import dev.seyfarth.tablericons.outlined.Bookmark
import dev.seyfarth.tablericons.outlined.BrightnessUp
import dev.seyfarth.tablericons.outlined.Broadcast
import dev.seyfarth.tablericons.outlined.Bug
import dev.seyfarth.tablericons.outlined.Bulb
import dev.seyfarth.tablericons.outlined.Calendar
import dev.seyfarth.tablericons.outlined.Check
import dev.seyfarth.tablericons.outlined.Checks
import dev.seyfarth.tablericons.outlined.Clock
import dev.seyfarth.tablericons.outlined.Crown
import dev.seyfarth.tablericons.outlined.DeviceDesktop
import dev.seyfarth.tablericons.outlined.DeviceFloppy
import dev.seyfarth.tablericons.outlined.DeviceTv
import dev.seyfarth.tablericons.outlined.Disc
import dev.seyfarth.tablericons.outlined.Eye
import dev.seyfarth.tablericons.outlined.EyeOff
import dev.seyfarth.tablericons.outlined.Flag
import dev.seyfarth.tablericons.outlined.Heart
import dev.seyfarth.tablericons.outlined.Link
import dev.seyfarth.tablericons.outlined.Message
import dev.seyfarth.tablericons.outlined.Movie
import dev.seyfarth.tablericons.outlined.Package
import dev.seyfarth.tablericons.outlined.PlayerPlay
import dev.seyfarth.tablericons.outlined.RotateClockwise
import dev.seyfarth.tablericons.outlined.Sparkles
import dev.seyfarth.tablericons.outlined.Trophy
import dev.seyfarth.tablericons.outlined.Unlink
import dev.seyfarth.tablericons.outlined.User
import dev.seyfarth.tablericons.outlined.Volume
import dev.seyfarth.tablericons.outlined.World

/**
 * Curated deep, richly saturated OLED-native matte palettes (borderless, zero blur, zero animation)
 * modeled on the Parallax Pills Option 4 Micro-Tilt Collage design system.
 */
enum class AndromedaTagTone(
    val bg: Color,
    val fg: Color,
    val defaultTilt: Float,
) {
    CRIMSON(bg = Color(0xFFDC143C), fg = Color(0xFFFFFFFF), defaultTilt = -1.8f),
    TANGERINE(bg = Color(0xFFD9480F), fg = Color(0xFFFFFFFF), defaultTilt = 1.8f),
    AMBER(bg = Color(0xFFC25E00), fg = Color(0xFFFFFFFF), defaultTilt = 1.6f),
    EMERALD(bg = Color(0xFF15803D), fg = Color(0xFFFFFFFF), defaultTilt = -1.8f),
    TEAL(bg = Color(0xFF0E7490), fg = Color(0xFFFFFFFF), defaultTilt = -1.6f),
    COBALT(bg = Color(0xFF1D4ED8), fg = Color(0xFFFFFFFF), defaultTilt = 1.7f),
    INDIGO(bg = Color(0xFF4338CA), fg = Color(0xFFFFFFFF), defaultTilt = -1.7f),
    VIOLET(bg = Color(0xFF6D28D9), fg = Color(0xFFFFFFFF), defaultTilt = -1.5f),
    MAGENTA(bg = Color(0xFFBE185D), fg = Color(0xFFFFFFFF), defaultTilt = -1.9f),
    RUBY(bg = Color(0xFF9F1239), fg = Color(0xFFFFFFFF), defaultTilt = 1.6f),
    SLATE(bg = Color(0xFF334155), fg = Color(0xFFF8FAFC), defaultTilt = 1.5f),
    CHARCOAL(bg = Color(0xFF23232A), fg = Color(0xFFE4E4E7), defaultTilt = -1.4f),
}

/**
 * Monochromatic icons
 * rendered on the right edge of [AndromedaTag].
 */
enum class AndromedaTagMark {
    LIVE_SIGNAL,
    CALENDAR,
    HOURGLASS,
    CLAPPER,
    EYE,
    EYE_OFF,
    CHECK,
    DOUBLE_CHECK,
    LINK,
    UNLINK,
    BAN,
    CROWN,
    USER,
    HEART,
    TROPHY,
    BOLT,
    RESOLUTION_FRAME,
    SUN_PRISM,
    SPEAKER_WAVE,
    SUBTITLES_CC,
    GLOBE,
    HARD_DRIVE,
    DISC,
    REPLAY,
    BOOKMARK,
    PACKAGE_BOX,
    BUG,
    PLAY_CIRCLE,
    LIGHTBULB,
    CHAT_BUBBLE,
    CLOCK,
    FLAG,
    DEVICE,
    SPARKLE,
    NONE;

    val vector: ImageVector?
        get() = when (this) {
            LIVE_SIGNAL -> TablerIcons.Outlined.Broadcast
            CALENDAR -> TablerIcons.Outlined.Calendar
            HOURGLASS -> TablerIcons.Outlined.Clock
            CLAPPER -> TablerIcons.Outlined.Movie
            EYE -> TablerIcons.Outlined.Eye
            EYE_OFF -> TablerIcons.Outlined.EyeOff
            CHECK -> TablerIcons.Outlined.Check
            DOUBLE_CHECK -> TablerIcons.Outlined.Checks
            LINK -> TablerIcons.Outlined.Link
            UNLINK -> TablerIcons.Outlined.Unlink
            BAN -> TablerIcons.Outlined.Ban
            CROWN -> TablerIcons.Outlined.Crown
            USER -> TablerIcons.Outlined.User
            HEART -> TablerIcons.Outlined.Heart
            TROPHY -> TablerIcons.Outlined.Trophy
            BOLT -> TablerIcons.Outlined.Bolt
            RESOLUTION_FRAME -> TablerIcons.Outlined.DeviceTv
            SUN_PRISM -> TablerIcons.Outlined.BrightnessUp
            SPEAKER_WAVE -> TablerIcons.Outlined.Volume
            SUBTITLES_CC -> TablerIcons.Outlined.BadgeCc
            GLOBE -> TablerIcons.Outlined.World
            HARD_DRIVE -> TablerIcons.Outlined.DeviceFloppy
            DISC -> TablerIcons.Outlined.Disc
            REPLAY -> TablerIcons.Outlined.RotateClockwise
            BOOKMARK -> TablerIcons.Outlined.Bookmark
            PACKAGE_BOX -> TablerIcons.Outlined.Package
            BUG -> TablerIcons.Outlined.Bug
            PLAY_CIRCLE -> TablerIcons.Outlined.PlayerPlay
            LIGHTBULB -> TablerIcons.Outlined.Bulb
            CHAT_BUBBLE -> TablerIcons.Outlined.Message
            CLOCK -> TablerIcons.Outlined.Clock
            FLAG -> TablerIcons.Outlined.Flag
            DEVICE -> TablerIcons.Outlined.DeviceDesktop
            SPARKLE -> TablerIcons.Outlined.Sparkles
            NONE -> null
        }
}

/**
 * Flat, borderless matte tag with tight left-aligned label, bold right-side monochrome SVG mark,
 * zero animation, and optional subtle static tilt for floating cards.
 */
@Composable
fun AndromedaTag(
    text: String,
    tone: AndromedaTagTone,
    modifier: Modifier = Modifier,
    mark: AndromedaTagMark = AndromedaTagMark.NONE,
    compact: Boolean = false,
    tilted: Boolean = false,
    tiltDegrees: Float = tone.defaultTilt,
    markPainter: Painter? = null,
) {
    val isTv = LocalIsTvDevice.current
    val shape = RoundedCornerShape(if (compact) 7.dp else 8.dp)
    val painter = markPainter ?: mark.vector?.let { rememberVectorPainter(it) }

    Row(
        modifier = modifier
            .then(
                if (tilted) {
                    Modifier.graphicsLayer {
                        rotationZ = tiltDegrees
                        this.shape = shape
                        clip = true
                    }
                } else {
                    Modifier.clip(shape)
                },
            )
            .background(tone.bg)
            .heightIn(min = if (compact) (if (isTv) 23.dp else 21.dp) else 26.dp)
            .padding(
                start = if (compact) 7.dp else 10.dp,
                end = if (painter != null) (if (compact) 6.dp else 8.dp) else (if (compact) 7.dp else 10.dp),
                top = if (compact) 3.dp else 5.dp,
                bottom = if (compact) 3.dp else 5.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp),
    ) {
        Text(
            text = text.uppercase(),
            color = tone.fg,
            fontSize = if (compact) (if (isTv) 12.sp else 10.sp) else 12.sp,
            lineHeight = if (compact) (if (isTv) 13.sp else 11.sp) else 13.sp,
            letterSpacing = if (compact) (-0.2).sp else (-0.25).sp,
            fontWeight = if (compact) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (painter != null) {
            Icon(
                painter = painter,
                contentDescription = null,
                tint = tone.fg,
                modifier = Modifier.size(if (compact) 11.dp else 13.dp),
            )
        }
    }
}

private val FILE_SIZE_TAG_REGEX = Regex("""\b\d+(\.\d+)?\s*(gb|mb|go|mo)\b""")
private val LANGUAGE_TAG_TOKENS = setOf(
    "en", "fr", "vostfr", "multi", "truefrench", "vf", "vfq", "vff", "es", "de", "ja", "it",
)

/** Maps a stream metadata tag label (EN/FR) to its deep matte tone and semantic pictogram. */
fun inferStreamTagStyle(raw: String): Pair<AndromedaTagTone, AndromedaTagMark> {
    val s = raw.trim().lowercase()
    return when {
        s.contains("instant") -> AndromedaTagTone.TANGERINE to AndromedaTagMark.BOLT
        s.contains("4k") || s.contains("2160") -> AndromedaTagTone.AMBER to AndromedaTagMark.RESOLUTION_FRAME
        s.contains("1080") || s.contains("720") || s == "sd" || s == "cam" ->
            AndromedaTagTone.SLATE to AndromedaTagMark.RESOLUTION_FRAME
        s.contains("dolby") || s == "dv" || s.contains("hdr") -> AndromedaTagTone.VIOLET to AndromedaTagMark.SUN_PRISM
        s.contains("atmos") || s.contains("truehd") || s.contains("dts") ||
            s.contains("5.1") || s.contains("7.1") || s.contains("aac") ||
            s.contains("ac3") || s.contains("flac") -> AndromedaTagTone.TEAL to AndromedaTagMark.SPEAKER_WAVE
        s.contains("forced") || s.contains("forcé") -> AndromedaTagTone.COBALT to AndromedaTagMark.SUBTITLES_CC
        s.contains("sub") || s.contains("sous-titre") -> AndromedaTagTone.CHARCOAL to AndromedaTagMark.SUBTITLES_CC
        s.contains("remux") || s.contains("bluray") || s.contains("blu-ray") ||
            s.contains("bdrip") || s.contains("web-dl") || s.contains("webrip") ->
            AndromedaTagTone.SLATE to AndromedaTagMark.DISC
        FILE_SIZE_TAG_REGEX.containsMatchIn(s) ->
            AndromedaTagTone.CHARCOAL to AndromedaTagMark.HARD_DRIVE
        s in LANGUAGE_TAG_TOKENS || s.contains("•") ->
            AndromedaTagTone.INDIGO to AndromedaTagMark.GLOBE
        else -> AndromedaTagTone.SLATE to AndromedaTagMark.SPARKLE
    }
}

/** Maps a generic card badge label (EN/FR) to its deep matte tone and semantic pictogram. */
fun inferCardBadgeStyle(raw: String): Pair<AndromedaTagTone, AndromedaTagMark> {
    val s = raw.trim().lowercase()
    return when {
        s.contains("live") || s.contains("direct") -> AndromedaTagTone.CRIMSON to AndromedaTagMark.LIVE_SIGNAL
        s.contains("airing") || s.contains("en cours") -> AndromedaTagTone.EMERALD to AndromedaTagMark.LIVE_SIGNAL
        s.contains("rewatch") || s.contains("revoir") -> AndromedaTagTone.TANGERINE to AndromedaTagMark.REPLAY
        s.contains("simkl") -> AndromedaTagTone.INDIGO to AndromedaTagMark.BOOKMARK
        s == "out" || s == "dispo" || s == "new" || s == "nouveau" ->
            AndromedaTagTone.TEAL to AndromedaTagMark.SPARKLE
        s.startsWith("#") -> AndromedaTagTone.MAGENTA to AndromedaTagMark.CROWN
        else -> AndromedaTagTone.SLATE to AndromedaTagMark.SPARKLE
    }
}
