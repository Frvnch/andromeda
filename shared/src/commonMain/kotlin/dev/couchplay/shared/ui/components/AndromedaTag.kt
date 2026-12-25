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
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
 * Bold monochromatic semantic pictograms (`32×32` viewport, solid fill with even-odd cutouts)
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
            LIVE_SIGNAL -> TagMarkVectors.liveSignal
            CALENDAR -> TagMarkVectors.calendar
            HOURGLASS -> TagMarkVectors.hourglass
            CLAPPER -> TagMarkVectors.clapper
            EYE -> TagMarkVectors.eye
            EYE_OFF -> TagMarkVectors.eyeOff
            CHECK -> TagMarkVectors.check
            DOUBLE_CHECK -> TagMarkVectors.doubleCheck
            LINK -> TagMarkVectors.link
            UNLINK -> TagMarkVectors.unlink
            BAN -> TagMarkVectors.ban
            CROWN -> TagMarkVectors.crown
            USER -> TagMarkVectors.user
            HEART -> TagMarkVectors.heart
            TROPHY -> TagMarkVectors.trophy
            BOLT -> TagMarkVectors.bolt
            RESOLUTION_FRAME -> TagMarkVectors.resolutionFrame
            SUN_PRISM -> TagMarkVectors.sunPrism
            SPEAKER_WAVE -> TagMarkVectors.speakerWave
            SUBTITLES_CC -> TagMarkVectors.subtitlesCc
            GLOBE -> TagMarkVectors.globe
            HARD_DRIVE -> TagMarkVectors.hardDrive
            DISC -> TagMarkVectors.disc
            REPLAY -> TagMarkVectors.replay
            BOOKMARK -> TagMarkVectors.bookmark
            PACKAGE_BOX -> TagMarkVectors.packageBox
            BUG -> TagMarkVectors.bug
            PLAY_CIRCLE -> TagMarkVectors.playCircle
            LIGHTBULB -> TagMarkVectors.lightbulb
            CHAT_BUBBLE -> TagMarkVectors.chatBubble
            CLOCK -> TagMarkVectors.clock
            FLAG -> TagMarkVectors.flag
            DEVICE -> TagMarkVectors.device
            SPARKLE -> TagMarkVectors.sparkle
            NONE -> null
        }
}

private inline fun buildTagIcon(
    name: String,
    fillType: PathFillType = PathFillType.NonZero,
    block: PathBuilder.() -> Unit,
): ImageVector = ImageVector.Builder(
    name = "AndromedaTag_$name",
    defaultWidth = 32.dp,
    defaultHeight = 32.dp,
    viewportWidth = 32f,
    viewportHeight = 32f,
).apply {
    path(
        fill = SolidColor(Color.White),
        pathFillType = fillType,
        pathBuilder = block,
    )
}.build()

private object TagMarkVectors {
    val liveSignal: ImageVector by lazy {
        buildTagIcon("LiveSignal") {
            // Center dot
            moveTo(16f, 12.4f)
            curveTo(17.99f, 12.4f, 19.6f, 14.01f, 19.6f, 16f)
            curveTo(19.6f, 17.99f, 17.99f, 19.6f, 16f, 19.6f)
            curveTo(14.01f, 19.6f, 12.4f, 17.99f, 12.4f, 16f)
            curveTo(12.4f, 14.01f, 14.01f, 12.4f, 16f, 12.4f); close()
            // Inner left arc
            moveTo(10.1f, 10.1f)
            curveTo(6.85f, 13.35f, 6.85f, 18.65f, 10.1f, 21.9f)
            lineTo(12.1f, 19.9f)
            curveTo(9.95f, 17.75f, 9.95f, 14.25f, 12.1f, 12.1f); close()
            // Inner right arc
            moveTo(21.9f, 10.1f); lineTo(19.9f, 12.1f)
            curveTo(22.05f, 14.25f, 22.05f, 17.75f, 19.9f, 19.9f)
            lineTo(21.9f, 21.9f)
            curveTo(25.15f, 18.65f, 25.15f, 13.35f, 21.9f, 10.1f); close()
            // Outer left arc
            moveTo(6.1f, 6.1f)
            curveTo(0.63f, 11.57f, 0.63f, 20.43f, 6.1f, 25.9f)
            lineTo(8.1f, 23.9f)
            curveTo(3.74f, 19.54f, 3.74f, 12.46f, 8.1f, 8.1f); close()
            // Outer right arc
            moveTo(25.9f, 6.1f); lineTo(23.9f, 8.1f)
            curveTo(28.26f, 12.46f, 28.26f, 19.54f, 23.9f, 23.9f)
            lineTo(25.9f, 25.9f)
            curveTo(31.37f, 20.43f, 31.37f, 11.57f, 25.9f, 6.1f); close()
        }
    }

