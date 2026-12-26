package dev.seyfarth.tablericons.filled

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import dev.seyfarth.tablericons.TablerIcons

private var _bookmark: ImageVector? = null

val TablerIcons.Filled.Bookmark: ImageVector
    get() {
        _bookmark?.let { return it }
        return ImageVector.Builder(
            name = "Filled.Bookmark",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
            ) {
                moveTo(14f, 2f)
                arcToRelative(5f, 5f, 0f, false, true, 5f, 5f)
                verticalLineToRelative(14f)
                arcToRelative(1f, 1f, 0f, false, true, -1.555f, 0.832f)
                lineToRelative(-5.445f, -3.63f)
                lineToRelative(-5.444f, 3.63f)
                arcToRelative(1f, 1f, 0f, false, true, -1.55f, -0.72f)
                lineToRelative(-0.006f, -0.112f)
                verticalLineToRelative(-14f)
                arcToRelative(5f, 5f, 0f, false, true, 5f, -5f)
                horizontalLineToRelative(4f)
                close()
            }
        }.build().also { _bookmark = it }
    }

private var _circleCheck: ImageVector? = null

val TablerIcons.Filled.CircleCheck: ImageVector
    get() {
        _circleCheck?.let { return it }
        return ImageVector.Builder(
            name = "Filled.CircleCheck",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
            ) {
                moveTo(17f, 3.34f)
                arcToRelative(10f, 10f, 0f, true, true, -14.995f, 8.984f)
                lineToRelative(-0.005f, -0.324f)
                lineToRelative(0.005f, -0.324f)
                arcToRelative(10f, 10f, 0f, false, true, 14.995f, -8.336f)
                close()
                moveTo(15.707f, 9.293f)
                arcToRelative(1f, 1f, 0f, false, false, -1.32f, -0.083f)
                lineToRelative(-0.094f, 0.083f)
                lineToRelative(-3.293f, 3.292f)
                lineToRelative(-1.293f, -1.292f)
                lineToRelative(-0.094f, -0.083f)
                arcToRelative(1f, 1f, 0f, false, false, -1.403f, 1.403f)
                lineToRelative(0.083f, 0.094f)
                lineToRelative(2f, 2f)
                lineToRelative(0.094f, 0.083f)
                arcToRelative(1f, 1f, 0f, false, false, 1.226f, 0f)
                lineToRelative(0.094f, -0.083f)
                lineToRelative(4f, -4f)
                lineToRelative(0.083f, -0.094f)
                arcToRelative(1f, 1f, 0f, false, false, -0.083f, -1.32f)
                close()
            }
        }.build().also { _circleCheck = it }
    }

private var _heart: ImageVector? = null

val TablerIcons.Filled.Heart: ImageVector
    get() {
        _heart?.let { return it }
        return ImageVector.Builder(
            name = "Filled.Heart",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
            ) {
                moveTo(6.979f, 3.074f)
                arcToRelative(6f, 6f, 0f, false, true, 4.988f, 1.425f)
                lineToRelative(0.037f, 0.033f)
                lineToRelative(0.034f, -0.03f)
                arcToRelative(6f, 6f, 0f, false, true, 4.733f, -1.44f)
                lineToRelative(0.246f, 0.036f)
                arcToRelative(6f, 6f, 0f, false, true, 3.364f, 10.008f)
                lineToRelative(-0.18f, 0.185f)
                lineToRelative(-0.048f, 0.041f)
                lineToRelative(-7.45f, 7.379f)
                arcToRelative(1f, 1f, 0f, false, true, -1.313f, 0.082f)
                lineToRelative(-0.094f, -0.082f)
                lineToRelative(-7.493f, -7.422f)
                arcToRelative(6f, 6f, 0f, false, true, 3.176f, -10.215f)
                close()
            }
        }.build().also { _heart = it }
    }

private var _playerPlay: ImageVector? = null

val TablerIcons.Filled.PlayerPlay: ImageVector
    get() {
        _playerPlay?.let { return it }
        return ImageVector.Builder(
            name = "Filled.PlayerPlay",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
            ) {
                moveTo(6f, 4f)
                verticalLineToRelative(16f)
                arcToRelative(1f, 1f, 0f, false, false, 1.524f, 0.852f)
                lineToRelative(13f, -8f)
                arcToRelative(1f, 1f, 0f, false, false, 0f, -1.704f)
                lineToRelative(-13f, -8f)
                arcToRelative(1f, 1f, 0f, false, false, -1.524f, 0.852f)
                close()
            }
        }.build().also { _playerPlay = it }
    }

private var _star: ImageVector? = null

val TablerIcons.Filled.Star: ImageVector
    get() {
        _star?.let { return it }
        return ImageVector.Builder(
            name = "Filled.Star",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
            ) {
                moveTo(8.243f, 7.34f)
                lineToRelative(-6.38f, 0.925f)
                lineToRelative(-0.113f, 0.023f)
                arcToRelative(1f, 1f, 0f, false, false, -0.44f, 1.684f)
                lineToRelative(4.622f, 4.499f)
                lineToRelative(-1.09f, 6.355f)
                lineToRelative(-0.013f, 0.11f)
                arcToRelative(1f, 1f, 0f, false, false, 1.464f, 0.944f)
                lineToRelative(5.706f, -3f)
                lineToRelative(5.693f, 3f)
                lineToRelative(0.1f, 0.046f)
                arcToRelative(1f, 1f, 0f, false, false, 1.352f, -1.1f)
                lineToRelative(-1.091f, -6.355f)
                lineToRelative(4.624f, -4.5f)
                lineToRelative(0.078f, -0.085f)
                arcToRelative(1f, 1f, 0f, false, false, -0.633f, -1.62f)
                lineToRelative(-6.38f, -0.926f)
                lineToRelative(-2.852f, -5.78f)
                arcToRelative(1f, 1f, 0f, false, false, -1.794f, 0f)
                lineToRelative(-2.853f, 5.78f)
                close()
            }
        }.build().also { _star = it }
    }

