package dev.couchplay.shared.data.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InviteCodeCodecTest {

    @Test
    fun roundTripsStandardUuidApiKey() {
        val sampleKey = "4a7c91e0-3b2d-4f8a-9c12-6e5f0d1a2b3c"
        val code = InviteCodeCodec.generateInviteCode(sampleKey)

        assertTrue(code.startsWith("ANDR-"), "Expected ANDR- prefix, got $code")
        assertTrue(!code.contains("4a7c91e0", ignoreCase = true), "Raw API key must not appear in invite code")

        val decoded = InviteCodeCodec.decodeInviteCode(code)
        assertNotNull(decoded)
        assertEquals(sampleKey, decoded.torBoxApiKey)
    }

    @Test
    fun roundTripsArbitraryNonUuidKey() {
        val sampleKey = "tb_live_custom_token_9876543210"
        val code = InviteCodeCodec.generateInviteCode(sampleKey)

        val decoded = InviteCodeCodec.decodeInviteCode(code)
        assertNotNull(decoded)
        assertEquals(sampleKey, decoded.torBoxApiKey)
    }

    @Test
    fun toleratesLowercaseSpacesAndMissingHyphens() {
        val sampleKey = "11223344-5566-7788-99aa-bbccddeeff00"
        val code = InviteCodeCodec.generateInviteCode(sampleKey)
        val messy = "  " + code.lowercase().replace("-", " ") + "  "

        val decoded = InviteCodeCodec.decodeInviteCode(messy)
        assertNotNull(decoded)
        assertEquals(sampleKey, decoded.torBoxApiKey)
    }

    @Test
    fun rejectsTamperedOrInvalidCodes() {
        val sampleKey = "4a7c91e0-3b2d-4f8a-9c12-6e5f0d1a2b3c"
        val code = InviteCodeCodec.generateInviteCode(sampleKey)

        // Flip the final character AND a middle character
        val flippedLast = if (code.last() == 'A') 'B' else 'A'
        val tamperedEnd = code.dropLast(1) + flippedLast
        val midIdx = code.length / 2
        val midChar = if (code[midIdx] == '-' || code[midIdx] == 'Z') '9' else 'Z'
        val tamperedMid = code.substring(0, midIdx) + midChar + code.substring(midIdx + 1)

        assertNull(InviteCodeCodec.decodeInviteCode(tamperedEnd))
        assertNull(InviteCodeCodec.decodeInviteCode(tamperedMid))
        assertNull(InviteCodeCodec.decodeInviteCode(""))
        assertNull(InviteCodeCodec.decodeInviteCode("INVALID-1234-5678"))
        assertNull(InviteCodeCodec.decodeInviteCode("ANDR-1234"))
    }

    @Test
    fun distinctSaltsProduceDistinctCodes() {
        val sampleKey = "4a7c91e0-3b2d-4f8a-9c12-6e5f0d1a2b3c"
        val c1 = InviteCodeCodec.generateInviteCode(sampleKey, byteArrayOf(0x11, 0x22))
        val c2 = InviteCodeCodec.generateInviteCode(sampleKey, byteArrayOf(0x33, 0x44))
        assertNotEquals(c1, c2)
        assertEquals(sampleKey, InviteCodeCodec.decodeInviteCode(c1)?.torBoxApiKey)
        assertEquals(sampleKey, InviteCodeCodec.decodeInviteCode(c2)?.torBoxApiKey)
    }
}