    val calendar: ImageVector by lazy {
        buildTagIcon("Calendar", fillType = PathFillType.EvenOdd) {
            // Outer frame with two top binding tabs
            moveTo(9f, 3f); lineTo(12.2f, 3f); lineTo(12.2f, 6.2f); lineTo(19.8f, 6.2f)
            lineTo(19.8f, 3f); lineTo(23f, 3f); lineTo(23f, 6.2f); lineTo(25.5f, 6.2f)
            curveTo(27.43f, 6.2f, 29f, 7.77f, 29f, 9.7f)
            lineTo(29f, 25.5f)
            curveTo(29f, 27.43f, 27.43f, 29f, 25.5f, 29f)
            lineTo(6.5f, 29f)
            curveTo(4.57f, 29f, 3f, 27.43f, 3f, 25.5f)
            lineTo(3f, 9.7f)
            curveTo(3f, 7.77f, 4.57f, 6.2f, 6.5f, 6.2f)
            lineTo(9f, 6.2f); close()
            // Inner body cutout (leaves bold header bar)
            moveTo(6.5f, 12.5f); lineTo(25.5f, 12.5f); lineTo(25.5f, 25.4f); lineTo(6.5f, 25.4f); close()
            // Bold 2x2 date squares (re-filled inside cutout by EvenOdd)
            moveTo(9.2f, 14.8f); lineTo(14.2f, 14.8f); lineTo(14.2f, 18.6f); lineTo(9.2f, 18.6f); close()
            moveTo(17.8f, 14.8f); lineTo(22.8f, 14.8f); lineTo(22.8f, 18.6f); lineTo(17.8f, 18.6f); close()
            moveTo(9.2f, 20.4f); lineTo(14.2f, 20.4f); lineTo(14.2f, 23.6f); lineTo(9.2f, 23.6f); close()
            moveTo(17.8f, 20.4f); lineTo(22.8f, 20.4f); lineTo(22.8f, 23.6f); lineTo(17.8f, 23.6f); close()
        }
    }

    val hourglass: ImageVector by lazy {
        buildTagIcon("Hourglass", fillType = PathFillType.EvenOdd) {
            // Top cap bar
            moveTo(6f, 3f); lineTo(26f, 3f); lineTo(26f, 6.5f); lineTo(23.5f, 6.5f)
            lineTo(23.5f, 10f); lineTo(18.5f, 16f); lineTo(23.5f, 22f); lineTo(23.5f, 25.5f)
            lineTo(26f, 25.5f); lineTo(26f, 29f); lineTo(6f, 29f); lineTo(6f, 25.5f)
            lineTo(8.5f, 25.5f); lineTo(8.5f, 22f); lineTo(13.5f, 16f); lineTo(8.5f, 10f)
            lineTo(8.5f, 6.5f); lineTo(6f, 6.5f); close()
            // Top bulb cutout (leaves sand triangle in lower half of top bulb)
            moveTo(11.6f, 7f); lineTo(20.4f, 7f); lineTo(20.4f, 9.6f); lineTo(16f, 14.3f)
            lineTo(11.6f, 9.6f); close()
            // Top sand fill
            moveTo(13.3f, 9.5f); lineTo(18.7f, 9.5f); lineTo(16f, 12.6f); close()
            // Bottom bulb cutout
            moveTo(16f, 17.7f); lineTo(20.4f, 22.4f); lineTo(20.4f, 25f)
            lineTo(11.6f, 25f); lineTo(11.6f, 22.4f); close()
            // Bottom sand mound fill
            moveTo(16f, 20.4f); lineTo(20f, 24.7f); lineTo(12f, 24.7f); close()
        }
    }

    val clapper: ImageVector by lazy {
        buildTagIcon("Clapper", fillType = PathFillType.EvenOdd) {
            // Angled top slate
            moveTo(3.5f, 8.8f); lineTo(26.8f, 3.2f); lineTo(28.4f, 9.6f); lineTo(5.1f, 15.2f); close()
            // Diagonal stripe cutouts in top slate
            moveTo(8.4f, 7.6f); lineTo(11.4f, 6.9f); lineTo(9.8f, 14.1f); lineTo(6.8f, 14.8f); close()
            moveTo(15.2f, 6f); lineTo(18.2f, 5.3f); lineTo(16.6f, 12.4f); lineTo(13.6f, 13.1f); close()
            moveTo(22f, 4.4f); lineTo(25f, 3.6f); lineTo(23.4f, 10.8f); lineTo(20.4f, 11.5f); close()
            // Lower solid clapper body
            moveTo(4f, 13.5f); lineTo(28.5f, 13.5f); lineTo(28.5f, 25.6f)
            curveTo(28.5f, 27.4f, 27f, 28.8f, 25.2f, 28.8f)
            lineTo(7.3f, 28.8f)
            curveTo(5.5f, 28.8f, 4f, 27.4f, 4f, 25.6f); close()
            // Play triangle cutout
            moveTo(13.2f, 16.6f); lineTo(21.4f, 21.1f); lineTo(13.2f, 25.6f); close()
        }
    }

    val eye: ImageVector by lazy {
        buildTagIcon("Eye", fillType = PathFillType.EvenOdd) {
            // Almond eye silhouette
            moveTo(2.2f, 16f)
            curveTo(5.4f, 9.4f, 10.4f, 6.2f, 16f, 6.2f)
            curveTo(21.6f, 6.2f, 26.6f, 9.4f, 29.8f, 16f)
            curveTo(26.6f, 22.6f, 21.6f, 25.8f, 16f, 25.8f)
            curveTo(10.4f, 25.8f, 5.4f, 22.6f, 2.2f, 16f); close()
            // Outer iris cutout
            moveTo(16f, 10f)
            curveTo(19.31f, 10f, 22f, 12.69f, 22f, 16f)
            curveTo(22f, 19.31f, 19.31f, 22f, 16f, 22f)
            curveTo(12.69f, 22f, 10f, 19.31f, 10f, 16f)
            curveTo(10f, 12.69f, 12.69f, 10f, 16f, 10f); close()
            // Solid pupil
            moveTo(16f, 12.8f)
            curveTo(17.77f, 12.8f, 19.2f, 14.23f, 19.2f, 16f)
            curveTo(19.2f, 17.77f, 17.77f, 19.2f, 16f, 19.2f)
            curveTo(14.23f, 19.2f, 12.8f, 17.77f, 12.8f, 16f)
            curveTo(12.8f, 14.23f, 14.23f, 12.8f, 16f, 12.8f); close()
        }
    }

