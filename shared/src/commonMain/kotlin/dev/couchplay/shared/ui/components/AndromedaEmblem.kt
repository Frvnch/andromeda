package dev.couchplay.shared.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Concept 1 Andromeda App Monogram:
 * Bold minimalist crossbarless A monogram framed by a razor-thin brushed-titanium orbital arc
 * and precision star node (pure crisp vector geometry, zero blue gradients or bevels).
 */
@Composable
fun AndromedaEmblem(
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
) {
    Canvas(modifier = modifier) {
        val s = minOf(size.width, size.height) / 1024f
        val offsetX = (size.width - 1024f * s) * 0.5f
        val offsetY = (size.height - 1024f * s) * 0.5f

        withTransform({
            translate(left = offsetX, top = offsetY)
            scale(scaleX = s, scaleY = s, pivot = Offset.Zero)
        }) {
            val arcRadius = 304f
            val arcDiameter = arcRadius * 2f
            val arcTopLeft = Offset(512f - arcRadius, 512f - arcRadius)
            val arcBrush = Brush.linearGradient(
                0.0f to tint,
                0.52f to Color(0xFFB5BCC9),
                1.0f to Color(0xFF6B7280),
                start = Offset(154f, 102f),
                end = Offset(901f, 901f),
            )

            // Open brushed-titanium orbital arc (-20° sweeping +262° clockwise to 242°)
            drawArc(
                brush = arcBrush,
                startAngle = -20f,
                sweepAngle = 262f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = Size(arcDiameter, arcDiameter),
                style = Stroke(width = 24f, cap = StrokeCap.Butt),
            )

            // Precision star node sitting cleanly in the orbital opening (-49°)
            val nodeRad = -49.0 * PI / 180.0
            val nx = 512f + (arcRadius * cos(nodeRad)).toFloat()
            val ny = 512f + (arcRadius * sin(nodeRad)).toFloat()
            drawCircle(
                color = Color(0xFFF0F2F6),
                radius = 22f,
                center = Offset(nx, ny),
            )

            // Bold minimalist crossbarless A monogram
            val aPath = Path().apply {
                moveTo(342f, 678f)
                lineTo(486f, 306f)
                lineTo(538f, 306f)
                lineTo(682f, 678f)
                lineTo(622f, 678f)
                lineTo(512f, 384f)
                lineTo(402f, 678f)
                close()
            }
            drawPath(path = aPath, color = tint)
        }
    }
}

/**
 * Concept 1 Cinematic Wide-Tracked Wordmark (`ANDROMEDA`):
 * Pure typography in sleek geometric letterforms with custom crossbarless A geometry,
 * wide theatrical tracking, and tuned optical kerning (exact vector viewBox 1136 × 116).
 */
