package dev.couchplay.shared.platform

import com.google.zxing.BinaryBitmap
import com.google.zxing.LuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QrCodeEncoderTest {

    private class MatrixLuminanceSource(
        private val matrix: QrCodeMatrix,
        private val scale: Int = 4,
        private val quietModules: Int = 4,
    ) : LuminanceSource(
        (matrix.size + quietModules * 2) * scale,
        (matrix.size + quietModules * 2) * scale,
    ) {
        private val pixels: ByteArray = ByteArray(width * height) { 0xFF.toByte() }.also { buf ->
            for (my in 0 until matrix.size) {
                for (mx in 0 until matrix.size) {
                    if (matrix.isDark(mx, my)) {
                        val px0 = (mx + quietModules) * scale
                        val py0 = (my + quietModules) * scale
                        for (dy in 0 until scale) {
                            val row = (py0 + dy) * width
                            for (dx in 0 until scale) {
                                buf[row + px0 + dx] = 0x00
                            }
                        }
                    }
                }
            }
        }

        override fun getRow(y: Int, row: ByteArray?): ByteArray {
            val out = if (row != null && row.size >= width) row else ByteArray(width)
            pixels.copyInto(out, 0, y * width, (y + 1) * width)
            return out
        }

        override fun getMatrix(): ByteArray = pixels
    }

    @Test
    fun encodesAndDecodesSimklPinAndDeveloperUrlsLosslessly() {
        assertNull(encodeQrCodeMatrix("   "))

        val urls = listOf(
            "https://simkl.com/pin",
            "https://simkl.com/pin?user_code=EKZP-XDGX",
            "https://simkl.com/settings/developer",
        )
        val reader = QRCodeReader()
        for (url in urls) {
            val matrix = encodeQrCodeMatrix(url)
            assertNotNull(matrix, "QR matrix must not be null for $url")
            assertTrue(matrix.size >= 21, "Standard QR matrix must be at least 21x21")
            val bitmap = BinaryBitmap(HybridBinarizer(MatrixLuminanceSource(matrix)))
            val decoded = reader.decode(bitmap).text
            assertEquals(url, decoded, "Decoded QR payload must match input URL exactly")
        }
    }
}