    val eyeOff: ImageVector by lazy {
        buildTagIcon("EyeOff", fillType = PathFillType.EvenOdd) {
            // Almond eye silhouette
            moveTo(2.2f, 16f)
            curveTo(5.4f, 9.4f, 10.4f, 6.2f, 16f, 6.2f)
            curveTo(21.6f, 6.2f, 26.6f, 9.4f, 29.8f, 16f)
            curveTo(26.6f, 22.6f, 21.6f, 25.8f, 16f, 25.8f)
            curveTo(10.4f, 25.8f, 5.4f, 22.6f, 2.2f, 16f); close()
            // Iris cutout
            moveTo(16f, 10.5f)
            curveTo(19.04f, 10.5f, 21.5f, 12.96f, 21.5f, 16f)
            curveTo(21.5f, 19.04f, 19.04f, 21.5f, 16f, 21.5f)
            curveTo(12.96f, 21.5f, 10.5f, 19.04f, 10.5f, 16f)
            curveTo(10.5f, 12.96f, 12.96f, 10.5f, 16f, 10.5f); close()
            // Bold diagonal slash across the eye
            moveTo(6.3f, 4f); lineTo(28f, 25.7f); lineTo(25.7f, 28f); lineTo(4f, 6.3f); close()
        }
    }

    val check: ImageVector by lazy {
        buildTagIcon("Check", fillType = PathFillType.EvenOdd) {
            moveTo(16f, 3.5f)
            curveTo(22.9f, 3.5f, 28.5f, 9.1f, 28.5f, 16f)
            curveTo(28.5f, 22.9f, 22.9f, 28.5f, 16f, 28.5f)
            curveTo(9.1f, 28.5f, 3.5f, 22.9f, 3.5f, 16f)
            curveTo(3.5f, 9.1f, 9.1f, 3.5f, 16f, 3.5f); close()
            moveTo(22.2f, 12.2f); lineTo(20.1f, 10.1f); lineTo(14.4f, 15.8f)
            lineTo(11.7f, 13.1f); lineTo(9.6f, 15.2f); lineTo(14.4f, 20f); close()
        }
    }

    val doubleCheck: ImageVector by lazy {
        buildTagIcon("DoubleCheck") {
            moveTo(11.5f, 23f); lineTo(5f, 16.5f); lineTo(7.4f, 14.1f); lineTo(11.5f, 18.2f)
            lineTo(20.8f, 8.9f); lineTo(23.2f, 11.3f); close()
            moveTo(18.7f, 23f); lineTo(16.5f, 20.8f); lineTo(18.9f, 18.4f)
            lineTo(26.4f, 10.9f); lineTo(28.7f, 13.2f); close()
        }
    }

    val link: ImageVector by lazy {
        buildTagIcon("Link", fillType = PathFillType.EvenOdd) {
            // Left capsule outer
            moveTo(4f, 16f)
            curveTo(4f, 11.9f, 7.3f, 8.6f, 11.4f, 8.6f)
            lineTo(15.2f, 8.6f); lineTo(15.2f, 12.2f); lineTo(11.4f, 12.2f)
            curveTo(9.3f, 12.2f, 7.6f, 13.9f, 7.6f, 16f)
            curveTo(7.6f, 18.1f, 9.3f, 19.8f, 11.4f, 19.8f)
            lineTo(15.2f, 19.8f); lineTo(15.2f, 23.4f); lineTo(11.4f, 23.4f)
            curveTo(7.3f, 23.4f, 4f, 20.1f, 4f, 16f); close()
            // Right capsule outer
            moveTo(28f, 16f)
            curveTo(28f, 20.1f, 24.7f, 23.4f, 20.6f, 23.4f)
            lineTo(16.8f, 23.4f); lineTo(16.8f, 19.8f); lineTo(20.6f, 19.8f)
            curveTo(22.7f, 19.8f, 24.4f, 18.1f, 24.4f, 16f)
            curveTo(24.4f, 13.9f, 22.7f, 12.2f, 20.6f, 12.2f)
            lineTo(16.8f, 12.2f); lineTo(16.8f, 8.6f); lineTo(20.6f, 8.6f)
            curveTo(24.7f, 8.6f, 28f, 11.9f, 28f, 16f); close()
            // Connecting bridge bar
            moveTo(11f, 14.2f); lineTo(21f, 14.2f); lineTo(21f, 17.8f); lineTo(11f, 17.8f); close()
        }
    }

    val unlink: ImageVector by lazy {
        buildTagIcon("Unlink") {
            // Left disconnected capsule
            moveTo(3.2f, 16f)
            curveTo(3.2f, 11.9f, 6.5f, 8.6f, 10.6f, 8.6f)
            lineTo(13.6f, 8.6f); lineTo(13.6f, 12.2f); lineTo(10.6f, 12.2f)
            curveTo(8.5f, 12.2f, 6.8f, 13.9f, 6.8f, 16f)
            curveTo(6.8f, 18.1f, 8.5f, 19.8f, 10.6f, 19.8f)
            lineTo(13.6f, 19.8f); lineTo(13.6f, 23.4f); lineTo(10.6f, 23.4f)
            curveTo(6.5f, 23.4f, 3.2f, 20.1f, 3.2f, 16f); close()
            // Right disconnected capsule
            moveTo(28.8f, 16f)
            curveTo(28.8f, 20.1f, 25.5f, 23.4f, 21.4f, 23.4f)
            lineTo(18.4f, 23.4f); lineTo(18.4f, 19.8f); lineTo(21.4f, 19.8f)
            curveTo(23.5f, 19.8f, 25.2f, 18.1f, 25.2f, 16f)
            curveTo(25.2f, 13.9f, 23.5f, 12.2f, 21.4f, 12.2f)
            lineTo(18.4f, 12.2f); lineTo(18.4f, 8.6f); lineTo(21.4f, 8.6f)
            curveTo(25.5f, 8.6f, 28.8f, 11.9f, 28.8f, 16f); close()
            // Diagonal break bar
            moveTo(19.5f, 5f); lineTo(22.5f, 5f); lineTo(12.5f, 27f); lineTo(9.5f, 27f); close()
        }
    }

