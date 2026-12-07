package dev.couchplay.shared.platform

/**
 * Raw ISO/IEC 18004 QR code module matrix (without quiet zone).
 * Each cell in [modules] is stored row-major (`y * size + x`), where `true` = dark module.
 */
class QrCodeMatrix(
    val size: Int,
    val modules: BooleanArray,
) {
    fun isDark(x: Int, y: Int): Boolean =
        x in 0 until size && y in 0 until size && modules[y * size + x]
}

expect fun encodeQrCodeMatrix(content: String): QrCodeMatrix?
