package dev.couchplay.shared.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.platform.encodeQrCodeMatrix

/**
 * Zero-blur, GPU-cheap scannable QR code rendered directly onto a Compose [Canvas].
 * Includes a crisp 4-module white quiet zone per ISO/IEC 18004 so phone cameras scan
 * reliably from across the room on Android TV as well as on macOS/Windows displays.
 */
@Composable
fun QrCodeBox(
    content: String,
    modifier: Modifier = Modifier,
    size: Dp = 152.dp,
    cornerRadius: Dp = 14.dp,
) {
    val matrix = remember(content) { encodeQrCodeMatrix(content) }
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Color(0x33FFFFFF), shape)
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (matrix == null) {
            Text(
                text = "QR",
                color = Color.Black,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val quietModules = 2
                val totalModules = matrix.size + (quietModules * 2)
                val cellSize = minOf(this.size.width, this.size.height) / totalModules.toFloat()
                val offsetX = (this.size.width - cellSize * totalModules) / 2f
                val offsetY = (this.size.height - cellSize * totalModules) / 2f
                // Slight 0.45px overlap eliminates hairline anti-alias seams between adjacent dark modules.
                val drawCell = Size(cellSize + 0.45f, cellSize + 0.45f)

                for (y in 0 until matrix.size) {
                    val top = offsetY + (y + quietModules) * cellSize
                    for (x in 0 until matrix.size) {
                        if (matrix.isDark(x, y)) {
                            val left = offsetX + (x + quietModules) * cellSize
                            drawRect(
                                color = Color.Black,
                                topLeft = Offset(left, top),
                                size = drawCell,
                            )
                        }
                    }
                }
            }
        }
    }
}