    val ban: ImageVector by lazy {
        buildTagIcon("Ban", fillType = PathFillType.EvenOdd) {
            moveTo(16f, 3f)
            curveTo(23.18f, 3f, 29f, 8.82f, 29f, 16f)
            curveTo(29f, 23.18f, 23.18f, 29f, 16f, 29f)
            curveTo(8.82f, 29f, 3f, 23.18f, 3f, 16f)
            curveTo(3f, 8.82f, 8.82f, 3f, 16f, 3f); close()
            // Top-right semi cutout
            moveTo(16f, 7.2f)
            curveTo(20.86f, 7.2f, 24.8f, 11.14f, 24.8f, 16f)
            curveTo(24.8f, 17.6f, 24.37f, 19.1f, 23.62f, 20.4f)
            lineTo(11.6f, 8.38f)
            curveTo(12.9f, 7.63f, 14.4f, 7.2f, 16f, 7.2f); close()
            // Bottom-left semi cutout
            moveTo(8.38f, 11.6f); lineTo(20.4f, 23.62f)
            curveTo(19.1f, 24.37f, 17.6f, 24.8f, 16f, 24.8f)
            curveTo(11.14f, 24.8f, 7.2f, 20.86f, 7.2f, 16f)
            curveTo(7.2f, 14.4f, 7.63f, 12.9f, 8.38f, 11.6f); close()
        }
    }

    val crown: ImageVector by lazy {
        buildTagIcon("Crown") {
            // Bold 3-point crown
            moveTo(3.5f, 9f); lineTo(10.5f, 14.8f); lineTo(16f, 5.5f)
            lineTo(21.5f, 14.8f); lineTo(28.5f, 9f); lineTo(26f, 22.8f)
            lineTo(6f, 22.8f); close()
            // Base bar
            moveTo(6f, 24.8f); lineTo(26f, 24.8f); lineTo(26f, 28f); lineTo(6f, 28f); close()
        }
    }

    val user: ImageVector by lazy {
        buildTagIcon("User") {
            // Head circle
            moveTo(16f, 4f)
            curveTo(19.59f, 4f, 22.5f, 6.91f, 22.5f, 10.5f)
            curveTo(22.5f, 14.09f, 19.59f, 17f, 16f, 17f)
            curveTo(12.41f, 17f, 9.5f, 14.09f, 9.5f, 10.5f)
            curveTo(9.5f, 6.91f, 12.41f, 4f, 16f, 4f); close()
            // Rounded shoulders body
            moveTo(5.2f, 28f)
            curveTo(5.2f, 22.2f, 9.9f, 18.8f, 16f, 18.8f)
            curveTo(22.1f, 18.8f, 26.8f, 22.2f, 26.8f, 28f); close()
        }
    }

    val heart: ImageVector by lazy {
        buildTagIcon("Heart") {
            moveTo(16f, 27.8f)
            curveTo(15.2f, 27.8f, 4f, 20.6f, 4f, 12.1f)
            curveTo(4f, 7.6f, 7.4f, 4.4f, 11.4f, 4.4f)
            curveTo(13.6f, 4.4f, 15.2f, 5.5f, 16f, 7.1f)
            curveTo(16.8f, 5.5f, 18.4f, 4.4f, 20.6f, 4.4f)
            curveTo(24.6f, 4.4f, 28f, 7.6f, 28f, 12.1f)
            curveTo(28f, 20.6f, 16.8f, 27.8f, 16f, 27.8f); close()
        }
    }

    val trophy: ImageVector by lazy {
        buildTagIcon("Trophy") {
            // Cup body
            moveTo(9f, 4f); lineTo(23f, 4f); lineTo(23f, 13.5f)
            curveTo(23f, 17.8f, 19.9f, 20.8f, 16f, 20.8f)
            curveTo(12.1f, 20.8f, 9f, 17.8f, 9f, 13.5f); close()
            // Left handle
            moveTo(4f, 6f); lineTo(8.4f, 6f); lineTo(8.4f, 13.6f)
            curveTo(5.6f, 13.2f, 4f, 11.4f, 4f, 8.6f); close()
            // Right handle
            moveTo(23.6f, 6f); lineTo(28f, 6f); lineTo(28f, 8.6f)
            curveTo(28f, 11.4f, 26.4f, 13.2f, 23.6f, 13.6f); close()
            // Stem & pedestal base
            moveTo(13.8f, 20.2f); lineTo(18.2f, 20.2f); lineTo(18.2f, 24.4f)
            lineTo(22.6f, 24.4f); lineTo(22.6f, 28f); lineTo(9.4f, 28f)
            lineTo(9.4f, 24.4f); lineTo(13.8f, 24.4f); close()
        }
    }

