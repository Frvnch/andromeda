package dev.couchplay.desktop.updater

import com.sun.net.httpserver.HttpServer
import dev.couchplay.shared.data.update.PlatformReleaseArtifact
import dev.couchplay.shared.data.update.ReleaseManifest
import dev.couchplay.shared.data.update.UpdateInstallOutcome
import dev.couchplay.shared.data.update.UpdateInstallPhase
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetSocketAddress
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class MacAppUpdaterTest {

    @Test
    fun verifiesEd25519SignatureAndRejectsTamperedChecksumOverHttp() = runBlocking {
        val payload = "Andromeda macOS test release artifact bytes".repeat(256).toByteArray()
        val goodSha = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }
        val badSha = "0".repeat(64)

        // Generate real Ed25519 keypair (JDK 17 built-in) and sign artifact
        val kp = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val pubSpkiB64 = Base64.getEncoder().encodeToString(kp.public.encoded)
        val signer = Signature.getInstance("Ed25519").apply {
            initSign(kp.private)
            update(payload)
        }
        val goodSigB64 = Base64.getEncoder().encodeToString(signer.sign())

        // Verify direct Ed25519 helper (valid & tampered)
        val tmp = File.createTempFile("andromeda_sig_", ".bin")
        try {
            tmp.writeBytes(payload)
            assertTrue(MacAppUpdater.verifyEd25519FileSignature(tmp, goodSigB64, pubSpkiB64))
            tmp.appendBytes(byteArrayOf(0x01))
            assertFalse(MacAppUpdater.verifyEd25519FileSignature(tmp, goodSigB64, pubSpkiB64))
        } finally {
            tmp.delete()
        }

        // Start local HTTP server serving the artifact and verify SHA-256 mismatch rejection & bad Ed25519 rejection
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/Andromeda-macOS.zip") { ex ->
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.start()
        try {
            val port = server.address.port
            val updater = MacAppUpdater(
                installedVersionName = "1.0.0",
                installedVersionCode = 3,
                updatePublicKeySpkiB64 = pubSpkiB64,
            )
            val manifest = ReleaseManifest(version = "1.1.0", versionCode = 4)
            val seenPhases = mutableListOf<UpdateInstallPhase>()

            // 1. Wrong SHA-256 must fail cleanly and report error
            val badShaOutcome = updater.downloadAndInstall(
                manifest = manifest,
                artifact = PlatformReleaseArtifact(
                    downloadUrl = "http://127.0.0.1:$port/Andromeda-macOS.zip",
                    sha256 = badSha,
                    signature = goodSigB64,
                    sizeBytes = payload.size.toLong(),
                ),
                onProgress = { seenPhases += it.phase },
            )
            val shaErr = assertIs<UpdateInstallOutcome.Error>(badShaOutcome)
            assertTrue(shaErr.message.contains("SHA-256", ignoreCase = true))
            assertTrue(UpdateInstallPhase.DOWNLOADING in seenPhases)
            assertTrue(UpdateInstallPhase.VERIFYING in seenPhases)

            // 2. Valid SHA-256 but invalid Ed25519 signature must fail cleanly
            val badSigOutcome = updater.downloadAndInstall(
                manifest = manifest,
                artifact = PlatformReleaseArtifact(
                    downloadUrl = "http://127.0.0.1:$port/Andromeda-macOS.zip",
                    sha256 = goodSha,
                    signature = Base64.getEncoder().encodeToString(ByteArray(64) { 0x42 }),
                    sizeBytes = payload.size.toLong(),
                ),
                onProgress = {},
            )
            val sigErr = assertIs<UpdateInstallOutcome.Error>(badSigOutcome)
            assertTrue(sigErr.message.contains("Ed25519", ignoreCase = true))
        } finally {
            server.stop(0)
        }
    }
}
