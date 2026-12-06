package dev.couchplay.shared.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.couchplay.shared.ui.theme.CouchColors

/**
 * Refined Apple Liquid Glass surface:
 * - Whisper-thin 0.75.dp top-specular hairline rim (never heavy chalky borders)
 * - Subtle top sheen fade
 * - Smoked obsidian translucent body
 */
@Composable
fun Modifier.liquidGlassSurface(
    shape: Shape = RoundedCornerShape(20.dp),
    tint: Color = CouchColors.GlassDark,
    highlighted: Boolean = false,
    elevation: Dp = 0.dp,
): Modifier {
    if (LocalIsTvDevice.current || LocalReduceAnimations.current) {
        // Lightweight Mali-G31 GPU surface on Android TV / Reduced Animations:
        // Opaque obsidian fill (zero alpha-blend overdraw), zero dynamic shadows, zero gradient brushes.
        val opaqueTint = tint.copy(alpha = 1f)
        val rimColor = if (highlighted) CouchColors.FocusWhite else CouchColors.GlassRimTop
        return this
            .clip(shape)
            .background(opaqueTint)
            .border(BorderStroke(if (highlighted) 2.dp else 0.75.dp, rimColor), shape)
    }
    val sheenBrush = Brush.verticalGradient(
        0.0f to Color(if (highlighted) 0x24FFFFFF else 0x12FFFFFF),
        0.45f to Color(0x04FFFFFF),
        1.0f to Color.Transparent,
    )
    val rimBrush = Brush.verticalGradient(
        0.0f to if (highlighted) CouchColors.FocusWhite.copy(alpha = 0.75f) else CouchColors.GlassRimTop,
        1.0f to Color(0x0EFFFFFF),
    )
    return this
        .then(if (elevation > 0.dp) Modifier.shadow(elevation, shape, clip = false) else Modifier)
        .clip(shape)
        .background(tint)
        .background(sheenBrush)
        .border(BorderStroke(if (highlighted) 1.25.dp else 0.75.dp, rimBrush), shape)
}

/**
 * Apple macOS / tvOS grouped settings card surface.
 */
fun Modifier.groupedSurface(
    shape: Shape = RoundedCornerShape(16.dp),
    tint: Color = CouchColors.SurfaceDark,
): Modifier = this
    .clip(shape)
    .background(tint)
    .border(BorderStroke(0.75.dp, Color(0x14FFFFFF)), shape)

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    tint: Color = CouchColors.GlassDark,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.liquidGlassSurface(shape = shape, tint = tint),
        content = content,
    )
}