    val bolt: ImageVector by lazy {
        buildTagIcon("Bolt") {
            moveTo(18.4f, 3f); lineTo(6.5f, 18f); lineTo(14.6f, 18f)
            lineTo(13.6f, 29f); lineTo(25.5f, 14f); lineTo(17.4f, 14f); close()
        }
    }

    val resolutionFrame: ImageVector by lazy {
        buildTagIcon("ResolutionFrame", fillType = PathFillType.EvenOdd) {
            // Bold widescreen rounded frame
            moveTo(5.5f, 6f); lineTo(26.5f, 6f)
            curveTo(28.4f, 6f, 30f, 7.6f, 30f, 9.5f)
            lineTo(30f, 22.5f)
            curveTo(30f, 24.4f, 28.4f, 26f, 26.5f, 26f)
            lineTo(5.5f, 26f)
            curveTo(3.6f, 26f, 2f, 24.4f, 2f, 22.5f)
            lineTo(2f, 9.5f)
            curveTo(2f, 7.6f, 3.6f, 6f, 5.5f, 6f); close()
            // Inner screen cutout
            moveTo(6f, 10f); lineTo(26f, 10f); lineTo(26f, 22f); lineTo(6f, 22f); close()
            // Sharp inner aspect-ratio corner ticks (re-filled)
            moveTo(8.2f, 12.1f); lineTo(13.2f, 12.1f); lineTo(13.2f, 14.3f); lineTo(10.4f, 14.3f)
            lineTo(10.4f, 16.5f); lineTo(8.2f, 16.5f); close()
            moveTo(23.8f, 19.9f); lineTo(18.8f, 19.9f); lineTo(18.8f, 17.7f); lineTo(21.6f, 17.7f)
            lineTo(21.6f, 15.5f); lineTo(23.8f, 15.5f); close()
        }
    }

    val sunPrism: ImageVector by lazy {
        buildTagIcon("SunPrism") {
            // Bright center disc
            moveTo(16f, 10f)
            curveTo(19.31f, 10f, 22f, 12.69f, 22f, 16f)
            curveTo(22f, 19.31f, 19.31f, 22f, 16f, 22f)
            curveTo(12.69f, 22f, 10f, 19.31f, 10f, 16f)
            curveTo(10f, 12.69f, 12.69f, 10f, 16f, 10f); close()
            // 8 bold radiant rays
            moveTo(14.3f, 2.5f); lineTo(17.7f, 2.5f); lineTo(17.7f, 7.6f); lineTo(14.3f, 7.6f); close()
            moveTo(14.3f, 24.4f); lineTo(17.7f, 24.4f); lineTo(17.7f, 29.5f); lineTo(14.3f, 29.5f); close()
            moveTo(2.5f, 14.3f); lineTo(7.6f, 14.3f); lineTo(7.6f, 17.7f); lineTo(2.5f, 17.7f); close()
            moveTo(24.4f, 14.3f); lineTo(29.5f, 14.3f); lineTo(29.5f, 17.7f); lineTo(24.4f, 17.7f); close()
            moveTo(7.4f, 5.1f); lineTo(10.9f, 8.6f); lineTo(8.5f, 11f); lineTo(5f, 7.5f); close()
            moveTo(23.5f, 21f); lineTo(27f, 24.5f); lineTo(24.6f, 26.9f); lineTo(21.1f, 23.4f); close()
            moveTo(24.6f, 5.1f); lineTo(27f, 7.5f); lineTo(23.5f, 11f); lineTo(21.1f, 8.6f); close()
            moveTo(8.5f, 21f); lineTo(10.9f, 23.4f); lineTo(7.4f, 26.9f); lineTo(5f, 24.5f); close()
        }
    }

    val speakerWave: ImageVector by lazy {
        buildTagIcon("SpeakerWave") {
            // Speaker trapezoid + base block
            moveTo(3f, 11.4f); lineTo(9f, 11.4f); lineTo(16.6f, 5f); lineTo(16.6f, 27f)
            lineTo(9f, 20.6f); lineTo(3f, 20.6f); close()
            // Inner sound wave arc
            moveTo(19.6f, 10.6f)
            curveTo(22.4f, 13.4f, 22.4f, 18.6f, 19.6f, 21.4f)
            lineTo(21.7f, 23.5f)
            curveTo(25.7f, 19.5f, 25.7f, 12.5f, 21.7f, 8.5f); close()
            // Outer sound wave arc
            moveTo(24.2f, 6.2f)
            curveTo(29.8f, 11.8f, 29.8f, 20.2f, 24.2f, 25.8f)
            lineTo(26.3f, 27.9f)
            curveTo(33f, 21.2f, 33f, 10.8f, 26.3f, 4.1f); close()
        }
    }

    val subtitlesCc: ImageVector by lazy {
        buildTagIcon("SubtitlesCc", fillType = PathFillType.EvenOdd) {
            // Bold rounded caption rectangle
            moveTo(5.8f, 6f); lineTo(26.2f, 6f)
            curveTo(28.3f, 6f, 30f, 7.7f, 30f, 9.8f)
            lineTo(30f, 22.2f)
            curveTo(30f, 24.3f, 28.3f, 26f, 26.2f, 26f)
            lineTo(5.8f, 26f)
            curveTo(3.7f, 26f, 2f, 24.3f, 2f, 22.2f)
            lineTo(2f, 9.8f)
            curveTo(2f, 7.7f, 3.7f, 6f, 5.8f, 6f); close()
            // Top caption line cutouts
            moveTo(6.6f, 12.2f); lineTo(15.2f, 12.2f); lineTo(15.2f, 15.2f); lineTo(6.6f, 15.2f); close()
            moveTo(17.8f, 12.2f); lineTo(25.4f, 12.2f); lineTo(25.4f, 15.2f); lineTo(17.8f, 15.2f); close()
            // Bottom caption line cutouts
            moveTo(6.6f, 17.8f); lineTo(11.8f, 17.8f); lineTo(11.8f, 20.8f); lineTo(6.6f, 20.8f); close()
            moveTo(14.4f, 17.8f); lineTo(25.4f, 17.8f); lineTo(25.4f, 20.8f); lineTo(14.4f, 20.8f); close()
        }
    }

