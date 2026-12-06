package dev.couchplay.shared.data.storage

import kotlin.random.Random

/**
 * Self-contained, checksummed, obfuscated invite-code codec for Andromeda.
 *
 * Encodes a TorBox streaming API key into a portable Crockford Base32 invite code
 * (`ANDR-XXXX-XXXX-...`) strictly from the host user's runtime Keychain/Keystore secret —
 * zero credentials are ever embedded in application source code.
 */
object InviteCodeCodec {
    private const val PREFIX = "ANDR"
    private const val MODE_UUID: Byte = 0x01
    private const val MODE_UTF8: Byte = 0x02
    private const val DOMAIN_SEED: Long = 0x4A6E_6472_6F6D_6564L // "Andromed"
    private const val CROCKFORD = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    data class DecodedInvite(
        val torBoxApiKey: String,
    )

    fun generateInviteCode(
        torBoxApiKey: String,
        saltBytes: ByteArray? = null,
    ): String {
        val clean = torBoxApiKey.trim()
        require(clean.isNotEmpty()) { "TorBox API key must not be blank" }

        val uuidBytes = tryPackUuid(clean)
        val mode: Byte = if (uuidBytes != null) MODE_UUID else MODE_UTF8
        val plain = uuidBytes ?: clean.encodeToByteArray()

        val salt = if (saltBytes != null && saltBytes.size == 2) {
            saltBytes.copyOf()
        } else {
            byteArrayOf(Random.nextInt(256).toByte(), Random.nextInt(256).toByte())
        }

        val cipher = xorWithKeystream(plain, mode, salt)
        val mac = computeMac24(mode, salt, plain)

        val packet = ByteArray(1 + 2 + cipher.size + 3)
        packet[0] = mode
        packet[1] = salt[0]
        packet[2] = salt[1]
        cipher.copyInto(packet, destinationOffset = 3)
        mac.copyInto(packet, destinationOffset = 3 + cipher.size)

        val encoded = encodeBase32(packet)
        return "$PREFIX-${encoded.chunked(4).joinToString("-")}"
    }

    fun decodeInviteCode(rawCode: String): DecodedInvite? {
        val cleaned = rawCode.trim().uppercase()
        if (cleaned.isEmpty()) return null

        val stripped = when {
            cleaned.startsWith("$PREFIX-") -> cleaned.removePrefix("$PREFIX-")
            cleaned.startsWith(PREFIX) -> cleaned.removePrefix(PREFIX)
            else -> return null
        }.replace("-", "").replace(" ", "").replace("\n", "").replace("\r", "")

        if (stripped.length < 10) return null
        val packet = decodeBase32(stripped) ?: return null
        // Minimum packet: 1 mode + 2 salt + 1 payload + 3 MAC = 7 bytes
        if (packet.size < 7) return null

        val mode = packet[0]
        if (mode != MODE_UUID && mode != MODE_UTF8) return null

        val salt = byteArrayOf(packet[1], packet[2])
        val payloadLen = packet.size - 6
        if (mode == MODE_UUID && payloadLen != 16) return null
        if (payloadLen <= 0 || payloadLen > 256) return null

        val cipher = packet.copyOfRange(3, 3 + payloadLen)
        val receivedMac = packet.copyOfRange(3 + payloadLen, packet.size)
        val plain = xorWithKeystream(cipher, mode, salt)
        val expectedMac = computeMac24(mode, salt, plain)
        if (!receivedMac.contentEquals(expectedMac)) return null

        val apiKey = if (mode == MODE_UUID) {
            unpackUuid(plain)
        } else {
            plain.decodeToString().trim()
        }
        if (apiKey.isBlank()) return null
        return DecodedInvite(torBoxApiKey = apiKey)
    }

