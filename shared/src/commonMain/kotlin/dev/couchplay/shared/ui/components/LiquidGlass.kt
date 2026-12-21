package dev.couchplay.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.couchplay.shared.ui.theme.CouchColors

fun Modifier.matteSurface(
    shape: Shape = RoundedCornerShape(20.dp),
    tint: Color = CouchColors.GlassDark,
): Modifier = clip(shape).background(tint.copy(alpha = 1f))

fun Modifier.groupedSurface(
    shape: Shape = RoundedCornerShape(16.dp),
    tint: Color = CouchColors.SurfaceDark,
): Modifier = this
    .clip(shape)
    .background(tint)

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    tint: Color = CouchColors.GlassDark,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.matteSurface(shape = shape, tint = tint),
        content = content,
    )
}
