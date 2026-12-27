package dev.couchplay.tv.updater

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import dev.andromeda.tv.BuildConfig
import dev.couchplay.shared.data.update.PlatformAppUpdater
import dev.couchplay.shared.data.update.PlatformReleaseArtifact
import dev.couchplay.shared.data.update.ReleaseManifest
import dev.couchplay.shared.data.update.UpdateDelta
import dev.couchplay.shared.data.update.UpdateInstallOutcome
import dev.couchplay.shared.data.update.UpdateInstallPhase
import dev.couchplay.shared.data.update.UpdatePlatform
import dev.couchplay.shared.data.update.UpdateProgressEvent
import dev.couchplay.shared.platform.ResilientDohDns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Native Android TV / Chromecast in-app updater (zero WebView CORS issues):
 * 1. Downloads the signed release APK natively via OkHttp (cleanly following GitHub ->
 *    objects.githubusercontent.com redirects) while streaming real byte/percentage progress.
 * 2. Verifies SHA-256 integrity against `latest.json`.
 * 3. Checks `canRequestPackageInstalls()` and guides the user once to Android TV's
 *    "Install unknown apps" toggle if disabled (auto-resuming on Activity return).
 * 4. Installs in-place via Android's [PackageInstaller] API (with foreground Activity confirmation
 *    dispatch AND automatic [FileProvider] `ACTION_VIEW` fallback) without wiping user profiles or settings.
 */
