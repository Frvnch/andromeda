/*
 * Tabler Icons v3.34.1, https://github.com/tabler/tabler-icons
 *
 * MIT License
 *
 * Copyright (c) 2020-2024 Paweł Kuna
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package dev.seyfarth.tablericons.outlined

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import dev.seyfarth.tablericons.TablerIcons

private fun badgeIcon(name: String, vararg paths: String): ImageVector = ImageVector.Builder(
    name = "Outlined.$name",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    for (path in paths) {
        addPath(
            pathData = PathParser().parsePathString(path).toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
}.build()

private val badgeCcBadgeIcon by lazy {
    badgeIcon(
        "BadgeCc",
        "M3 5m0 2a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2z",
        "M10 10.5a1.5 1.5 0 0 0 -3 0v3a1.5 1.5 0 0 0 3 0",
        "M17 10.5a1.5 1.5 0 0 0 -3 0v3a1.5 1.5 0 0 0 3 0",
    )
}

val TablerIcons.Outlined.BadgeCc: ImageVector get() = badgeCcBadgeIcon

private val banBadgeIcon by lazy {
    badgeIcon(
        "Ban",
        "M12 12m-9 0a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
        "M5.7 5.7l12.6 12.6",
    )
}

val TablerIcons.Outlined.Ban: ImageVector get() = banBadgeIcon

private val boltBadgeIcon by lazy {
    badgeIcon(
        "Bolt",
        "M13 3l0 7l6 0l-8 11l0 -7l-6 0l8 -11",
    )
}

val TablerIcons.Outlined.Bolt: ImageVector get() = boltBadgeIcon

private val brightnessUpBadgeIcon by lazy {
    badgeIcon(
        "BrightnessUp",
        "M12 12m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
        "M12 5l0 -2",
        "M17 7l1.4 -1.4",
        "M19 12l2 0",
        "M17 17l1.4 1.4",
        "M12 19l0 2",
        "M7 17l-1.4 1.4",
        "M6 12l-2 0",
        "M7 7l-1.4 -1.4",
    )
}

val TablerIcons.Outlined.BrightnessUp: ImageVector get() = brightnessUpBadgeIcon

private val broadcastBadgeIcon by lazy {
    badgeIcon(
        "Broadcast",
        "M18.364 19.364a9 9 0 1 0 -12.728 0",
        "M15.536 16.536a5 5 0 1 0 -7.072 0",
        "M12 13m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
    )
}

val TablerIcons.Outlined.Broadcast: ImageVector get() = broadcastBadgeIcon

private val bugBadgeIcon by lazy {
    badgeIcon(
        "Bug",
        "M9 9v-1a3 3 0 0 1 6 0v1",
        "M8 9h8a6 6 0 0 1 1 3v3a5 5 0 0 1 -10 0v-3a6 6 0 0 1 1 -3",
        "M3 13l4 0",
        "M17 13l4 0",
        "M12 20l0 -6",
        "M4 19l3.35 -2",
        "M20 19l-3.35 -2",
        "M4 7l3.75 2.4",
        "M20 7l-3.75 2.4",
    )
}

val TablerIcons.Outlined.Bug: ImageVector get() = bugBadgeIcon

private val bulbBadgeIcon by lazy {
    badgeIcon(
        "Bulb",
        "M3 12h1m8 -9v1m8 8h1m-15.4 -6.4l.7 .7m12.1 -.7l-.7 .7",
        "M9 16a5 5 0 1 1 6 0a3.5 3.5 0 0 0 -1 3a2 2 0 0 1 -4 0a3.5 3.5 0 0 0 -1 -3",
        "M9.7 17l4.6 0",
    )
}

val TablerIcons.Outlined.Bulb: ImageVector get() = bulbBadgeIcon

private val crownBadgeIcon by lazy {
    badgeIcon(
        "Crown",
        "M12 6l4 6l5 -4l-2 10h-14l-2 -10l5 4z",
    )
}

val TablerIcons.Outlined.Crown: ImageVector get() = crownBadgeIcon

private val deviceDesktopBadgeIcon by lazy {
    badgeIcon(
        "DeviceDesktop",
        "M3 5a1 1 0 0 1 1 -1h16a1 1 0 0 1 1 1v10a1 1 0 0 1 -1 1h-16a1 1 0 0 1 -1 -1v-10z",
        "M7 20h10",
        "M9 16v4",
        "M15 16v4",
    )
}

val TablerIcons.Outlined.DeviceDesktop: ImageVector get() = deviceDesktopBadgeIcon

private val deviceFloppyBadgeIcon by lazy {
    badgeIcon(
        "DeviceFloppy",
        "M6 4h10l4 4v10a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2",
        "M12 14m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
        "M14 4l0 4l-6 0l0 -4",
    )
}

val TablerIcons.Outlined.DeviceFloppy: ImageVector get() = deviceFloppyBadgeIcon

private val discBadgeIcon by lazy {
    badgeIcon(
        "Disc",
        "M12 12m-9 0a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
        "M12 12m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        "M7 12a5 5 0 0 1 5 -5",
        "M12 17a5 5 0 0 0 5 -5",
    )
}

val TablerIcons.Outlined.Disc: ImageVector get() = discBadgeIcon

private val flagBadgeIcon by lazy {
    badgeIcon(
        "Flag",
        "M5 5a5 5 0 0 1 7 0a5 5 0 0 0 7 0v9a5 5 0 0 1 -7 0a5 5 0 0 0 -7 0v-9z",
        "M5 21v-7",
    )
}

val TablerIcons.Outlined.Flag: ImageVector get() = flagBadgeIcon

private val linkBadgeIcon by lazy {
    badgeIcon(
        "Link",
        "M9 15l6 -6",
        "M11 6l.463 -.536a5 5 0 0 1 7.071 7.072l-.534 .464",
        "M13 18l-.397 .534a5.068 5.068 0 0 1 -7.127 0a4.972 4.972 0 0 1 0 -7.071l.524 -.463",
    )
}

val TablerIcons.Outlined.Link: ImageVector get() = linkBadgeIcon

private val packageBadgeIcon by lazy {
    badgeIcon(
        "Package",
        "M12 3l8 4.5l0 9l-8 4.5l-8 -4.5l0 -9l8 -4.5",
        "M12 12l8 -4.5",
        "M12 12l0 9",
        "M12 12l-8 -4.5",
        "M16 5.25l-8 4.5",
    )
}

val TablerIcons.Outlined.Package: ImageVector get() = packageBadgeIcon

private val playerPlayBadgeIcon by lazy {
    badgeIcon(
        "PlayerPlay",
        "M7 4v16l13 -8z",
    )
}

val TablerIcons.Outlined.PlayerPlay: ImageVector get() = playerPlayBadgeIcon

private val trophyBadgeIcon by lazy {
    badgeIcon(
        "Trophy",
        "M8 21l8 0",
        "M12 17l0 4",
        "M7 4l10 0",
        "M17 4v8a5 5 0 0 1 -10 0v-8",
        "M5 9m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
        "M19 9m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
    )
}

val TablerIcons.Outlined.Trophy: ImageVector get() = trophyBadgeIcon

private val unlinkBadgeIcon by lazy {
    badgeIcon(
        "Unlink",
        "M17 22v-2",
        "M9 15l6 -6",
        "M11 6l.463 -.536a5 5 0 0 1 7.071 7.072l-.534 .464",
        "M13 18l-.397 .534a5.068 5.068 0 0 1 -7.127 0a4.972 4.972 0 0 1 0 -7.071l.524 -.463",
        "M20 17h2",
        "M2 7h2",
        "M7 2v2",
    )
}

val TablerIcons.Outlined.Unlink: ImageVector get() = unlinkBadgeIcon

private val userBadgeIcon by lazy {
    badgeIcon(
        "User",
        "M8 7a4 4 0 1 0 8 0a4 4 0 0 0 -8 0",
        "M6 21v-2a4 4 0 0 1 4 -4h4a4 4 0 0 1 4 4v2",
    )
}

val TablerIcons.Outlined.User: ImageVector get() = userBadgeIcon

private val volumeBadgeIcon by lazy {
    badgeIcon(
        "Volume",
        "M15 8a5 5 0 0 1 0 8",
        "M17.7 5a9 9 0 0 1 0 14",
        "M6 15h-2a1 1 0 0 1 -1 -1v-4a1 1 0 0 1 1 -1h2l3.5 -4.5a.8 .8 0 0 1 1.5 .5v14a.8 .8 0 0 1 -1.5 .5l-3.5 -4.5",
    )
}

val TablerIcons.Outlined.Volume: ImageVector get() = volumeBadgeIcon
