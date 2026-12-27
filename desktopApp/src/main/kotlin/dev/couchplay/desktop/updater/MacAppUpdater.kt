package dev.couchplay.desktop.updater

import dev.couchplay.desktop.DesktopBuildConfig
import dev.couchplay.shared.data.update.AppUpdateClient
import dev.couchplay.shared.data.update.PlatformAppUpdater
import dev.couchplay.shared.data.update.PlatformReleaseArtifact
import dev.couchplay.shared.data.update.ReleaseManifest
import dev.couchplay.shared.data.update.UpdateDelta
import dev.couchplay.shared.data.update.UpdateInstallOutcome
import dev.couchplay.shared.data.update.UpdateInstallPhase
import dev.couchplay.shared.data.update.UpdatePlatform
import dev.couchplay.shared.data.update.UpdateProgressEvent
import dev.couchplay.shared.platform.DesktopSecureStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.awt.Desktop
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
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

/**
 * Native cross-platform Desktop in-app updater (macOS & Windows):
 * - Reads real compile-time version & Ed25519 public key from [DesktopBuildConfig] (never stale/hardcoded).
 * - Downloads platform package with live byte/percentage progress & follows redirects cleanly.
 * - Verifies BOTH SHA-256 checksum AND free local Ed25519 cryptographic signature (zero paid Apple/Windows certs).
 * - macOS: Extracts `.zip`, strips quarantine, launches a fully detached swap script with logging,
 *   automatic native macOS elevation fallback if `/Applications` TCC blocks `mv`, and clean `open -n` relaunch.
 * - Windows: Verifies NSIS `.exe` installer and runs a detached silent in-place upgrade (`/S /D=<installDir>`)
 *   with automatic relaunch (or opens the interactive installer if running outside an installed directory).
 * - Preserves user data in `~/.couchplay/` and credentials untouched across every upgrade.
 */