    val globe: ImageVector by lazy {
        buildTagIcon("Globe", fillType = PathFillType.EvenOdd) {
            // Outer sphere
            moveTo(16f, 3f)
            curveTo(23.18f, 3f, 29f, 8.82f, 29f, 16f)
            curveTo(29f, 23.18f, 23.18f, 29f, 16f, 29f)
            curveTo(8.82f, 29f, 3f, 23.18f, 3f, 16f)
            curveTo(3f, 8.82f, 8.82f, 3f, 16f, 3f); close()
            // Cutout interior bands (4 quadrants for ultra-crisp globe grid)
            // Top-left quadrant
            moveTo(6.8f, 14.3f); lineTo(10.8f, 14.3f)
            curveTo(11.2f, 10.6f, 12.5f, 7.6f, 14f, 6.2f)
            curveTo(10.1f, 7f, 7.3f, 10.3f, 6.8f, 14.3f); close()
            // Top-right quadrant
            moveTo(25.2f, 14.3f); lineTo(21.2f, 14.3f)
            curveTo(20.8f, 10.6f, 19.5f, 7.6f, 18f, 6.2f)
            curveTo(21.9f, 7f, 24.7f, 10.3f, 25.2f, 14.3f); close()
            // Bottom-left quadrant
            moveTo(6.8f, 17.7f); lineTo(10.8f, 17.7f)
            curveTo(11.2f, 21.4f, 12.5f, 24.4f, 14f, 25.8f)
            curveTo(10.1f, 25f, 7.3f, 21.7f, 6.8f, 17.7f); close()
            // Bottom-right quadrant
            moveTo(25.2f, 17.7f); lineTo(21.2f, 17.7f)
            curveTo(20.8f, 21.4f, 19.5f, 24.4f, 18f, 25.8f)
            curveTo(21.9f, 25f, 24.7f, 21.7f, 25.2f, 17.7f); close()
            // Center lens cutouts
            moveTo(13.6f, 14.3f); lineTo(18.4f, 14.3f)
            curveTo(18f, 11.4f, 17.1f, 8.8f, 16f, 7.4f)
            curveTo(14.9f, 8.8f, 14f, 11.4f, 13.6f, 14.3f); close()
            moveTo(13.6f, 17.7f); lineTo(18.4f, 17.7f)
            curveTo(18f, 20.6f, 17.1f, 23.2f, 16f, 24.6f)
            curveTo(14.9f, 23.2f, 14f, 20.6f, 13.6f, 17.7f); close()
        }
    }

    val hardDrive: ImageVector by lazy {
        buildTagIcon("HardDrive", fillType = PathFillType.EvenOdd) {
            // Slanted top chassis
            moveTo(6.5f, 5.5f); lineTo(25.5f, 5.5f); lineTo(28.5f, 16.5f); lineTo(3.5f, 16.5f); close()
            // Front drive face
            moveTo(3.5f, 18.2f); lineTo(28.5f, 18.2f); lineTo(28.5f, 25.4f)
            curveTo(28.5f, 26.8f, 27.3f, 28f, 25.9f, 28f)
            lineTo(6.1f, 28f)
            curveTo(4.7f, 28f, 3.5f, 26.8f, 3.5f, 25.4f); close()
            // LED indicator cutout
            moveTo(22.5f, 21.3f)
            curveTo(23.5f, 21.3f, 24.3f, 22.1f, 24.3f, 23.1f)
            curveTo(24.3f, 24.1f, 23.5f, 24.9f, 22.5f, 24.9f)
            curveTo(21.5f, 24.9f, 20.7f, 24.1f, 20.7f, 23.1f)
            curveTo(20.7f, 22.1f, 21.5f, 21.3f, 22.5f, 21.3f); close()
            // Slot bar cutout
            moveTo(7.4f, 21.8f); lineTo(18f, 21.8f); lineTo(18f, 24.4f); lineTo(7.4f, 24.4f); close()
        }
    }

    val disc: ImageVector by lazy {
        buildTagIcon("Disc", fillType = PathFillType.EvenOdd) {
            // Outer disc
            moveTo(16f, 3f)
            curveTo(23.18f, 3f, 29f, 8.82f, 29f, 16f)
            curveTo(29f, 23.18f, 23.18f, 29f, 16f, 29f)
            curveTo(8.82f, 29f, 3f, 23.18f, 3f, 16f)
            curveTo(3f, 8.82f, 8.82f, 3f, 16f, 3f); close()
            // Center spindle hole cutout
            moveTo(16f, 11.4f)
            curveTo(18.54f, 11.4f, 20.6f, 13.46f, 20.6f, 16f)
            curveTo(20.6f, 18.54f, 18.54f, 20.6f, 16f, 20.6f)
            curveTo(13.46f, 20.6f, 11.4f, 18.54f, 11.4f, 16f)
            curveTo(11.4f, 13.46f, 13.46f, 11.4f, 16f, 11.4f); close()
            // Optical sheen wedge cutout
            moveTo(16f, 6.2f); lineTo(22.2f, 8.8f); lineTo(19.6f, 11.4f)
            curveTo(18.6f, 10.6f, 17.4f, 10.1f, 16f, 10.1f); close()
        }
    }

