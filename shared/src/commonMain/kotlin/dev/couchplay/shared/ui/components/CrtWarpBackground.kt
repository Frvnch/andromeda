package dev.couchplay.shared.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import dev.couchplay.shared.ui.theme.CouchColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Dark Cinema CRT Warp ambient background adapted from React Bits (`CRTWarp.jsx`):
 * Quantized wave-interference phosphor grid with subtle CRT barrel warp, hairline scanlines,
 * and deep obsidian vignette so Liquid Glass panels float cleanly above it.
 */
@Composable
fun CrtWarpBackground(
    modifier: Modifier = Modifier,
    phosphorTint: Color = Color(0xFF7FA6FF),
    intensity: Float = 0.20f,
) {
    // On Android TV / Chromecast HD or when Reduce Animations is enabled, skip the 60fps
    // 612-cell procedural Canvas shader and full-screen overdraw (root Surface already paints BgVoid).
    if (LocalIsTvDevice.current || LocalReduceAnimations.current) {
        return
    }

    val transition = rememberInfiniteTransition(label = "crtWarp")
    val timePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 20.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 36_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "crtTime",
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = CouchColors.BgVoid)

        val cols = 34
        val rows = 18
        val cellW = size.width / cols
        val cellH = size.height / rows
        val padX = cellW * 0.16f
        val padY = cellH * 0.18f
        val levels = 5f
        val t = timePhase

        for (r in 0 until rows) {
            val v = (r + 0.5f) / rows
            for (c in 0 until cols) {
                val u = (c + 0.5f) / cols

                // Subtle CRT barrel-curvature UV warp
                val du = u - 0.5f
                val dv = v - 0.5f
                val r2 = du * du + dv * dv
                val warp = 1f + 0.22f * r2
                val wu = du * warp + 0.5f
                val wv = dv * warp + 0.5f

                // React Bits CRTWarp plasma interference field
                val cx = wu + 0.45f * sin(t * 0.45f)
                val cy = wv + 0.45f * cos(t * 0.28f)
                var f = 0f
                f += 0.7f * sin(0.5f * wu * 4f + t * 0.25f)
                f += 2.2f * sin(1.6f * wv * 4f + t * 0.20f)
                f += sin(6.5f * (wv * sin(t * 0.35f) + wu * cos(t * 0.22f)) + t * 0.4f)
                f += 0.9f * sin(sqrt(60f * cx * cx + 22f * cy * cy + 1f) + t * 0.75f)
                f -= 1.2f * sin(sqrt(120f * cx * cx + 120f * cy * cy + 1f) + t * 0.65f)

                val s = 0.5f + 0.499f * sin(f * 0.85f)
                val quantized = floor(s * levels) / (levels - 1f)
                val vignette = (1f - r2 * 1.9f).coerceIn(0.08f, 1f)
                val alpha = (quantized * quantized * intensity * vignette).coerceIn(0f, 0.32f)

                if (alpha > 0.008f) {
                    val x = c * cellW + padX
                    val y = r * cellH + padY
                    drawRoundRect(
                        color = phosphorTint.copy(alpha = alpha),
                        topLeft = Offset(x, y),
                        size = Size((cellW - padX * 2f).coerceAtLeast(2f), (cellH - padY * 2f).coerceAtLeast(2f)),
                        cornerRadius = CornerRadius(3f, 3f),
                    )
                }
            }
        }

        // Ultra-subtle CRT horizontal scanlines
        var y = 0f
        while (y < size.height) {
            drawLine(
                color = Color.Black.copy(alpha = 0.16f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1f,
            )
            y += 4f
        }

        // Cinema edge vignette to keep focus & readability crisp
        drawRect(
            brush = Brush.radialGradient(
                0.0f to Color.Transparent,
                0.72f to CouchColors.BgVoid.copy(alpha = 0.52f),
                1.0f to CouchColors.BgVoid.copy(alpha = 0.94f),
                center = Offset(size.width * 0.5f, size.height * 0.45f),
                radius = size.maxDimension * 0.78f,
            ),
        )
    }
}