class AndroidAppUpdater(
    private val context: Context,
    override val manifestUrlOverride: String? = null,
) : PlatformAppUpdater {

    override val platform: UpdatePlatform = UpdatePlatform.ANDROID_TV
    override val installedVersionName: String = BuildConfig.VERSION_NAME
    override val installedVersionCode: Int = BuildConfig.VERSION_CODE

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .dns(ResilientDohDns)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Volatile
    private var verifiedPendingApk: File? = null

    @Volatile
    private var foregroundActivityLauncher: ((Intent) -> Boolean)? = null

    fun setActivityLauncher(launcher: ((Intent) -> Boolean)?) {
        foregroundActivityLauncher = launcher
    }

    override fun canInstallPackagesDirectly(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    override fun hasPendingDownloadedPackage(): Boolean =
        verifiedPendingApk?.isFile == true

    override fun openUnknownSourcesPermissionSettings(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val directIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            )
            val launchedFromActivity = runCatching {
                foregroundActivityLauncher?.invoke(directIntent) == true
            }.getOrDefault(false)
            if (launchedFromActivity) return true

            val openedUnknownSources = runCatching {
                directIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(directIntent)
                true
            }.getOrDefault(false)
            if (openedUnknownSources) return true
        }

        // Fallback for TV OEM builds without direct unknown-sources deep link
        val fallbackIntent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        )
        if (runCatching { foregroundActivityLauncher?.invoke(fallbackIntent) == true }.getOrDefault(false)) {
            return true
        }
        return runCatching {
            fallbackIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(fallbackIntent)
            true
        }.getOrDefault(false)
    }

    override suspend fun downloadAndInstall(
        manifest: ReleaseManifest,
        artifact: PlatformReleaseArtifact,
        onProgress: (UpdateProgressEvent) -> Unit,
    ): UpdateInstallOutcome = withContext(Dispatchers.IO) {
        val url = artifact.primaryDownloadUrl()
        if (url.isBlank()) {
            return@withContext UpdateInstallOutcome.Error("Missing Android TV APK download URL in release manifest.")
        }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean stale APKs from older attempts
        updatesDir.listFiles()?.forEach { f ->
            if (f.name.endsWith(".apk") || f.name.endsWith(".part")) f.delete()
        }
        val targetCode = manifest.effectiveVersionCode(UpdatePlatform.ANDROID_TV).takeIf { it > 0 } ?: manifest.versionCode
        val finalApk = File(updatesDir, "Andromeda-TV-v$targetCode.apk")
        val base = File(context.applicationInfo.sourceDir)
        val delta = artifact.deltaFrom(installedVersionCode)
        val reconstructed = if (delta != null && UpdateDelta.hasMatchingBase(base, delta)) {
            val patch = File(updatesDir, "Andromeda-TV-v$targetCode.delta")
            try {
                val error = downloadVerifiedFile(delta.url, patch, delta.sizeBytes, delta.sha256, onProgress, strictSize = true)
                error == null && UpdateDelta.reconstruct(base, patch, finalApk, artifact, delta)
            } finally {
                patch.delete()
            }
        } else {
            false
        }
        if (!reconstructed) {
            val error = downloadVerifiedFile(url, finalApk, artifact.sizeBytes, artifact.sha256, onProgress)
            if (error != null) return@withContext error
        }
        verifiedPendingApk = finalApk

        if (!canInstallPackagesDirectly()) {
            return@withContext UpdateInstallOutcome.NeedsInstallPermission
        }
        installVerifiedApk(finalApk, onProgress)
    }

    private suspend fun downloadVerifiedFile(
        url: String,
        destination: File,
        sizeBytes: Long,
        sha256: String,
        onProgress: (UpdateProgressEvent) -> Unit,
        strictSize: Boolean = false,
    ): UpdateInstallOutcome.Error? {
        val partFile = File(destination.parentFile, "${destination.name}.part")
        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Andromeda-AndroidTV/$installedVersionName")
                .header("Cache-Control", "no-store, no-cache")
                .get()
                .build()
            val response = httpClient.newCall(request).execute()
            response.use { resp ->
                if (!resp.isSuccessful) {
                    return UpdateInstallOutcome.Error("APK download failed (HTTP ${resp.code}).")
                }
                val body = resp.body
                    ?: return UpdateInstallOutcome.Error("Empty response from update server.")
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: sizeBytes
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

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            if (strictSize && downloaded + read > sizeBytes) error("Delta download exceeds its advertised size")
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

                if (strictSize && downloaded != sizeBytes) error("Incomplete delta download")
                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                val expectedSha = sha256.trim().lowercase()
                if (expectedSha.isNotEmpty() && actualSha != expectedSha) {
                    partFile.delete()
                    return UpdateInstallOutcome.Error(
                        "Checksum verification failed (SHA-256 mismatch). Download discarded for safety.",
                    )
                }

                if (destination.exists()) destination.delete()
                if (!partFile.renameTo(destination)) {
                    partFile.copyTo(destination, overwrite = true)
                    partFile.delete()
                }
            }
            return null
        } catch (ce: CancellationException) {
            partFile.delete()
            throw ce
        } catch (t: Throwable) {
            partFile.delete()
            return UpdateInstallOutcome.Error(
                t.message?.takeIf { it.isNotBlank() } ?: "Unable to download Android TV update.",
            )
        }
    }

    override suspend fun resumeInstallAfterPermission(
        onProgress: (UpdateProgressEvent) -> Unit,
    ): UpdateInstallOutcome = withContext(Dispatchers.IO) {
        val apk = verifiedPendingApk
        if (apk == null || !apk.isFile) {
            return@withContext UpdateInstallOutcome.Error("Downloaded update file is missing. Please retry.")
        }
        if (!canInstallPackagesDirectly()) {
            return@withContext UpdateInstallOutcome.NeedsInstallPermission
        }
        installVerifiedApk(apk, onProgress)
    }

    /**
     * Launches the verified pending APK directly via Android's FileProvider + ACTION_VIEW
     * as a rock-solid fallback if PackageInstaller confirmation cannot be opened on an OEM TV build.
     */
    fun launchPendingViaFileProvider(hostActivity: Activity? = null): Boolean {
        val apk = verifiedPendingApk?.takeIf { it.isFile } ?: return false
        return launchViaFileProvider(apk, hostActivity)
    }

    private fun installVerifiedApk(
        apkFile: File,
        onProgress: (UpdateProgressEvent) -> Unit,
    ): UpdateInstallOutcome {
        onProgress(
            UpdateProgressEvent(
                phase = UpdateInstallPhase.INSTALLING,
                bytesDownloaded = apkFile.length(),
                totalBytes = apkFile.length(),
            ),
        )

        val sessionOutcome = commitApkToPackageInstaller(apkFile)
        if (sessionOutcome is UpdateInstallOutcome.InstalledOrLaunched) {
            return sessionOutcome
        }

        Log.w(TAG, "PackageInstaller commit failed, attempting FileProvider ACTION_VIEW fallback")
        if (launchViaFileProvider(apkFile, null)) {
            return UpdateInstallOutcome.InstalledOrLaunched(
                guidedMessage = "Confirm the Android TV installer prompt to finish updating Andromeda without losing your settings.",
            )
        }

        return sessionOutcome
    }

    private fun commitApkToPackageInstaller(apkFile: File): UpdateInstallOutcome {
        var session: PackageInstaller.Session? = null
        return try {
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(apkFile.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }
            val sessionId = installer.createSession(params)
            session = installer.openSession(sessionId)

            session.openWrite("andromeda_update.apk", 0L, apkFile.length()).use { out ->
                FileInputStream(apkFile).use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                    session.fsync(out)
                }
            }

            val resultIntent = Intent(context, ApkInstallResultReceiver::class.java).apply {
                action = ApkInstallResultReceiver.ACTION_INSTALL_RESULT
                `package` = context.packageName
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(context, sessionId, resultIntent, flags)
            session.commit(pendingIntent.intentSender)
            session.close()
            session = null

            UpdateInstallOutcome.InstalledOrLaunched(
                guidedMessage = "Confirm the Android TV system prompt to finish updating Andromeda without losing your settings.",
            )
        } catch (t: Throwable) {
            runCatching { session?.abandon() }
            UpdateInstallOutcome.Error(t.message ?: "Failed to launch Android TV PackageInstaller.")
        }
    }

    private fun launchViaFileProvider(apkFile: File, hostActivity: Activity?): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (hostActivity == null) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        if (hostActivity != null && !hostActivity.isFinishing && !hostActivity.isDestroyed) {
            hostActivity.startActivity(installIntent)
        } else {
            context.startActivity(installIntent)
        }
        true
    }.onFailure { err ->
        Log.e(TAG, "FileProvider install intent failed: ${err.message}", err)
    }.getOrDefault(false)

    companion object {
        private const val TAG = "AndromedaUpdater"
    }
}
