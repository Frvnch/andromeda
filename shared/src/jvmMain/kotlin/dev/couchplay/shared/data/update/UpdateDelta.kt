package dev.couchplay.shared.data.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/** Reconstructs a standard release artifact. A delta can only copy bytes or supply literal bytes. */
object UpdateDelta {
    private val magic = "ADDELTA1".encodeToByteArray()

    suspend fun hasMatchingBase(base: File, delta: ReleaseDelta): Boolean {
        if (!base.isFile) return false
        return try {
            base.inputStream().buffered().use { digest(it) } == delta.baseSha256
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    suspend fun reconstruct(
        base: File,
        patch: File,
        output: File,
        artifact: PlatformReleaseArtifact,
        delta: ReleaseDelta,
    ): Boolean {
        val staged = File(output.parentFile, "${output.name}.reconstructing")
        try {
            if (patch.length() != delta.sizeBytes || patch.inputStream().buffered().use { digest(it) } != delta.sha256) {
                return false
            }
            RandomAccessFile(base, "r").use { original ->
                DataInputStream(patch.inputStream().buffered()).use { input ->
                    val header = ByteArray(magic.size).also(input::readFully)
                    if (!header.contentEquals(magic) || input.readLong() != artifact.sizeBytes) return false
                    val resultHash = MessageDigest.getInstance("SHA-256")
                    staged.outputStream().buffered().use { target ->
                        var remaining = artifact.sizeBytes
                        val buffer = ByteArray(64 * 1024)
                        while (remaining > 0) {
                            coroutineContext.ensureActive()
                            val kind = input.readUnsignedByte()
                            val length = input.readInt()
                            if (length <= 0 || length.toLong() > remaining) return false
                            if (kind == 0) {
                                val offset = input.readLong()
                                if (offset < 0 || offset > original.length() - length) return false
                                original.seek(offset)
                            } else if (kind != 1) {
                                return false
                            }
                            var bytesLeft = length
                            while (bytesLeft > 0) {
                                coroutineContext.ensureActive()
                                val count = minOf(bytesLeft, buffer.size)
                                if (kind == 0) original.readFully(buffer, 0, count) else input.readFully(buffer, 0, count)
                                target.write(buffer, 0, count)
                                resultHash.update(buffer, 0, count)
                                bytesLeft -= count
                            }
                            remaining -= length
                        }
                        if (input.read() != -1 || resultHash.digest().hex() != artifact.sha256) return false
                    }
                }
            }
            if (output.exists() && !output.delete()) return false
            return staged.renameTo(output)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return false
        } finally {
            staged.delete()
        }
    }

    private suspend fun digest(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            coroutineContext.ensureActive()
            val count = input.read(buffer)
            if (count < 0) return digest.digest().hex()
            digest.update(buffer, 0, count)
        }
    }

    private fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }
}