@Composable
fun AndromedaWordmark(
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
) {
    Canvas(modifier = modifier.aspectRatio(1136f / 116f)) {
        val sx = size.width / 1136f
        val sy = size.height / 116f

        withTransform({
            scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero)
            translate(left = 6f, top = 8f)
        }) {
            fun drawA(ox: Float) {
                val p = Path().apply {
                    moveTo(ox + 0f, 100f)
                    lineTo(ox + 41.4f, 0f)
                    lineTo(ox + 48.6f, 0f)
                    lineTo(ox + 90f, 100f)
                    lineTo(ox + 80.7f, 100f)
                    lineTo(ox + 45f, 12.8f)
                    lineTo(ox + 9.3f, 100f)
                    close()
                }
                drawPath(path = p, color = tint)
            }

            fun drawN(ox: Float) {
                val p = Path().apply {
                    moveTo(ox + 0f, 100f)
                    lineTo(ox + 0f, 0f)
                    lineTo(ox + 8.2f, 0f)
                    lineTo(ox + 71.5f, 85.2f)
                    lineTo(ox + 71.5f, 0f)
                    lineTo(ox + 80f, 0f)
                    lineTo(ox + 80f, 100f)
                    lineTo(ox + 71.8f, 100f)
                    lineTo(ox + 8.5f, 14.8f)
                    lineTo(ox + 8.5f, 100f)
                    close()
                }
                drawPath(path = p, color = tint)
            }

            fun drawD(ox: Float) {
                val p = Path().apply {
                    fillType = PathFillType.EvenOdd
                    // Outer stem + semicircle centered at (ox + 36, 50), r = 50
                    moveTo(ox + 0f, 0f)
                    lineTo(ox + 36f, 0f)
                    arcTo(
                        rect = Rect(ox - 14f, 0f, ox + 86f, 100f),
                        startAngleDegrees = -90f,
                        sweepAngleDegrees = 180f,
                        forceMoveTo = false,
                    )
                    lineTo(ox + 0f, 100f)
                    close()
                    // Inner counter semicircle centered at (ox + 36, 50), r = 41.5
                    moveTo(ox + 8.5f, 8.5f)
                    lineTo(ox + 36f, 8.5f)
                    arcTo(
                        rect = Rect(ox - 5.5f, 8.5f, ox + 77.5f, 91.5f),
                        startAngleDegrees = -90f,
                        sweepAngleDegrees = 180f,
                        forceMoveTo = false,
                    )
                    lineTo(ox + 8.5f, 91.5f)
                    close()
                }
                drawPath(path = p, color = tint)
            }

            fun drawR(ox: Float) {
                val bowl = Path().apply {
                    fillType = PathFillType.EvenOdd
                    // Outer bowl centered at (ox + 44, 28), r = 28
                    moveTo(ox + 0f, 0f)
                    lineTo(ox + 44f, 0f)
                    arcTo(
                        rect = Rect(ox + 16f, 0f, ox + 72f, 56f),
                        startAngleDegrees = -90f,
                        sweepAngleDegrees = 180f,
                        forceMoveTo = false,
                    )
                    lineTo(ox + 8.5f, 56f)
                    lineTo(ox + 8.5f, 100f)
                    lineTo(ox + 0f, 100f)
                    close()
                    // Inner bowl centered at (ox + 44, 28), r = 19.5
                    moveTo(ox + 8.5f, 8.5f)
                    lineTo(ox + 44f, 8.5f)
                    arcTo(
                        rect = Rect(ox + 24.5f, 8.5f, ox + 63.5f, 47.5f),
                        startAngleDegrees = -90f,
                        sweepAngleDegrees = 180f,
                        forceMoveTo = false,
                    )
                    lineTo(ox + 8.5f, 47.5f)
                    close()
                }
                val leg = Path().apply {
                    moveTo(ox + 41f, 53.5f)
                    lineTo(ox + 51.2f, 53.5f)
                    lineTo(ox + 78f, 100f)
                    lineTo(ox + 68f, 100f)
                    close()
                }
                drawPath(path = bowl, color = tint)
                drawPath(path = leg, color = tint)
            }

            fun drawO(ox: Float) {
                val cx = ox + 51f
                val cy = 50f
                val p = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addOval(Rect(cx - 51.5f, cy - 51.5f, cx + 51.5f, cy + 51.5f))
                    addOval(Rect(cx - 43f, cy - 43f, cx + 43f, cy + 43f))
                }
                drawPath(path = p, color = tint)
            }

            fun drawM(ox: Float) {
                val p = Path().apply {
                    moveTo(ox + 0f, 100f)
                    lineTo(ox + 0f, 0f)
                    lineTo(ox + 8.8f, 0f)
                    lineTo(ox + 50f, 82.5f)
                    lineTo(ox + 91.2f, 0f)
                    lineTo(ox + 100f, 0f)
                    lineTo(ox + 100f, 100f)
                    lineTo(ox + 91.5f, 100f)
                    lineTo(ox + 91.5f, 18.5f)
                    lineTo(ox + 53.6f, 94f)
                    lineTo(ox + 46.4f, 94f)
                    lineTo(ox + 8.5f, 18.5f)
                    lineTo(ox + 8.5f, 100f)
                    close()
                }
                drawPath(path = p, color = tint)
            }

            fun drawE(ox: Float) {
                val p = Path().apply {
                    moveTo(ox + 0f, 0f)
                    lineTo(ox + 68f, 0f)
                    lineTo(ox + 68f, 8.3f)
                    lineTo(ox + 8.5f, 8.3f)
                    lineTo(ox + 8.5f, 45.2f)
                    lineTo(ox + 58f, 45.2f)
                    lineTo(ox + 58f, 53.5f)
                    lineTo(ox + 8.5f, 53.5f)
                    lineTo(ox + 8.5f, 91.7f)
                    lineTo(ox + 68f, 91.7f)
                    lineTo(ox + 68f, 100f)
                    lineTo(ox + 0f, 100f)
                    close()
                }
                drawPath(path = p, color = tint)
            }

            // Exact optically kerned positions for A-N-D-R-O-M-E-D-A
            drawA(0f)
            drawN(130f)
            drawD(256f)
            drawR(388f)
            drawO(506f)
            drawM(650f)
            drawE(796f)
            drawD(910f)
            drawA(1034f)
        }
    }
}