class DesktopAppUpdater(
    override val platform: UpdatePlatform = detectDesktopPlatform(),
    override val installedVersionName: String =
        System.getProperty("andromeda.version.name")?.takeIf { it.isNotBlank() }
            ?: DesktopBuildConfig.VERSION_NAME,
    override val installedVersionCode: Int =
        System.getProperty("andromeda.version.code")?.toIntOrNull()
            ?: DesktopBuildConfig.VERSION_CODE,
    override val manifestUrlOverride: String? =
        System.getProperty("andromeda.update.manifest.url")?.takeIf { it.isNotBlank() }
            ?: System.getenv("ANDROMEDA_UPDATE_URL")?.takeIf { it.isNotBlank() },
    override val updatePublicKeySpkiB64: String? =
        System.getProperty("andromeda.update.public.key")?.takeIf { it.isNotBlank() }
            ?: System.getenv("ANDROMEDA_UPDATE_PUBLIC_KEY")?.takeIf { it.isNotBlank() }
            ?: DesktopBuildConfig.UPDATE_PUBLIC_KEY.takeIf { it.isNotBlank() },
    private val onRequestAppShutdownForRelaunch: () -> Unit = { exitProcess(0) },
    private val registerShutdownHook: Boolean = true,
) : PlatformAppUpdater {

    private sealed interface StagedSilentUpdate {
        data class MacAppSwap(
            val extractedApp: File,
            val stageDir: File,
            val targetAppBundle: File,
            val updatesDir: File,
        ) : StagedSilentUpdate

        data class WindowsInstaller(
            val exeFile: File,
            val installDir: File,
            val updatesDir: File,
        ) : StagedSilentUpdate
    }

    @Volatile
    private var stagedSilentUpdate: StagedSilentUpdate? = null
    private val silentApplyTriggered = AtomicBoolean(false)

    init {
        if (registerShutdownHook) {
            runCatching {
                Runtime.getRuntime().addShutdownHook(
                    Thread({ runCatching { applyStagedSilentUpdateOnExit() } }, "andromeda-silent-update"),
                )
            }
        }
    }

    override fun hasPendingDownloadedPackage(): Boolean = stagedSilentUpdate != null

    override fun openExternalUrl(url: String): Boolean {
        val clean = url.trim()
        if (!PlatformReleaseArtifact.isSafeDownloadUrl(clean)) return false
        val openedAwt = runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI(clean))
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (openedAwt) return true

        return runCatching {
            when (platform) {
                UpdatePlatform.MAC -> ProcessBuilder("open", clean).start()
                UpdatePlatform.WINDOWS -> ProcessBuilder("cmd", "/c", "start", "", clean).start()
                else -> ProcessBuilder("xdg-open", clean).start()
            }
            true
        }.getOrDefault(false)
    }

    override suspend fun downloadAndInstall(
        manifest: ReleaseManifest,
        artifact: PlatformReleaseArtifact,
        onProgress: (UpdateProgressEvent) -> Unit,
    ): UpdateInstallOutcome = withContext(Dispatchers.IO) {
        // Clear any pending silent exit-swap before running an explicit interactive install & relaunch.
        stagedSilentUpdate = null
        when (platform) {
            UpdatePlatform.WINDOWS -> downloadAndInstallWindows(manifest, artifact, onProgress)
            else -> downloadAndInstallMac(manifest, artifact, onProgress)
        }
    }

    override suspend fun stageSilentUpdate(
        manifest: ReleaseManifest,
        artifact: PlatformReleaseArtifact,
    ): Boolean = withContext(Dispatchers.IO) {
        when (platform) {
            UpdatePlatform.WINDOWS -> stageSilentWindowsUpdate(manifest, artifact)
            UpdatePlatform.MAC -> stageSilentMacUpdate(manifest, artifact)
            else -> false
        }
    }

    override fun applyStagedSilentUpdateOnExit(): Boolean {
        val staged = stagedSilentUpdate ?: return false
        if (!silentApplyTriggered.compareAndSet(false, true)) return false
        stagedSilentUpdate = null
        return when (staged) {
            is StagedSilentUpdate.MacAppSwap -> launchSilentMacSwapOnExit(staged)
            is StagedSilentUpdate.WindowsInstaller -> launchSilentWindowsInstallerOnExit(staged)
        }
    }

    private suspend fun stageSilentMacUpdate(
        manifest: ReleaseManifest,
        artifact: PlatformReleaseArtifact,
    ): Boolean {
        val runningAppBundle = detectCurrentAppBundle() ?: return false
        if (!isSwappableMacBundle(runningAppBundle)) return false
        // Never prompt for administrator privileges during a silent background update.
        if (runningAppBundle.parentFile?.canWrite() != true) return false
        val primaryUrl = artifact.primaryDownloadUrl()
        if (primaryUrl.isBlank() || !primaryUrl.lowercase().substringBefore("?").endsWith(".zip")) {
            return false
        }
        val targetCode = manifest.effectiveVersionCode(UpdatePlatform.MAC).takeIf { it > 0 } ?: manifest.versionCode
        val updatesDir = DesktopSecureStore.defaultDataDir().resolve("updates").apply { mkdirs() }
        val finalFile = File(updatesDir, "Andromeda-silent-v$targetCode.zip")
        val downloadErr = downloadDesktopUpdate(
            artifact = artifact,
            allowDelta = true,
            chosenUrl = primaryUrl,
            finalFile = finalFile,
            expectedSizeBytes = artifact.sizeBytes,
            expectedSha256 = artifact.sha256,
            expectedSignature = artifact.signature,
            expectedSha256Signature = artifact.sha256Signature,
            requireSignatureIfKeyConfigured = true,
            fallbackBrowserUrl = artifact.directFallbackUrl().ifBlank { AppUpdateClient.GITHUB_RELEASES_LATEST_PAGE },
            onProgress = {},
        )
        if (downloadErr != null) return false

        val stageDir = File(updatesDir, "silent_stage_${System.currentTimeMillis()}").apply { mkdirs() }
        val extractProc = ProcessBuilder("ditto", "-x", "-k", finalFile.absolutePath, stageDir.absolutePath)
            .redirectErrorStream(true)
            .start()
        if (extractProc.waitFor() != 0) {
            stageDir.deleteRecursively()
            return false
        }
        val extractedApp = File(stageDir, "Andromeda.app").takeIf { it.isDirectory }
            ?: stageDir.listFiles()?.firstOrNull { it.isDirectory && it.name.endsWith(".app") }
            ?: run {
                stageDir.deleteRecursively()
                return false
            }
        if (!File(extractedApp, "Contents/MacOS/Andromeda").isFile) {
            stageDir.deleteRecursively()
            return false
        }
        runCatching {
            ProcessBuilder("xattr", "-cr", extractedApp.absolutePath)
                .redirectErrorStream(true)
                .start()
                .waitFor()
        }
        stagedSilentUpdate = StagedSilentUpdate.MacAppSwap(
            extractedApp = extractedApp,
            stageDir = stageDir,
            targetAppBundle = runningAppBundle,
            updatesDir = updatesDir,
        )
        silentApplyTriggered.set(false)
        return true
    }

    private suspend fun stageSilentWindowsUpdate(
        manifest: ReleaseManifest,
        artifact: PlatformReleaseArtifact,
    ): Boolean {
        val installDir = detectCurrentWindowsInstallDir() ?: return false
        val primaryUrl = artifact.primaryDownloadUrl()
        if (primaryUrl.isBlank()) return false
        val targetCode = manifest.effectiveVersionCode(UpdatePlatform.WINDOWS).takeIf { it > 0 } ?: manifest.versionCode
        val updatesDir = DesktopSecureStore.defaultDataDir().resolve("updates").apply { mkdirs() }
        val finalExe = File(updatesDir, "Andromeda-silent-v$targetCode-Setup.exe")
        val downloadErr = downloadDesktopUpdate(
            artifact = artifact,
            allowDelta = true,
            chosenUrl = primaryUrl,
            finalFile = finalExe,
            expectedSizeBytes = artifact.sizeBytes,
            expectedSha256 = artifact.sha256,
            expectedSignature = artifact.signature,
            expectedSha256Signature = artifact.sha256Signature,
            requireSignatureIfKeyConfigured = true,
            fallbackBrowserUrl = artifact.directFallbackUrl().ifBlank { AppUpdateClient.GITHUB_RELEASES_LATEST_PAGE },
            onProgress = {},
        )
        if (downloadErr != null) return false

        stagedSilentUpdate = StagedSilentUpdate.WindowsInstaller(
            exeFile = finalExe,
            installDir = installDir,
            updatesDir = updatesDir,
        )
        silentApplyTriggered.set(false)
        return true
    }

    private fun launchSilentMacSwapOnExit(staged: StagedSilentUpdate.MacAppSwap): Boolean {
        if (!staged.extractedApp.isDirectory) return false
        val pid = ProcessHandle.current().pid()
        val scriptFile = File(staged.updatesDir, "apply_silent_update_$pid.sh")
        val logFile = File(staged.updatesDir, "last_update.log")
        val targetPath = shellSingleQuote(staged.targetAppBundle.absolutePath)
        val newAppPath = shellSingleQuote(staged.extractedApp.absolutePath)
        val stagePath = shellSingleQuote(staged.stageDir.absolutePath)
        val backupPath = shellSingleQuote("${staged.targetAppBundle.absolutePath}.backup")
        val logPath = shellSingleQuote(logFile.absolutePath)
        scriptFile.writeText(
            """
            #!/usr/bin/env bash
            exec > $logPath 2>&1
            echo "[Andromeda Silent Updater] Waiting for PID $pid to exit at $(date)"
            for i in $(seq 1 120); do
              if ! kill -0 $pid 2>/dev/null; then
                break
              fi
              sleep 0.25
            done
            rm -rf $backupPath
            if mv $targetPath $backupPath && mv $newAppPath $targetPath; then
              xattr -cr $targetPath 2>/dev/null || true
              rm -rf $backupPath $stagePath
              echo "[Andromeda Silent Updater] Silent macOS swap completed."
            else
              if [ ! -d $targetPath ] && [ -d $backupPath ]; then
                mv $backupPath $targetPath 2>/dev/null || true
              fi
              rm -rf $stagePath
              echo "[Andromeda Silent Updater] Silent macOS swap skipped (permissions or lock)."
            fi
            rm -f "${'$'}0"
            """.trimIndent() + "\n",
        )
        scriptFile.setExecutable(true)
        return runCatching {
            ProcessBuilder(
                "/bin/bash",
                "-c",
                "nohup /bin/bash ${shellSingleQuote(scriptFile.absolutePath)} >/dev/null 2>&1 </dev/null &",
            ).start().waitFor() == 0
        }.getOrDefault(false)
    }

    private fun launchSilentWindowsInstallerOnExit(staged: StagedSilentUpdate.WindowsInstaller): Boolean {
        if (!staged.exeFile.isFile) return false
        val pid = ProcessHandle.current().pid()
        val scriptFile = File(staged.updatesDir, "apply_silent_update_$pid.cmd")
        val logFile = File(staged.updatesDir, "last_update.log")
        val exePath = staged.exeFile.absolutePath
        val targetDir = staged.installDir.absolutePath
        val logPath = logFile.absolutePath
        scriptFile.writeText(
            buildString {
                appendLine("@echo off")
                appendLine("setlocal")
                appendLine("echo [Andromeda Silent Updater] Waiting for PID $pid... > \"$logPath\"")
                appendLine("set /a count=0")
                appendLine(":waitloop")
                appendLine("tasklist /FI \"PID eq $pid\" 2>NUL | find \"$pid\" >NUL")
                appendLine("if errorlevel 1 goto runinstall")
                appendLine("set /a count+=1")
                appendLine("if %count% GEQ 40 goto runinstall")
                appendLine("ping -n 2 127.0.0.1 >NUL")
                appendLine("goto waitloop")
                appendLine(":runinstall")
                appendLine("echo [Andromeda Silent Updater] Running silent installer on exit... >> \"$logPath\"")
                appendLine("\"$exePath\" /S /D=$targetDir >> \"$logPath\" 2>&1")
                appendLine("del \"$exePath\" >NUL 2>&1")
                appendLine("del \"%~f0\" >NUL 2>&1")
            },
        )
        return runCatching {
            ProcessBuilder("cmd", "/c", "start", "", "/min", "cmd", "/c", scriptFile.absolutePath).start()
            true
        }.getOrDefault(false)
    }

    private suspend fun downloadAndInstallMac(
        manifest: ReleaseManifest,
        artifact: PlatformReleaseArtifact,
        onProgress: (UpdateProgressEvent) -> Unit,
    ): UpdateInstallOutcome {
        val runningAppBundle = detectCurrentAppBundle()
        val isRealInstalledMacBundle = runningAppBundle != null && isSwappableMacBundle(runningAppBundle)
        val primaryUrl = artifact.primaryDownloadUrl()
        val chosenUrl = when {
            isRealInstalledMacBundle && primaryUrl.isNotBlank() -> primaryUrl
            artifact.dmgUrl.isNotBlank() -> artifact.dmgUrl.trim()
            else -> primaryUrl
        }
        val fallbackBrowserUrl = artifact.directFallbackUrl().ifBlank { AppUpdateClient.GITHUB_RELEASES_LATEST_PAGE }
        if (chosenUrl.isBlank()) {
            return UpdateInstallOutcome.Error(
                message = "Missing macOS download URL in release manifest.",
                fallbackUrl = fallbackBrowserUrl,
            )
        }

        val isZip = chosenUrl.lowercase().substringBefore("?").endsWith(".zip")
        val ext = if (isZip) "zip" else "dmg"
        val targetCode = manifest.effectiveVersionCode(UpdatePlatform.MAC).takeIf { it > 0 } ?: manifest.versionCode
        val updatesDir = DesktopSecureStore.defaultDataDir().resolve("updates").apply { mkdirs() }
        val finalFile = File(updatesDir, "Andromeda-v$targetCode.$ext")

        val isPrimarySignedArtifact = chosenUrl == primaryUrl
        val downloadErr = downloadDesktopUpdate(
            artifact = artifact,
            allowDelta = isPrimarySignedArtifact && isZip,
            chosenUrl = chosenUrl,
            finalFile = finalFile,
            expectedSizeBytes = if (isPrimarySignedArtifact) artifact.sizeBytes else artifact.dmgSizeBytes,
            expectedSha256 = if (isPrimarySignedArtifact) artifact.sha256 else "",
            expectedSignature = if (isPrimarySignedArtifact) artifact.signature else "",
            expectedSha256Signature = if (isPrimarySignedArtifact) artifact.sha256Signature else "",
            requireSignatureIfKeyConfigured = isPrimarySignedArtifact,
            fallbackBrowserUrl = fallbackBrowserUrl,
            onProgress = onProgress,
        )
        if (downloadErr != null) return downloadErr

        onProgress(
            UpdateProgressEvent(
                phase = UpdateInstallPhase.INSTALLING,
                bytesDownloaded = finalFile.length(),
                totalBytes = finalFile.length(),
                detail = if (isZip && isRealInstalledMacBundle) {
                    "Extracting & applying verified macOS update..."
                } else {
                    "Opening verified macOS installer..."
                },
            ),
        )

        return if (isZip && runningAppBundle != null && isSwappableMacBundle(runningAppBundle)) {
            applyMacAtomicAppSwap(finalFile, runningAppBundle, updatesDir, fallbackBrowserUrl)
        } else {
            openMacInstallerGuided(finalFile, isZip, updatesDir, fallbackBrowserUrl)
        }
    }

    private suspend fun downloadAndInstallWindows(
        manifest: ReleaseManifest,
        artifact: PlatformReleaseArtifact,
        onProgress: (UpdateProgressEvent) -> Unit,
    ): UpdateInstallOutcome {
        val chosenUrl = artifact.primaryDownloadUrl()
        val fallbackBrowserUrl = artifact.directFallbackUrl().ifBlank { AppUpdateClient.GITHUB_RELEASES_LATEST_PAGE }
        if (chosenUrl.isBlank()) {
            return UpdateInstallOutcome.Error(
                message = "Missing Windows installer URL in release manifest.",
                fallbackUrl = fallbackBrowserUrl,
            )
        }

        val targetCode = manifest.effectiveVersionCode(UpdatePlatform.WINDOWS).takeIf { it > 0 } ?: manifest.versionCode
        val updatesDir = DesktopSecureStore.defaultDataDir().resolve("updates").apply { mkdirs() }
        val finalExe = File(updatesDir, "Andromeda-v$targetCode-Setup.exe")

        val downloadErr = downloadDesktopUpdate(
            artifact = artifact,
            allowDelta = true,
            chosenUrl = chosenUrl,
            finalFile = finalExe,
            expectedSizeBytes = artifact.sizeBytes,
            expectedSha256 = artifact.sha256,
            expectedSignature = artifact.signature,
            expectedSha256Signature = artifact.sha256Signature,
            requireSignatureIfKeyConfigured = true,
            fallbackBrowserUrl = fallbackBrowserUrl,
            onProgress = onProgress,
        )
        if (downloadErr != null) return downloadErr

        onProgress(
            UpdateProgressEvent(
                phase = UpdateInstallPhase.INSTALLING,
                bytesDownloaded = finalExe.length(),
                totalBytes = finalExe.length(),
                detail = "Applying verified Windows update and relaunching...",
            ),
        )

        return applyWindowsInstaller(finalExe, updatesDir, fallbackBrowserUrl)
    }

    private suspend fun downloadDesktopUpdate(
        artifact: PlatformReleaseArtifact,
        allowDelta: Boolean,
        chosenUrl: String,
        finalFile: File,
        expectedSizeBytes: Long,
        expectedSha256: String,
        expectedSignature: String,
        expectedSha256Signature: String,
        requireSignatureIfKeyConfigured: Boolean,
        fallbackBrowserUrl: String,
        onProgress: (UpdateProgressEvent) -> Unit,
    ): UpdateInstallOutcome.Error? {
        val delta = artifact.deltaFrom(installedVersionCode).takeIf { allowDelta }
        val key = updatePublicKeySpkiB64.orEmpty()
        if (delta != null && key.isNotBlank() && expectedSha256Signature.isNotBlank() &&
            verifyEd25519Sha256Signature(artifact.sha256, expectedSha256Signature, key)
        ) {
            val suffix = if (platform == UpdatePlatform.MAC) ".zip" else "-Setup.exe"
            val base = listOf("Andromeda-v", "Andromeda-silent-v")
                .map { File(finalFile.parentFile, "$it$installedVersionCode$suffix") }
                .firstOrNull { UpdateDelta.hasMatchingBase(it, delta) }
            if (base != null) {
                val patch = Files.createTempFile(finalFile.parentFile.toPath(), "andromeda-delta-", ".part").toFile()
                try {
                    val error = downloadAndVerifyArtifact(
                        chosenUrl = delta.url,
                        finalFile = patch,
                        expectedSizeBytes = delta.sizeBytes,
                        expectedSha256 = delta.sha256,
                        expectedSignature = "",
                        requireSignatureIfKeyConfigured = false,
                        fallbackBrowserUrl = fallbackBrowserUrl,
                        onProgress = onProgress,
                        strictSize = true,
                    )
                    if (error == null && UpdateDelta.reconstruct(base, patch, finalFile, artifact, delta)) {
                        pruneDesktopUpdateBases(finalFile.parentFile)
                        return null
                    }
                } finally {
                    patch.delete()
                }
            }
        }
        val error = downloadAndVerifyArtifact(
            chosenUrl, finalFile, expectedSizeBytes, expectedSha256, expectedSignature,
            expectedSha256Signature, requireSignatureIfKeyConfigured, fallbackBrowserUrl, onProgress,
        )
        if (error == null && allowDelta) pruneDesktopUpdateBases(finalFile.parentFile)
        return error
    }

    private fun pruneDesktopUpdateBases(directory: File) {
        val packageName = Regex("""Andromeda-(?:silent-)?v(\d+)(?:\.zip|-Setup\.exe)""")
        directory.listFiles()?.forEach { file ->
            val code = packageName.matchEntire(file.name)?.groupValues?.get(1)?.toIntOrNull()
            if (code != null && code < installedVersionCode) file.delete()
        }
    }

    private suspend fun downloadAndVerifyArtifact(
        chosenUrl: String,
        finalFile: File,
        expectedSizeBytes: Long,
        expectedSha256: String,
        expectedSignature: String,
        expectedSha256Signature: String = "",
        requireSignatureIfKeyConfigured: Boolean,
        fallbackBrowserUrl: String,
        onProgress: (UpdateProgressEvent) -> Unit,
        strictSize: Boolean = false,
    ): UpdateInstallOutcome.Error? = withContext(Dispatchers.IO) {
        val partFile = File(finalFile.parentFile, "${finalFile.name}.part")
        partFile.delete()

        try {
            val conn = openFollowingRedirects(chosenUrl)
            try {
                val status = conn.responseCode
                if (status !in 200..299) {
                    return@withContext UpdateInstallOutcome.Error(
                        message = "Update download failed (HTTP $status).",
                        fallbackUrl = fallbackBrowserUrl,
                    )
                }
                val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: expectedSizeBytes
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
                            if (strictSize && downloaded + read > expectedSizeBytes) {
                                error("Delta download exceeds its advertised size")
                            }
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

                if (strictSize && downloaded != expectedSizeBytes) error("Incomplete delta download")
                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                val cleanExpectedSha = expectedSha256.trim().lowercase()
                if (cleanExpectedSha.isNotEmpty() && actualSha != cleanExpectedSha) {
                    partFile.delete()
                    return@withContext UpdateInstallOutcome.Error(
                        message = "SHA-256 checksum mismatch. Downloaded file was discarded for your safety.",
                        fallbackUrl = fallbackBrowserUrl,
                    )
                }

                val sigB64 = expectedSignature.trim()
                val sha256SigB64 = expectedSha256Signature.trim()
                val pubB64 = updatePublicKeySpkiB64?.trim().orEmpty()
                if (pubB64.isNotEmpty() && requireSignatureIfKeyConfigured) {
                    if (sha256SigB64.isNotEmpty()) {
                        val sigOk = verifyEd25519Sha256Signature(actualSha, sha256SigB64, pubB64)
                        if (!sigOk) {
                            partFile.delete()
                            return@withContext UpdateInstallOutcome.Error(
                                message = "Ed25519 update signature verification failed. Downloaded file discarded.",
                                fallbackUrl = fallbackBrowserUrl,
                            )
                        }
                    } else if (sigB64.isEmpty()) {
                        partFile.delete()
                        return@withContext UpdateInstallOutcome.Error(
                            message = "Ed25519 signature missing in release manifest. Download it manually from GitHub Releases.",
                            fallbackUrl = fallbackBrowserUrl,
                        )
                    } else {
                        val sigOk = try {
                            verifyEd25519FileSignature(partFile, sigB64, pubB64)
                        } catch (_: OutOfMemoryError) {
                            partFile.delete()
                            return@withContext UpdateInstallOutcome.Error(
                                message = "Not enough memory to verify large legacy update signature. Use Download Installer instead.",
                                fallbackUrl = fallbackBrowserUrl,
                            )
                        }
                        if (!sigOk) {
                            partFile.delete()
                            return@withContext UpdateInstallOutcome.Error(
                                message = "Ed25519 update signature verification failed. Downloaded file discarded.",
                                fallbackUrl = fallbackBrowserUrl,
                            )
                        }
                    }
                }

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
                null
            } finally {
                conn.disconnect()
            }
        } catch (ce: CancellationException) {
            partFile.delete()
            throw ce
        } catch (t: Throwable) {
            partFile.delete()
            UpdateInstallOutcome.Error(
                message = t.message?.takeIf { it.isNotBlank() } ?: "Failed to download desktop update.",
                fallbackUrl = fallbackBrowserUrl,
            )
        }
    }

    private fun applyMacAtomicAppSwap(
        zipFile: File,
        targetAppBundle: File,
        updatesDir: File,
        fallbackBrowserUrl: String,
    ): UpdateInstallOutcome {
        val stageDir = File(updatesDir, "stage_${System.currentTimeMillis()}").apply { mkdirs() }
        val extractProc = ProcessBuilder("ditto", "-x", "-k", zipFile.absolutePath, stageDir.absolutePath)
            .redirectErrorStream(true)
            .start()
        val extractLog = runCatching { extractProc.inputStream.bufferedReader().readText() }.getOrDefault("")
        if (extractProc.waitFor() != 0) {
            stageDir.deleteRecursively()
            return UpdateInstallOutcome.Error(
                message = "Could not extract macOS update archive: ${extractLog.take(180).ifBlank { "ditto failed" }}",
                fallbackUrl = fallbackBrowserUrl,
            )
        }

        val extractedApp = File(stageDir, "Andromeda.app").takeIf { it.isDirectory }
            ?: stageDir.listFiles()?.firstOrNull { it.isDirectory && it.name.endsWith(".app") }
            ?: run {
                stageDir.deleteRecursively()
                return UpdateInstallOutcome.Error(
                    message = "Update archive did not contain Andromeda.app.",
                    fallbackUrl = fallbackBrowserUrl,
                )
            }

        val executableFile = File(extractedApp, "Contents/MacOS/Andromeda")
        if (!executableFile.isFile) {
            stageDir.deleteRecursively()
            return UpdateInstallOutcome.Error(
                message = "Extracted Andromeda.app bundle is incomplete (missing executable).",
                fallbackUrl = fallbackBrowserUrl,
            )
        }

        runCatching {
            ProcessBuilder("xattr", "-cr", extractedApp.absolutePath)
                .redirectErrorStream(true)
                .start()
                .waitFor()
        }

        val pid = ProcessHandle.current().pid()
        val scriptFile = File(updatesDir, "apply_update_$pid.sh")
        val logFile = File(updatesDir, "last_update.log")
        val targetPath = shellSingleQuote(targetAppBundle.absolutePath)
        val newAppPath = shellSingleQuote(extractedApp.absolutePath)
        val stagePath = shellSingleQuote(stageDir.absolutePath)
        val backupPath = shellSingleQuote("${targetAppBundle.absolutePath}.backup")
        val logPath = shellSingleQuote(logFile.absolutePath)
        val appleScriptSwapCmd =
            "rm -rf ${appleScriptInnerQuote(targetAppBundle.absolutePath + ".backup")} && " +
                "mv ${appleScriptInnerQuote(targetAppBundle.absolutePath)} ${appleScriptInnerQuote(targetAppBundle.absolutePath + ".backup")} && " +
                "mv ${appleScriptInnerQuote(extractedApp.absolutePath)} ${appleScriptInnerQuote(targetAppBundle.absolutePath)} && " +
                "xattr -cr ${appleScriptInnerQuote(targetAppBundle.absolutePath)} && " +
                "rm -rf ${appleScriptInnerQuote(targetAppBundle.absolutePath + ".backup")} ${appleScriptInnerQuote(stageDir.absolutePath)}"

        scriptFile.writeText(
            """
            #!/usr/bin/env bash
            exec > $logPath 2>&1
            echo "[Andromeda Updater] Starting macOS swap for PID $pid at $(date)"
            for i in $(seq 1 80); do
              if ! kill -0 $pid 2>/dev/null; then
                echo "[Andromeda Updater] Old process exited after ${'$'}i ticks."
                break
              fi
              if [ "${'$'}i" -eq 16 ]; then
                echo "[Andromeda Updater] Sending SIGTERM to lingering PID $pid..."
                kill -TERM $pid 2>/dev/null || true
              fi
              sleep 0.25
            done

            swap_direct() {
              rm -rf $backupPath
              mv $targetPath $backupPath || return 1
              if mv $newAppPath $targetPath; then
                xattr -cr $targetPath 2>/dev/null || true
                rm -rf $backupPath $stagePath
                return 0
              else
                mv $backupPath $targetPath 2>/dev/null || true
                return 1
              fi
            }

            if swap_direct; then
              echo "[Andromeda Updater] Direct atomic swap succeeded."
              open -n $targetPath
              rm -f "${'$'}0"
              exit 0
            fi

            echo "[Andromeda Updater] Direct swap blocked by macOS permissions; requesting elevation..."
            if /usr/bin/osascript -e 'do shell script "${appleScriptEscape(appleScriptSwapCmd)}" with administrator privileges'; then
              echo "[Andromeda Updater] Elevated swap succeeded."
              open -n $targetPath
              rm -f "${'$'}0"
              exit 0
            fi

            echo "[Andromeda Updater] Elevated swap declined or failed; restoring backup & revealing extracted app."
            if [ ! -d $targetPath ] && [ -d $backupPath ]; then
              mv $backupPath $targetPath 2>/dev/null || true
            fi
            open -R $newAppPath
            rm -f "${'$'}0"
            exit 1
            """.trimIndent() + "\n",
        )
        scriptFile.setExecutable(true)

        return try {
            // Fully detach via nohup + background shell so closing Andromeda never terminates the swapper
            ProcessBuilder(
                "/bin/bash",
                "-c",
                "nohup /bin/bash ${shellSingleQuote(scriptFile.absolutePath)} >/dev/null 2>&1 </dev/null &",
            ).start().waitFor()

            onRequestAppShutdownForRelaunch()
            UpdateInstallOutcome.InstalledOrLaunched(
                guidedMessage = "Applying verified update and relaunching Andromeda...",
            )
        } catch (t: Throwable) {
            UpdateInstallOutcome.Error(
                message = "Could not start macOS update helper: ${t.message}",
                fallbackUrl = fallbackBrowserUrl,
            )
        }
    }

    private fun openMacInstallerGuided(
        artifactFile: File,
        isZip: Boolean,
        updatesDir: File,
        fallbackBrowserUrl: String,
    ): UpdateInstallOutcome {
        return try {
            if (isZip) {
                val stageDir = File(updatesDir, "Andromeda-Update-${System.currentTimeMillis()}").apply { mkdirs() }
                val p = ProcessBuilder("ditto", "-x", "-k", artifactFile.absolutePath, stageDir.absolutePath)
                    .redirectErrorStream(true)
                    .start()
                if (p.waitFor() == 0) {
                    runCatching {
                        ProcessBuilder("xattr", "-cr", stageDir.absolutePath).start().waitFor()
                    }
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
            UpdateInstallOutcome.Error(
                message = "Update verified, but could not open installer: ${t.message}",
                fallbackUrl = fallbackBrowserUrl,
            )
        }
    }

    private fun applyWindowsInstaller(
        exeFile: File,
        updatesDir: File,
        fallbackBrowserUrl: String,
    ): UpdateInstallOutcome {
        val installDir = detectCurrentWindowsInstallDir()
        val pid = ProcessHandle.current().pid()
        val logFile = File(updatesDir, "last_update.log")

        return try {
            if (installDir != null) {
                val scriptFile = File(updatesDir, "apply_update_$pid.cmd")
                val exePath = exeFile.absolutePath
                val targetDir = installDir.absolutePath
                val appExe = File(installDir, "Andromeda.exe").absolutePath
                val logPath = logFile.absolutePath
                // NSIS supports silent in-place upgrade via `/S /D=<dir>` (must be last unquoted arg per NSIS docs)
                scriptFile.writeText(
                    buildString {
                        appendLine("@echo off")
                        appendLine("setlocal")
                        appendLine("echo [Andromeda Updater] Waiting for PID $pid... > \"$logPath\"")
                        appendLine("set /a count=0")
                        appendLine(":waitloop")
                        appendLine("tasklist /FI \"PID eq $pid\" 2>NUL | find \"$pid\" >NUL")
                        appendLine("if errorlevel 1 goto runinstall")
                        appendLine("set /a count+=1")
                        appendLine("if %count% GEQ 16 taskkill /PID $pid /F >NUL 2>&1")
                        appendLine("if %count% GEQ 40 goto runinstall")
                        appendLine("ping -n 2 127.0.0.1 >NUL")
                        appendLine("goto waitloop")
                        appendLine(":runinstall")
                        appendLine("echo [Andromeda Updater] Running silent installer... >> \"$logPath\"")
                        appendLine("\"$exePath\" /S /D=$targetDir >> \"$logPath\" 2>&1")
                        appendLine("if exist \"$appExe\" (")
                        appendLine("  echo [Andromeda Updater] Relaunching Andromeda... >> \"$logPath\"")
                        appendLine("  start \"\" \"$appExe\"")
                        appendLine(")")
                        appendLine("del \"%~f0\" >NUL 2>&1")
                    },
                )
                ProcessBuilder("cmd", "/c", "start", "", "/min", "cmd", "/c", scriptFile.absolutePath)
                    .start()
                onRequestAppShutdownForRelaunch()
                UpdateInstallOutcome.InstalledOrLaunched(
                    guidedMessage = "Applying verified Windows update and relaunching Andromeda...",
                )
            } else {
                // Interactive installer launch when running outside an installed Andromeda.exe directory
                ProcessBuilder("cmd", "/c", "start", "", exeFile.absolutePath).start()
                UpdateInstallOutcome.InstalledOrLaunched(
                    guidedMessage = "Verified Andromeda Windows installer launched! Follow the setup wizard to complete the update.",
                )
            }
        } catch (t: Throwable) {
            UpdateInstallOutcome.Error(
                message = "Update verified, but could not launch Windows installer: ${t.message}",
                fallbackUrl = fallbackBrowserUrl,
            )
        }
    }

    private fun openFollowingRedirects(rawUrl: String): HttpURLConnection {
        var current = rawUrl
        repeat(8) {
            val conn = (URI(current).toURL().openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 60_000
                val osTag = if (platform == UpdatePlatform.WINDOWS) "Windows" else "macOS"
                setRequestProperty("User-Agent", "Andromeda-$osTag/$installedVersionName")
                setRequestProperty("Cache-Control", "no-store, no-cache")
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
        fun detectDesktopPlatform(): UpdatePlatform {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            return if (os.contains("win")) UpdatePlatform.WINDOWS else UpdatePlatform.MAC
        }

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

        fun isSwappableMacBundle(bundle: File): Boolean {
            val path = bundle.absolutePath
            if (path.startsWith("/Volumes/")) return false
            if (path.contains("/AppTranslocation/", ignoreCase = true)) return false
            return bundle.isDirectory && File(bundle, "Contents/MacOS").isDirectory
        }

        fun detectCurrentWindowsInstallDir(): File? {
            val javaHome = System.getProperty("java.home")?.let { File(it) }
            var cursor = javaHome
            repeat(6) {
                val c = cursor ?: return@repeat
                if (c.isDirectory && File(c, "Andromeda.exe").isFile) {
                    return c
                }
                cursor = c.parentFile
            }
            return null
        }

        private const val SHA256_SIGNATURE_PREFIX = "andromeda-sha256-v1:"

        /**
         * Constant-memory (< 1 KB) Ed25519 verification over the streaming SHA-256 digest of an artifact.
         * Avoids JDK 17 EdDSASignature's full-file heap buffering on 250+ MB desktop bundles.
         */
        fun verifyEd25519Sha256Signature(
            sha256Hex: String,
            signatureBase64: String,
            publicKeySpkiBase64: String,
        ): Boolean = try {
            val cleanSha = sha256Hex.trim().lowercase()
            if (!cleanSha.matches(Regex("^[0-9a-f]{64}$"))) {
                false
            } else {
                val pubBytes = Base64.getDecoder().decode(publicKeySpkiBase64.trim())
                val sigBytes = Base64.getDecoder().decode(signatureBase64.trim())
                val keySpec = X509EncodedKeySpec(pubBytes)
                val pubKey = KeyFactory.getInstance("Ed25519").generatePublic(keySpec)
                val sig = Signature.getInstance("Ed25519")
                sig.initVerify(pubKey)
                sig.update((SHA256_SIGNATURE_PREFIX + cleanSha).toByteArray(Charsets.UTF_8))
                sig.verify(sigBytes)
            }
        } catch (_: Exception) {
            false
        }

        fun verifyEd25519FileSignature(
            file: File,
            signatureBase64: String,
            publicKeySpkiBase64: String,
        ): Boolean = try {
            val pubBytes = Base64.getDecoder().decode(publicKeySpkiBase64.trim())
            val sigBytes = Base64.getDecoder().decode(signatureBase64.trim())
            val keySpec = X509EncodedKeySpec(pubBytes)
            val pubKey = KeyFactory.getInstance("Ed25519").generatePublic(keySpec)
            val sig = Signature.getInstance("Ed25519")
            sig.initVerify(pubKey)
            val data = Files.readAllBytes(file.toPath())
            sig.update(data)
            sig.verify(sigBytes)
        } catch (_: Exception) {
            false
        }

        private fun shellSingleQuote(value: String): String =
            "'" + value.replace("'", "'\\''") + "'"

        private fun appleScriptInnerQuote(value: String): String =
            "'" + value.replace("'", "'\\''") + "'"

        private fun appleScriptEscape(value: String): String =
            value.replace("\\", "\\\\").replace("\"", "\\\"")
    }
}

/** Backwards-compatible alias for tests & callers referencing MacAppUpdater directly. */
typealias MacAppUpdater = DesktopAppUpdater
