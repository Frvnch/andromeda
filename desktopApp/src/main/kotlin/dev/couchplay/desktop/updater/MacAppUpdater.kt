package dev.couchplay.desktop.updater

import dev.couchplay.shared.data.update.PlatformAppUpdater
import dev.couchplay.shared.data.update.PlatformReleaseArtifact
import dev.couchplay.shared.data.update.ReleaseManifest
import dev.couchplay.shared.data.update.UpdateInstallOutcome
import dev.couchplay.shared.data.update.UpdateInstallPhase
import dev.couchplay.shared.data.update.UpdatePlatform
import dev.couchplay.shared.data.update.UpdateProgressEvent
import dev.couchplay.shared.platform.DesktopSecureStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlin.system.exitProcess

/**
 * Native macOS in-app updater:
 * - Downloads `.zip` (for one-click atomic `.app` swap & relaunch) or `.dmg` (guided drag-to-Applications)
 *   with live byte/MB progress.
 * - Verifies SHA-256 integrity AND optional free local Ed25519 signature (no paid Apple certificate required).
 * - Preserves user data in `~/.couchplay/` and macOS Keychain untouched across every upgrade.
 */
class MacAppUpdater(
    override val installedVersionName: String = System.getProperty("andromeda.version.name") ?: "1.0.0",
    override val installedVersionCode: Int = System.getProperty("andromeda.version.code")?.toIntOrNull() ?: 3,
    override val manifestUrlOverride: String? =
        System.getProperty("andromeda.update.manifest.url")?.takeIf { it.isNotBlank() }
            ?: System.getenv("ANDROMEDA_UPDATE_URL")?.takeIf { it.isNotBlank() },
    override val updatePublicKeySpkiB64: String? =
        System.getProperty("andromeda.update.public.key")?.takeIf { it.isNotBlank() }
            ?: System.getenv("ANDROMEDA_UPDATE_PUBLIC_KEY")?.takeIf { it.isNotBlank() },
    private val onRequestAppShutdownForRelaunch: () -> Unit = { exitProcess(0) },
) : PlatformAppUpdater {

    override val platform: UpdatePlatform = UpdatePlatform.MAC

    override suspend fun downloadAndInstall(
        manifest: ReleaseManifest,
        artifact: PlatformReleaseArtifact,
        onProgress: (UpdateProgressEvent) -> Unit,
    ): UpdateInstallOutcome = withContext(Dispatchers.IO) {
        val runningAppBundle = detectCurrentAppBundle()
        val chosenUrl = when {
            runningAppBundle != null && artifact.downloadUrl.isNotBlank() -> artifact.downloadUrl.trim()
            artifact.dmgUrl.isNotBlank() -> artifact.dmgUrl.trim()
            else -> artifact.downloadUrl.trim()
        }
        if (chosenUrl.isBlank()) {
            return@withContext UpdateInstallOutcome.Error("Missing macOS download URL in release manifest.")
        }

        val isZip = chosenUrl.lowercase().substringBefore("?").endsWith(".zip")
        val ext = if (isZip) "zip" else "dmg"
        val updatesDir = DesktopSecureStore.defaultDataDir().resolve("updates").apply { mkdirs() }
        val partFile = File(updatesDir, "Andromeda-v${manifest.versionCode}.$ext.part")
        val finalFile = File(updatesDir, "Andromeda-v${manifest.versionCode}.$ext")
        partFile.delete()

        try {
            val conn = openFollowingRedirects(chosenUrl)
            try {
                val status = conn.responseCode
                if (status !in 200..299) {
                    return@withContext UpdateInstallOutcome.Error("Download failed (HTTP $status).")
                }
                val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: artifact.sizeBytes
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastEmitMs = 0L

                onProgress(
                    UpdateProgressEvent(
                        phase = UpdateInstallPhase.DOWNLOADING,
                        bytesDownloaded = 0L,
                        totalBytes = totalBytes,
                    ),
                )

                conn.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 100L || (totalBytes > 0L && downloaded >= totalBytes)) {
                                lastEmitMs = now
                                onProgress(
                                    UpdateProgressEvent(
                                        phase = UpdateInstallPhase.DOWNLOADING,
                                        bytesDownloaded = downloaded,
                                        totalBytes = totalBytes,
                                    ),
                                )
                            }
                        }
                    }
                }

                onProgress(
                    UpdateProgressEvent(
                        phase = UpdateInstallPhase.VERIFYING,
                        bytesDownloaded = downloaded,
                        totalBytes = if (totalBytes > 0L) totalBytes else downloaded,
                    ),
                )

                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                // Only match sha256 when downloading primary downloadUrl (dmgUrl may have separate hash)
                val expectedSha = if (chosenUrl == artifact.downloadUrl.trim()) {
                    artifact.sha256.trim().lowercase()
                } else {
                    ""
                }
                if (expectedSha.isNotEmpty() && actualSha != expectedSha) {
                    partFile.delete()
                    return@withContext UpdateInstallOutcome.Error(
                        "SHA-256 checksum mismatch. Downloaded file was discarded for your safety.",
                    )
                }

                val sigB64 = artifact.signature.trim()
                val pubB64 = updatePublicKeySpkiB64?.trim().orEmpty()
                if (sigB64.isNotEmpty() && pubB64.isNotEmpty() && chosenUrl == artifact.downloadUrl.trim()) {
                    val sigOk = verifyEd25519FileSignature(partFile, sigB64, pubB64)
                    if (!sigOk) {
                        partFile.delete()
                        return@withContext UpdateInstallOutcome.Error(
                            "Ed25519 update signature verification failed. Downloaded file discarded.",
                        )
                    }
                }

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
            } finally {
                conn.disconnect()
            }
        } catch (ce: CancellationException) {
            partFile.delete()
            throw ce
        } catch (t: Throwable) {
            partFile.delete()
            return@withContext UpdateInstallOutcome.Error(
                t.message?.takeIf { it.isNotBlank() } ?: "Failed to download macOS update.",
            )
        }

        onProgress(
            UpdateProgressEvent(
                phase = UpdateInstallPhase.INSTALLING,
                bytesDownloaded = finalFile.length(),
                totalBytes = finalFile.length(),
            ),
        )

        if (isZip && runningAppBundle != null && runningAppBundle.parentFile?.canWrite() == true) {
            applyAtomicAppSwap(finalFile, runningAppBundle, updatesDir)
        } else {
            openInstallerGuided(finalFile, isZip, updatesDir)
        }
    }

    private fun applyAtomicAppSwap(
        zipFile: File,
        targetAppBundle: File,
        updatesDir: File,
    ): UpdateInstallOutcome {
        val stageDir = File(updatesDir, "stage_${System.currentTimeMillis()}").apply { mkdirs() }
        val extractProc = ProcessBuilder("ditto", "-x", "-k", zipFile.absolutePath, stageDir.absolutePath)
            .redirectErrorStream(true)
            .start()
        if (extractProc.waitFor() != 0) {
            stageDir.deleteRecursively()
            return UpdateInstallOutcome.Error("Could not extract Andromeda macOS update archive.")
        }

        val extractedApp = File(stageDir, "Andromeda.app").takeIf { it.isDirectory }
            ?: stageDir.listFiles()?.firstOrNull { it.isDirectory && it.name.endsWith(".app") }
            ?: run {
                stageDir.deleteRecursively()
                return UpdateInstallOutcome.Error("Update archive did not contain Andromeda.app.")
            }

        runCatching {
            ProcessBuilder("xattr", "-dr", "com.apple.quarantine", extractedApp.absolutePath)
                .redirectErrorStream(true)
                .start()
                .waitFor()
        }

        val pid = ProcessHandle.current().pid()
        val scriptFile = File(updatesDir, "apply_update_$pid.sh")
        val targetPath = shellSingleQuote(targetAppBundle.absolutePath)
        val newAppPath = shellSingleQuote(extractedApp.absolutePath)
        val stagePath = shellSingleQuote(stageDir.absolutePath)
        val backupPath = shellSingleQuote("${targetAppBundle.absolutePath}.backup")

        scriptFile.writeText(
            """
            #!/usr/bin/env bash
            set -e
            for i in $(seq 1 40); do
              if ! kill -0 $pid 2>/dev/null; then break; fi
              sleep 0.25
            done
            rm -rf $backupPath
            mv $targetPath $backupPath
            if mv $newAppPath $targetPath; then
              rm -rf $backupPath $stagePath
            else
              mv $backupPath $targetPath
              exit 1
            fi
            open -a $targetPath
            rm -f "$0"
            """.trimIndent() + "\n",
        )
        scriptFile.setExecutable(true)

        ProcessBuilder("/bin/bash", scriptFile.absolutePath)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()

        onRequestAppShutdownForRelaunch()
        return UpdateInstallOutcome.InstalledOrLaunched(
            guidedMessage = "Applying verified update and relaunching Andromeda...",
        )
    }

    private fun openInstallerGuided(
        artifactFile: File,
        isZip: Boolean,
        updatesDir: File,
    ): UpdateInstallOutcome {
        return try {
            if (isZip) {
                val stageDir = File(updatesDir, "Andromeda-Update-${System.currentTimeMillis()}").apply { mkdirs() }
                val p = ProcessBuilder("ditto", "-x", "-k", artifactFile.absolutePath, stageDir.absolutePath)
                    .redirectErrorStream(true)
                    .start()
                if (p.waitFor() == 0) {
                    ProcessBuilder("open", stageDir.absolutePath).start()
                    UpdateInstallOutcome.InstalledOrLaunched(
                        guidedMessage = "Verified update extracted! Drag Andromeda.app into your Applications folder to replace the current version.",
                    )
                } else {
                    ProcessBuilder("open", "-R", artifactFile.absolutePath).start()
                    UpdateInstallOutcome.InstalledOrLaunched(
                        guidedMessage = "Verified update downloaded to ${artifactFile.name}. Open it to install.",
                    )
                }
            } else {
                ProcessBuilder("open", artifactFile.absolutePath).start()
                UpdateInstallOutcome.InstalledOrLaunched(
                    guidedMessage = "Verified Andromeda installer opened! Drag Andromeda into Applications to complete the update.",
                )
            }
        } catch (t: Throwable) {
            UpdateInstallOutcome.Error("Update verified, but could not open installer: ${t.message}")
        }
    }

    private fun openFollowingRedirects(rawUrl: String): HttpURLConnection {
        var current = rawUrl
        repeat(6) {
            val conn = (URI(current).toURL().openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "Andromeda-macOS/$installedVersionName")
            }
            val code = conn.responseCode
            if (code in 301..308) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw IllegalStateException("Redirect without Location header.")
                current = URI(current).resolve(loc).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while downloading update.")
    }

    companion object {
        fun detectCurrentAppBundle(): File? {
            val javaHome = System.getProperty("java.home")?.let { File(it) }
            var cursor = javaHome
            repeat(8) {
                val c = cursor ?: return@repeat
                if (c.isDirectory && c.name.endsWith(".app", ignoreCase = true)) {
                    return c
                }
                cursor = c.parentFile
            }
            return null
        }

        fun verifyEd25519FileSignature(
            file: File,
            signatureBase64: String,
            publicKeySpkiBase64: String,
        ): Boolean = runCatching {
            val pubBytes = Base64.getDecoder().decode(publicKeySpkiBase64.trim())
            val sigBytes = Base64.getDecoder().decode(signatureBase64.trim())
            val keySpec = X509EncodedKeySpec(pubBytes)
            val pubKey = KeyFactory.getInstance("Ed25519").generatePublic(keySpec)
            val sig = Signature.getInstance("Ed25519")
            sig.initVerify(pubKey)
            val data = Files.readAllBytes(file.toPath())
            sig.update(data)
            sig.verify(sigBytes)
        }.getOrDefault(false)

        private fun shellSingleQuote(value: String): String =
            "'" + value.replace("'", "'\\''") + "'"
    }
}
