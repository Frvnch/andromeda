package dev.couchplay.shared.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Shared brand vector icons for Andromeda.
 */
object AndromedaIcons {
    /**
     * Global rounded-cap left back arrow (`24×24`, strokeWidth `2.5f`, round cap & join).
     * Shaft: `M20 12 H4`
     * Head:  `M11 5 L4 12 L11 19`
     */
    val BackArrow: ImageVector by lazy {
        ImageVector.Builder(
            name = "AndromedaBackArrow",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(20f, 12f)
                horizontalLineTo(4f)
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(11f, 5f)
                lineTo(4f, 12f)
                lineTo(11f, 19f)
            }
        }.build()
    }

    /** Matches macOS SF Symbol `play.fill`. */
    val PlayerPlay: ImageVector by lazy {
        ImageVector.Builder(
            name = "AndromedaPlayerPlay",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.4f,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7.5f, 5.2f)
                lineTo(18.8f, 12f)
                lineTo(7.5f, 18.8f)
                close()
            }
        }.build()
    }

    /** Matches macOS SF Symbol `pause.fill`. */
    val PlayerPause: ImageVector by lazy {
        ImageVector.Builder(
            name = "AndromedaPlayerPause",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(7.2f, 5f)
                horizontalLineTo(9.8f)
                quadTo(10.8f, 5f, 10.8f, 6f)
                verticalLineTo(18f)
                quadTo(10.8f, 19f, 9.8f, 19f)
                horizontalLineTo(7.2f)
                quadTo(6.2f, 19f, 6.2f, 18f)
                verticalLineTo(6f)
                quadTo(6.2f, 5f, 7.2f, 5f)
                close()
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(14.2f, 5f)
                horizontalLineTo(16.8f)
                quadTo(17.8f, 5f, 17.8f, 6f)
                verticalLineTo(18f)
                quadTo(17.8f, 19f, 16.8f, 19f)
                horizontalLineTo(14.2f)
                quadTo(13.2f, 19f, 13.2f, 18f)
                verticalLineTo(6f)
                quadTo(13.2f, 5f, 14.2f, 5f)
                close()
            }
        }.build()
    }

    /** Matches macOS SF Symbol `speaker.wave.2.fill`. */
    val PlayerVolumeUp: ImageVector by lazy {
        ImageVector.Builder(
            name = "AndromedaPlayerVolumeUp",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1f,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 9.2f)
                horizontalLineTo(7.2f)
                lineTo(11.6f, 5.4f)
                verticalLineTo(18.6f)
                lineTo(7.2f, 14.8f)
                horizontalLineTo(4f)
                close()
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(14.8f, 9.2f)
                curveTo(16.3f, 10.7f, 16.3f, 13.3f, 14.8f, 14.8f)
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(17.8f, 6.6f)
                curveTo(20.6f, 9.4f, 20.6f, 14.6f, 17.8f, 17.4f)
            }
        }.build()
    }

    /** Matches macOS SF Symbol `speaker.wave.1.fill`. */
    val PlayerVolumeDown: ImageVector by lazy {
        ImageVector.Builder(
            name = "AndromedaPlayerVolumeDown",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1f,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 9.2f)
                horizontalLineTo(7.2f)
                lineTo(11.6f, 5.4f)
                verticalLineTo(18.6f)
                lineTo(7.2f, 14.8f)
                horizontalLineTo(4f)
                close()
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(15f, 9f)
                curveTo(16.6f, 10.6f, 16.6f, 13.4f, 15f, 15f)
            }
        }.build()
    }

    /** Matches macOS SF Symbol `speaker.slash.fill`. */
    val PlayerVolumeOff: ImageVector by lazy {
        ImageVector.Builder(
            name = "AndromedaPlayerVolumeOff",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1f,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 9.2f)
                horizontalLineTo(7.2f)
                lineTo(11.6f, 5.4f)
                verticalLineTo(18.6f)
                lineTo(7.2f, 14.8f)
                horizontalLineTo(4f)
                close()
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(15f, 9f)
                lineTo(20f, 15f)
                moveTo(20f, 9f)
                lineTo(15f, 15f)
            }
        }.build()
    }

    /** Matches macOS SF Symbol `captions.bubble`. */
    val PlayerSubtitles: ImageVector by lazy {
        ImageVector.Builder(
            name = "AndromedaPlayerSubtitles",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6.2f, 4.5f)
                horizontalLineTo(17.8f)
                quadTo(21f, 4.5f, 21f, 7.7f)
                verticalLineTo(13.8f)
                quadTo(21f, 17f, 17.8f, 17f)
                horizontalLineTo(9.8f)
                lineTo(6f, 20.2f)
                verticalLineTo(17f)
                horizontalLineTo(6.2f)
                quadTo(3f, 17f, 3f, 13.8f)
                verticalLineTo(7.7f)
                quadTo(3f, 4.5f, 6.2f, 4.5f)
                close()
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(7.2f, 9.5f)
                horizontalLineTo(16.8f)
                moveTo(7.2f, 12.8f)
                horizontalLineTo(13.8f)
            }
        }.build()
    }

    /** Matches macOS SF Symbol `waveform`. */
    val PlayerAudio: ImageVector by lazy {
        ImageVector.Builder(
            name = "AndromedaPlayerAudio",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(4f, 10.5f)
                verticalLineTo(13.5f)
                moveTo(8f, 7f)
                verticalLineTo(17f)
                moveTo(12f, 4f)
                verticalLineTo(20f)
                moveTo(16f, 7.5f)
                verticalLineTo(16.5f)
                moveTo(20f, 10.2f)
                verticalLineTo(13.8f)
            }
        }.build()
    }

    /** Matches macOS SF Symbol `4k.tv` (rounded widescreen frame + stand + crisp 4K badge). */
    val PlayerQuality: ImageVector by lazy {
        ImageVector.Builder(
            name = "AndromedaPlayerQuality",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.8f, 5f)
                horizontalLineTo(19.2f)
                quadTo(21.5f, 5f, 21.5f, 7.3f)
                verticalLineTo(14.7f)
                quadTo(21.5f, 17f, 19.2f, 17f)
                horizontalLineTo(4.8f)
                quadTo(2.5f, 17f, 2.5f, 14.7f)
                verticalLineTo(7.3f)
                quadTo(2.5f, 5f, 4.8f, 5f)
                close()
                moveTo(8.5f, 19.8f)
                horizontalLineTo(15.5f)
            }
            // Crisp geometric "4"
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(10.1f, 8.6f)
                lineTo(7.4f, 11.9f)
                horizontalLineTo(11f)
                moveTo(10.1f, 8.6f)
                verticalLineTo(13.6f)
            }
            // Crisp geometric "K"
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(13.4f, 8.6f)
                verticalLineTo(13.6f)
                moveTo(16.6f, 8.6f)
                lineTo(13.6f, 11.1f)
                lineTo(16.6f, 13.6f)
            }
        }.build()
    }

    /** Matches macOS SF Symbol `server.rack`. */
    val PlayerServers: ImageVector by lazy {
        ImageVector.Builder(
            name = "AndromedaPlayerServers",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Top tray
                moveTo(5.2f, 4.5f)
                horizontalLineTo(18.8f)
                quadTo(20.8f, 4.5f, 20.8f, 6.5f)
                verticalLineTo(8.5f)
                quadTo(20.8f, 10.5f, 18.8f, 10.5f)
                horizontalLineTo(5.2f)
                quadTo(3.2f, 10.5f, 3.2f, 8.5f)
                verticalLineTo(6.5f)
                quadTo(3.2f, 4.5f, 5.2f, 4.5f)
                close()
                // Bottom tray
                moveTo(5.2f, 13.5f)
                horizontalLineTo(18.8f)
                quadTo(20.8f, 13.5f, 20.8f, 15.5f)
                verticalLineTo(17.5f)
                quadTo(20.8f, 19.5f, 18.8f, 19.5f)
                horizontalLineTo(5.2f)
                quadTo(3.2f, 19.5f, 3.2f, 17.5f)
                verticalLineTo(15.5f)
                quadTo(3.2f, 13.5f, 5.2f, 13.5f)
                close()
                // Right vents
                moveTo(11f, 7.5f)
                horizontalLineTo(17.5f)
                moveTo(11f, 16.5f)
                horizontalLineTo(17.5f)
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(6.8f, 7.5f)
                horizontalLineTo(6.85f)
                moveTo(6.8f, 16.5f)
                horizontalLineTo(6.85f)
            }
        }.build()
    }

    /** Matches macOS SF Symbol `list.bullet.below.rectangle`. */
    val PlayerEpisodes: ImageVector by lazy {
        ImageVector.Builder(
            name = "AndromedaPlayerEpisodes",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.5f, 4f)
                horizontalLineTo(18.5f)
                quadTo(20.5f, 4f, 20.5f, 6f)
                verticalLineTo(10.5f)
                quadTo(20.5f, 12.5f, 18.5f, 12.5f)
                horizontalLineTo(5.5f)
                quadTo(3.5f, 12.5f, 3.5f, 10.5f)
                verticalLineTo(6f)
                quadTo(3.5f, 4f, 5.5f, 4f)
                close()
                moveTo(8.5f, 16f)
                horizontalLineTo(19.5f)
                moveTo(8.5f, 19.6f)
                horizontalLineTo(19.5f)
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(4.6f, 16f)
                horizontalLineTo(4.65f)
                moveTo(4.6f, 19.6f)
                horizontalLineTo(4.65f)
            }
        }.build()
    }

    /** Matches macOS SF Symbol `person.2.fill`. */
    val PlayerWatchParty: ImageVector by lazy {
        ImageVector.Builder(
            name = "AndromedaPlayerWatchParty",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            // Front person head & shoulders
            path(fill = SolidColor(Color.Black)) {
                moveTo(9.2f, 5.8f)
                curveTo(11.1f, 5.8f, 12.4f, 7.1f, 12.4f, 9f)
                curveTo(12.4f, 10.9f, 11.1f, 12.2f, 9.2f, 12.2f)
                curveTo(7.3f, 12.2f, 6f, 10.9f, 6f, 9f)
                curveTo(6f, 7.1f, 7.3f, 5.8f, 9.2f, 5.8f)
                close()
                moveTo(3f, 18.8f)
                curveTo(3f, 15.2f, 5.7f, 13.4f, 9.2f, 13.4f)
                curveTo(12.7f, 13.4f, 15.4f, 15.2f, 15.4f, 18.8f)
                close()
            }
            // Back person head & shoulders
            path(fill = SolidColor(Color.Black)) {
                moveTo(16f, 6.9f)
                curveTo(17.5f, 6.9f, 18.6f, 8f, 18.6f, 9.5f)
                curveTo(18.6f, 11f, 17.5f, 12.1f, 16f, 12.1f)
                curveTo(14.5f, 12.1f, 13.4f, 11f, 13.4f, 9.5f)
                curveTo(13.4f, 8f, 14.5f, 6.9f, 16f, 6.9f)
                close()
                moveTo(16.6f, 13.6f)
                curveTo(19.2f, 13.7f, 21.1f, 15.3f, 21.1f, 18.6f)
                horizontalLineTo(16.7f)
                curveTo(16.6f, 16.5f, 15.9f, 14.8f, 14.7f, 13.8f)
                curveTo(15.3f, 13.7f, 15.9f, 13.6f, 16.6f, 13.6f)
                close()
            }
        }.build()
    }

    /** Matches macOS SF Symbol `arrow.up.left.and.arrow.down.right`. */
    val PlayerFullscreenEnter: ImageVector by lazy {
        ImageVector.Builder(
            name = "AndromedaPlayerFullscreenEnter",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(10.2f, 10.2f)
                lineTo(4.5f, 4.5f)
                moveTo(4.5f, 9.5f)
                verticalLineTo(4.5f)
                horizontalLineTo(9.5f)
                moveTo(13.8f, 13.8f)
                lineTo(19.5f, 19.5f)
                moveTo(14.5f, 19.5f)
                horizontalLineTo(19.5f)
                verticalLineTo(14.5f)
            }
        }.build()
    }

    /** Matches macOS SF Symbol `arrow.down.right.and.arrow.up.left`. */
    val PlayerFullscreenExit: ImageVector by lazy {
        ImageVector.Builder(
            name = "AndromedaPlayerFullscreenExit",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.2f, 4.2f)
                lineTo(10f, 10f)
                moveTo(5.2f, 10f)
                horizontalLineTo(10f)
                verticalLineTo(5.2f)
                moveTo(19.8f, 19.8f)
                lineTo(14f, 14f)
                moveTo(18.8f, 14f)
                horizontalLineTo(14f)
                verticalLineTo(18.8f)
            }
        }.build()
    }

    /** Matches macOS SF Symbol `xmark`. */
    val PlayerClose: ImageVector by lazy {
        ImageVector.Builder(
            name = "AndromedaPlayerClose",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(6f, 6f)
                lineTo(18f, 18f)
                moveTo(18f, 6f)
                lineTo(6f, 18f)
            }
        }.build()
    }
}
