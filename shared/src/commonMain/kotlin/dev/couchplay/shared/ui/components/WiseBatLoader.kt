package dev.couchplay.shared.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class Vec3(val x: Float, val y: Float, val z: Float)

/**
 * 3D rotating 6-face translucent wireframe cube adapted from Uiverse (bociKond/wise-bat-13):
 * 0% -> rotateZ(45) rotateX(-25) rotateY(25)
 * 50% -> rotateZ(45) rotateX(-385) rotateY(25)
 * 100% -> rotateZ(45) rotateX(-385) rotateY(385)
 */
@Composable
fun WiseBatCubeLoader(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    accentColor: Color = Color(0xFFF5F5F7),
) {
    // In Reduced Animations mode (default on Chromecast HD), skip the 60fps 3D Canvas wireframe
    // projection so video buffering never competes with ExoPlayer decoder threads.
    if (LocalReduceAnimations.current) {
        CircularProgressIndicator(
            color = accentColor.copy(alpha = 0.85f),
            strokeWidth = 2.5.dp,
            modifier = modifier.size((size * 0.68f).coerceAtLeast(22.dp)),
        )
        return
    }

    val transition = rememberInfiniteTransition(label = "wiseBatCube")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)),
            repeatMode = RepeatMode.Restart,
        ),
        label = "cubePhase",
    )

    Canvas(modifier = modifier.size(size)) {
        val half = this.size.minDimension * 0.27f
        val cx = this.size.width * 0.5f
        val cy = this.size.height * 0.5f
        val cameraDist = half * 5.2f

        val rotZ = 45f * (PI.toFloat() / 180f)
        val rotXDeg: Float
        val rotYDeg: Float
        if (phase < 0.5f) {
            val t = phase * 2f
            val ease = t * t * (3f - 2f * t)
            rotXDeg = -25f - 360f * ease
            rotYDeg = 25f
        } else {
            val t = (phase - 0.5f) * 2f
            val ease = t * t * (3f - 2f * t)
            rotXDeg = -385f
            rotYDeg = 25f + 360f * ease
        }
        val rotX = rotXDeg * (PI.toFloat() / 180f)
        val rotY = rotYDeg * (PI.toFloat() / 180f)

        val rawVerts = arrayOf(
            Vec3(-half, -half, -half),
            Vec3(half, -half, -half),
            Vec3(half, half, -half),
            Vec3(-half, half, -half),
            Vec3(-half, -half, half),
            Vec3(half, -half, half),
            Vec3(half, half, half),
            Vec3(-half, half, half),
        )

        val sinX = sin(rotX)
        val cosX = cos(rotX)
        val sinY = sin(rotY)
        val cosY = cos(rotY)
        val sinZ = sin(rotZ)
        val cosZ = cos(rotZ)

        val transformed = rawVerts.map { v ->
            // Rotate Y -> X -> Z to match CSS transform order
            val x1 = v.x * cosY + v.z * sinY
            val z1 = -v.x * sinY + v.z * cosY
            val y2 = v.y * cosX - z1 * sinX
            val z2 = v.y * sinX + z1 * cosX
            val x3 = x1 * cosZ - y2 * sinZ
            val y3 = x1 * sinZ + y2 * cosZ
            Vec3(x3, y3, z2)
        }

        val faces = arrayOf(
            intArrayOf(0, 1, 2, 3),
            intArrayOf(4, 5, 6, 7),
            intArrayOf(0, 1, 5, 4),
            intArrayOf(2, 3, 7, 6),
            intArrayOf(1, 2, 6, 5),
            intArrayOf(0, 3, 7, 4),
        )

        val sortedFaces = faces.sortedBy { idxs ->
            (transformed[idxs[0]].z + transformed[idxs[1]].z + transformed[idxs[2]].z + transformed[idxs[3]].z) * 0.25f
        }

        val strokeWidth = (this.size.minDimension * 0.052f).coerceIn(1.6.dp.toPx(), 3.2.dp.toPx())
        val fillColor = accentColor.copy(alpha = 0.11f)

        for (face in sortedFaces) {
            val avgZ = (transformed[face[0]].z + transformed[face[1]].z + transformed[face[2]].z + transformed[face[3]].z) * 0.25f
            val depthAlpha = ((avgZ + half) / (2f * half)).coerceIn(0.32f, 1f)
            val path = Path()
            face.forEachIndexed { idx, vi ->
                val p = transformed[vi]
                val scale = cameraDist / (cameraDist - p.z)
                val sx = cx + p.x * scale
                val sy = cy + p.y * scale
                if (idx == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
            }
            path.close()
            drawPath(path = path, color = fillColor, style = Fill)
            drawPath(
                path = path,
                color = accentColor.copy(alpha = 0.45f + 0.55f * depthAlpha),
                style = Stroke(width = strokeWidth, join = StrokeJoin.Round),
            )
        }
    }
}