    private fun tryPackUuid(input: String): ByteArray? {
        val hex = input.replace("-", "")
        if (hex.length != 32 || input.length != 36) return null
        if (input[8] != '-' || input[13] != '-' || input[18] != '-' || input[23] != '-') return null
        val out = ByteArray(16)
        for (i in 0 until 16) {
            val hi = hexDigit(hex[i * 2])
            val lo = hexDigit(hex[i * 2 + 1])
            if (hi < 0 || lo < 0) return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    private fun unpackUuid(bytes: ByteArray): String {
        val hexChars = "0123456789abcdef"
        return buildString(36) {
            for (i in 0 until 16) {
                if (i == 4 || i == 6 || i == 8 || i == 10) append('-')
                val b = bytes[i].toInt() and 0xFF
                append(hexChars[b ushr 4])
                append(hexChars[b and 0x0F])
            }
        }
    }

    private fun hexDigit(c: Char): Int = when (c) {
        in '0'..'9' -> c - '0'
        in 'a'..'f' -> 10 + (c - 'a')
        in 'A'..'F' -> 10 + (c - 'A')
        else -> -1
    }

    private fun mix64(seed: Long): Long {
        var z = seed + -7046029254386353131L // 0x9E3779B97F4A7C15
        z = (z xor (z ushr 30)) * -4658895280553007687L // 0xBF58476D1CE4E5B9
        z = (z xor (z ushr 27)) * -7723592293110705685L // 0x94D049BB133111EB
        return z xor (z ushr 31)
    }

    private fun xorWithKeystream(input: ByteArray, mode: Byte, salt: ByteArray): ByteArray {
        val s0 = salt[0].toLong() and 0xFFL
        val s1 = salt[1].toLong() and 0xFFL
        val m = mode.toLong() and 0xFFL
        var state = mix64(DOMAIN_SEED xor (s0 shl 40) xor (s1 shl 24) xor (m shl 8))
        val out = ByteArray(input.size)
        for (i in input.indices) {
            if (i % 8 == 0) {
                state = mix64(state xor i.toLong())
            }
            val maskByte = ((state ushr ((i % 8) * 8)) and 0xFFL).toInt()
            out[i] = ((input[i].toInt() and 0xFF) xor maskByte).toByte()
        }
        return out
    }

    private fun computeMac24(mode: Byte, salt: ByteArray, plain: ByteArray): ByteArray {
        var hash = mix64(DOMAIN_SEED xor 0x51A7_9B3CL)
        hash = mix64(hash xor (mode.toLong() and 0xFFL))
        hash = mix64(hash xor (salt[0].toLong() and 0xFFL))
        hash = mix64(hash xor (salt[1].toLong() and 0xFFL))
        for (b in plain) {
            hash = mix64((hash * 31L) xor (b.toLong() and 0xFFL))
        }
        return byteArrayOf(
            ((hash ushr 16) and 0xFFL).toByte(),
            ((hash ushr 8) and 0xFFL).toByte(),
            (hash and 0xFFL).toByte(),
        )
    }

    private fun encodeBase32(bytes: ByteArray): String {
        val out = StringBuilder((bytes.size * 8 + 4) / 5)
        var buffer = 0
        var bitsLeft = 0
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                bitsLeft -= 5
                out.append(CROCKFORD[(buffer ushr bitsLeft) and 0x1F])
            }
        }
        if (bitsLeft > 0) {
            out.append(CROCKFORD[(buffer shl (5 - bitsLeft)) and 0x1F])
        }
        return out.toString()
    }

    private fun decodeBase32(encoded: String): ByteArray? {
        val out = ArrayList<Byte>((encoded.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0
        for (rawChar in encoded) {
            val ch = when (rawChar) {
                'O' -> '0'
                'I', 'L' -> '1'
                else -> rawChar
            }
            val idx = CROCKFORD.indexOf(ch)
            if (idx < 0) return null
            buffer = (buffer shl 5) or idx
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out.add(((buffer ushr bitsLeft) and 0xFF).toByte())
            }
        }
        if (bitsLeft >= 5) return null
        if (bitsLeft > 0 && (buffer and ((1 shl bitsLeft) - 1)) != 0) return null
        return out.toByteArray()
    }
}
