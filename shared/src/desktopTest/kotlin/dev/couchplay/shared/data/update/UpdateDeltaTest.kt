package dev.couchplay.shared.data.update

import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class UpdateDeltaTest {
    @Test
    fun reconstructsSignedPackageBytesAndRejectsBadData(): Unit = runBlocking {
        val folder = Files.createTempDirectory("andromeda-delta-test").toFile()
        try {
            val base = folder.resolve("base.apk").apply { writeText("0123456789") }
            val expected = "3456-new".encodeToByteArray()
            val deltaFile = folder.resolve("update.delta")
            val out = folder.resolve("target.apk")
            fun patch(offset: Long, extra: Boolean = false) = ByteArrayOutputStream().apply {
                DataOutputStream(this).apply {
                    writeBytes("ADDELTA1")
                    writeLong(expected.size.toLong())
                    writeByte(0)
                    writeInt(4)
                    writeLong(offset)
                    writeByte(1)
                    writeInt(4)
                    writeBytes("-new")
                    if (extra) writeByte(0)
                }
            }.toByteArray()
            fun sha(bytes: ByteArray) =
                MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            val artifact = PlatformReleaseArtifact(sha256 = sha(expected), sizeBytes = expected.size.toLong())
            fun metadata(bytes: ByteArray) = ReleaseDelta(29, sha(base.readBytes()),
                "https://example.com/update.delta", sha(bytes), bytes.size.toLong())

            val valid = patch(3)
            val delta = metadata(valid)
            deltaFile.writeBytes(valid)
            assertTrue(UpdateDelta.hasMatchingBase(base, delta))
            assertTrue(UpdateDelta.reconstruct(base, deltaFile, out, artifact, delta))
            assertContentEquals(expected, out.readBytes())
            assertFalse(UpdateDelta.hasMatchingBase(base, delta.copy(baseSha256 = "0".repeat(64))))
            for (invalid in listOf(patch(80), patch(4), patch(3, extra = true), valid.copyOf(15))) {
                deltaFile.writeBytes(invalid)
                assertFalse(UpdateDelta.reconstruct(base, deltaFile, out, artifact, metadata(invalid)))
                assertContentEquals(expected, out.readBytes())
            }
            assertFalse(UpdateDelta.reconstruct(base, deltaFile, out, artifact, delta))
            assertNotNull(PlatformReleaseArtifact(sha256 = sha(expected), sizeBytes = 100, deltas = listOf(delta)).deltaFrom(29))
        } finally {
            folder.deleteRecursively()
        }
    }
}
