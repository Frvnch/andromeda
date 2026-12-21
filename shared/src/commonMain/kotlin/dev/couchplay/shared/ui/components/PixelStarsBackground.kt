package dev.couchplay.shared.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.delay
import kotlin.math.sin
import kotlin.random.Random

private data class PixelStar(val x: Float, val y: Float, val phase: Float, val size: Float)

@Composable
fun PixelStarsBackground(modifier: Modifier = Modifier, intensity: Float = 0.18f) {
    val reduced = LocalReduceAnimations.current
    val tv = LocalIsTvDevice.current
    val stars = remember {
        val random = Random(173)
        List(190) { PixelStar(random.nextFloat(), random.nextFloat(), random.nextFloat() * 6.28f, random.nextFloat()) }
    }
    val seconds by produceState(0f, reduced, tv) {
        if (!reduced) {
            val tick = if (tv) 150L else 90L
            while (true) {
                delay(tick)
                value = (value + tick / 1_000f) % 600f
            }
        }
    }
    Canvas(modifier.fillMaxSize()) {
        drawRect(CouchColors.BgVoid)
        for (star in stars) {
            val pixel = (0.95f + star.size * 0.75f).dp.toPx().coerceAtLeast(1f)
            val twinkle = 0.68f + 0.32f * sin(seconds * (0.7f + star.size) + star.phase)
            val color = if (star.size > 0.9f) Color(0xFFF3EEE8) else Color(0xFFD7D5D7)
            drawRect(
                color = color,
                topLeft = Offset(size.width * star.x, size.height * star.y),
                size = Size(pixel, pixel),
                alpha = ((0.12f + intensity * 1.6f) * (0.5f + star.size) * twinkle).coerceIn(0f, 0.65f),
            )
        }
        val streak = seconds % 17f
        if (!reduced && streak < 0.9f) {
            val travel = streak / 0.9f
            val px = 1.15.dp.toPx()
            repeat(8) { index ->
                val x = size.width * (0.62f + 0.31f * travel) - index * px * 2f
                val y = size.height * (0.12f + 0.22f * travel) - index * px
                drawRect(Color.White, Offset(x, y), Size(px, px), alpha = (intensity + 0.17f) * (1f - index / 8f))
            }
        }
    }
}
