package dev.couchplay.shared.platform

import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

actual fun encodeQrCodeMatrix(content: String): QrCodeMatrix? {
    val clean = content.trim()
    if (clean.isEmpty()) return null
    return runCatching {
        val hints = mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")
        val qr = Encoder.encode(clean, ErrorCorrectionLevel.M, hints)
        val matrix = qr.matrix ?: return null
        val size = matrix.width
        if (size <= 0 || matrix.height != size) return null
        val bits = BooleanArray(size * size)
        for (y in 0 until size) {
            val rowOffset = y * size
            for (x in 0 until size) {
                bits[rowOffset + x] = matrix.get(x, y).toInt() != 0
            }
        }
        QrCodeMatrix(size = size, modules = bits)
    }.getOrNull()
}