    val replay: ImageVector by lazy {
        buildTagIcon("Replay") {
            // Bold 270-degree circular arrow arc
            moveTo(16f, 4.2f)
            curveTo(22.52f, 4.2f, 27.8f, 9.48f, 27.8f, 16f)
            curveTo(27.8f, 22.52f, 22.52f, 27.8f, 16f, 27.8f)
            curveTo(10.56f, 27.8f, 5.98f, 24.13f, 4.62f, 19.1f)
            lineTo(8.55f, 18.1f)
            curveTo(9.47f, 21.38f, 12.46f, 23.8f, 16f, 23.8f)
            curveTo(20.31f, 23.8f, 23.8f, 20.31f, 23.8f, 16f)
            curveTo(23.8f, 11.69f, 20.31f, 8.2f, 16f, 8.2f)
            curveTo(13.26f, 8.2f, 10.85f, 9.61f, 9.46f, 11.74f)
            lineTo(13.2f, 15.1f); lineTo(3.2f, 15.1f); lineTo(3.2f, 5.1f)
            lineTo(6.65f, 8.55f)
            curveTo(8.84f, 5.9f, 12.22f, 4.2f, 16f, 4.2f); close()
        }
    }

    val bookmark: ImageVector by lazy {
        buildTagIcon("Bookmark") {
            moveTo(8f, 3.5f); lineTo(24f, 3.5f)
            curveTo(25.38f, 3.5f, 26.5f, 4.62f, 26.5f, 6f)
            lineTo(26.5f, 28.5f); lineTo(16f, 22.3f); lineTo(5.5f, 28.5f)
            lineTo(5.5f, 6f)
            curveTo(5.5f, 4.62f, 6.62f, 3.5f, 8f, 3.5f); close()
        }
    }

    val packageBox: ImageVector by lazy {
        buildTagIcon("PackageBox", fillType = PathFillType.EvenOdd) {
            // Outer hexagon box
            moveTo(16f, 3f); lineTo(28f, 9.8f); lineTo(28f, 22.2f)
            lineTo(16f, 29f); lineTo(4f, 22.2f); lineTo(4f, 9.8f); close()
            // Top Y-seam cutout
            moveTo(16f, 15.2f); lineTo(25.2f, 10f); lineTo(26.2f, 11.8f)
            lineTo(17.1f, 17f); lineTo(17.1f, 26.6f); lineTo(14.9f, 26.6f)
            lineTo(14.9f, 17f); lineTo(5.8f, 11.8f); lineTo(6.8f, 10f); close()
        }
    }

    val bug: ImageVector by lazy {
        buildTagIcon("Bug") {
            // Head
            moveTo(16f, 6f)
            curveTo(18.5f, 6f, 20.5f, 7.9f, 20.5f, 10.3f)
            lineTo(11.5f, 10.3f)
            curveTo(11.5f, 7.9f, 13.5f, 6f, 16f, 6f); close()
            // Antennae
            moveTo(11.2f, 3.2f); lineTo(13.1f, 4.6f); lineTo(11.6f, 6.6f); lineTo(9.7f, 5.2f); close()
            moveTo(20.8f, 3.2f); lineTo(22.3f, 5.2f); lineTo(20.4f, 6.6f); lineTo(18.9f, 4.6f); close()
            // Body oval
            moveTo(16f, 11.8f)
            curveTo(20.4f, 11.8f, 23.6f, 15.4f, 23.6f, 20f)
            curveTo(23.6f, 24.8f, 20.4f, 28.4f, 16f, 28.4f)
            curveTo(11.6f, 28.4f, 8.4f, 24.8f, 8.4f, 20f)
            curveTo(8.4f, 15.4f, 11.6f, 11.8f, 16f, 11.8f); close()
            // Left legs
            moveTo(3.5f, 12.6f); lineTo(9.5f, 14.5f); lineTo(8.9f, 16.9f); lineTo(2.9f, 15f); close()
            moveTo(2.5f, 18.8f); lineTo(8.6f, 18.8f); lineTo(8.6f, 21.2f); lineTo(2.5f, 21.2f); close()
            moveTo(3.5f, 27.4f); lineTo(2.9f, 25f); lineTo(8.9f, 23.1f); lineTo(9.5f, 25.5f); close()
            // Right legs
            moveTo(28.5f, 12.6f); lineTo(29.1f, 15f); lineTo(23.1f, 16.9f); lineTo(22.5f, 14.5f); close()
            moveTo(23.4f, 18.8f); lineTo(29.5f, 18.8f); lineTo(29.5f, 21.2f); lineTo(23.4f, 21.2f); close()
            moveTo(28.5f, 27.4f); lineTo(22.5f, 25.5f); lineTo(23.1f, 23.1f); lineTo(29.1f, 25f); close()
        }
    }

    val playCircle: ImageVector by lazy {
        buildTagIcon("PlayCircle", fillType = PathFillType.EvenOdd) {
            moveTo(16f, 3f)
            curveTo(23.18f, 3f, 29f, 8.82f, 29f, 16f)
            curveTo(29f, 23.18f, 23.18f, 29f, 16f, 29f)
            curveTo(8.82f, 29f, 3f, 23.18f, 3f, 16f)
            curveTo(3f, 8.82f, 8.82f, 3f, 16f, 3f); close()
            // Play triangle cutout
            moveTo(12.6f, 9.8f); lineTo(22.6f, 16f); lineTo(12.6f, 22.2f); close()
        }
    }

    val lightbulb: ImageVector by lazy {
        buildTagIcon("Lightbulb") {
            // Bulb dome tapering to neck
            moveTo(16f, 3f)
            curveTo(21.2f, 3f, 25.2f, 7f, 25.2f, 12.1f)
            curveTo(25.2f, 15.6f, 23.3f, 18.4f, 20.6f, 20.2f)
            lineTo(20.6f, 22.4f); lineTo(11.4f, 22.4f); lineTo(11.4f, 20.2f)
            curveTo(8.7f, 18.4f, 6.8f, 15.6f, 6.8f, 12.1f)
            curveTo(6.8f, 7f, 10.8f, 3f, 16f, 3f); close()
            // Screw base bars
            moveTo(11.8f, 24.1f); lineTo(20.2f, 24.1f); lineTo(20.2f, 26.2f); lineTo(11.8f, 26.2f); close()
            moveTo(13.2f, 27.5f); lineTo(18.8f, 27.5f); lineTo(18.8f, 29.3f); lineTo(13.2f, 29.3f); close()
        }
    }

    val chatBubble: ImageVector by lazy {
        buildTagIcon("ChatBubble") {
            moveTo(6.5f, 4.5f); lineTo(25.5f, 4.5f)
            curveTo(27.7f, 4.5f, 29.5f, 6.3f, 29.5f, 8.5f)
            lineTo(29.5f, 19.5f)
            curveTo(29.5f, 21.7f, 27.7f, 23.5f, 25.5f, 23.5f)
            lineTo(13f, 23.5f); lineTo(6.5f, 28.8f); lineTo(6.5f, 23.5f)
            curveTo(4.3f, 23.5f, 2.5f, 21.7f, 2.5f, 19.5f)
            lineTo(2.5f, 8.5f)
            curveTo(2.5f, 6.3f, 4.3f, 4.5f, 6.5f, 4.5f); close()
        }
    }

    val clock: ImageVector by lazy {
        buildTagIcon("Clock", fillType = PathFillType.EvenOdd) {
            moveTo(16f, 3f)
            curveTo(23.18f, 3f, 29f, 8.82f, 29f, 16f)
            curveTo(29f, 23.18f, 23.18f, 29f, 16f, 29f)
            curveTo(8.82f, 29f, 3f, 23.18f, 3f, 16f)
            curveTo(3f, 8.82f, 8.82f, 3f, 16f, 3f); close()
            // 12-to-3 hands cutout
            moveTo(14.3f, 8.2f); lineTo(17.7f, 8.2f); lineTo(17.7f, 14.3f)
            lineTo(23.2f, 14.3f); lineTo(23.2f, 17.7f); lineTo(14.3f, 17.7f); close()
        }
    }

    val flag: ImageVector by lazy {
        buildTagIcon("Flag") {
            // Pole
            moveTo(6.5f, 3.5f); lineTo(10f, 3.5f); lineTo(10f, 28.5f); lineTo(6.5f, 28.5f); close()
            // Pennant banner
            moveTo(10f, 4.5f); lineTo(27.5f, 10.6f); lineTo(10f, 17.5f); close()
        }
    }

    val device: ImageVector by lazy {
        buildTagIcon("Device", fillType = PathFillType.EvenOdd) {
            moveTo(7f, 4f); lineTo(25f, 4f)
            curveTo(26.66f, 4f, 28f, 5.34f, 28f, 7f)
            lineTo(28f, 19f)
            curveTo(28f, 20.66f, 26.66f, 22f, 25f, 22f)
            lineTo(18.5f, 22f); lineTo(18.5f, 24.5f); lineTo(22.5f, 24.5f); lineTo(22.5f, 27f)
            lineTo(9.5f, 27f); lineTo(9.5f, 24.5f); lineTo(13.5f, 24.5f); lineTo(13.5f, 22f)
            lineTo(7f, 22f)
            curveTo(5.34f, 22f, 4f, 20.66f, 4f, 19f)
            lineTo(4f, 7f)
            curveTo(4f, 5.34f, 5.34f, 4f, 7f, 4f); close()
            moveTo(8.5f, 8.5f); lineTo(8.5f, 17.5f); lineTo(23.5f, 17.5f); lineTo(23.5f, 8.5f); close()
        }
    }

    val sparkle: ImageVector by lazy {
        buildTagIcon("Sparkle") {
            moveTo(16f, 3f)
            curveTo(17.2f, 10.2f, 21.8f, 14.8f, 29f, 16f)
            curveTo(21.8f, 17.2f, 17.2f, 21.8f, 16f, 29f)
            curveTo(14.8f, 21.8f, 10.2f, 17.2f, 3f, 16f)
            curveTo(10.2f, 14.8f, 14.8f, 10.2f, 16f, 3f); close()
        }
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
) {
    val isTv = LocalIsTvDevice.current
    val shape = RoundedCornerShape(if (compact) 7.dp else 8.dp)
    val iconVector = mark.vector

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
                end = if (iconVector != null) (if (compact) 6.dp else 8.dp) else (if (compact) 7.dp else 10.dp),
                top = if (compact) 3.dp else 5.dp,
                bottom = if (compact) 3.dp else 5.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp),
    ) {
        Text(
            text = text,
            color = tone.fg,
            fontSize = if (compact) (if (isTv) 12.sp else 10.sp) else 12.sp,
            lineHeight = if (compact) (if (isTv) 13.sp else 11.sp) else 13.sp,
            letterSpacing = if (compact) (-0.2).sp else (-0.25).sp,
            fontWeight = if (compact) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (iconVector != null) {
            Icon(
                imageVector = iconVector,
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
