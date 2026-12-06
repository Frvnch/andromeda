package dev.couchplay.tv.updater

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import dev.andromeda.tv.BuildConfig
import dev.couchplay.shared.data.update.PlatformAppUpdater
import dev.couchplay.shared.data.update.PlatformReleaseArtifact
import dev.couchplay.shared.data.update.ReleaseManifest
import dev.couchplay.shared.data.update.UpdateInstallOutcome
import dev.couchplay.shared.data.update.UpdateInstallPhase
import dev.couchplay.shared.data.update.UpdatePlatform
import dev.couchplay.shared.data.update.UpdateProgressEvent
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

/**
 * Android TV / Chromecast in-app updater:
 * 1. Downloads the signed release APK with live byte progress.
 * 2. Verifies SHA-256 integrity against `latest.json`.
 * 3. Guides the user once to Android TV's "Install unknown apps" permission screen if needed.
 * 4. Hands the verified APK straight to Android's [PackageInstaller] API for in-place upgrade
 *    without wiping Andromeda profiles, credentials, or settings.
 */
class AndroidAppUpdater(
    private val context: Context,
    override val manifestUrlOverride: String? = null,
) : PlatformAppUpdater {

    override val platform: UpdatePlatform = UpdatePlatform.ANDROID_TV
    override val installedVersionName: String = BuildConfig.VERSION_NAME
    override val installedVersionCode: Int = BuildConfig.VERSION_CODE

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var verifiedPendingApk: File? = null

    override fun canInstallPackagesDirectly(): Boolean =
        context.packageManager.canRequestPackageInstalls()

    override fun openUnknownSourcesPermissionSettings(): Boolean {
        return runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    override suspend fun downloadAndInstall(
        manifest: ReleaseManifest,
        artifact: PlatformReleaseArtifact,
        onProgress: (UpdateProgressEvent) -> Unit,
    ): UpdateInstallOutcome = withContext(Dispatchers.IO) {
        val url = artifact.downloadUrl.trim()
        if (url.isBlank()) {
            return@withContext UpdateInstallOutcome.Error("Missing Android TV APK download URL in release manifest.")
        }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean stale APKs from older attempts
        updatesDir.listFiles()?.forEach { f ->
            if (f.name.endsWith(".apk") || f.name.endsWith(".part")) f.delete()
        }
        val partFile = File(updatesDir, "andromeda-v${manifest.versionCode}.apk.part")
        val finalApk = File(updatesDir, "andromeda-v${manifest.versionCode}.apk")

        try {
            val request = Request.Builder().url(url).get().build()
            val response = httpClient.newCall(request).execute()
            response.use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext UpdateInstallOutcome.Error("Download failed (HTTP ${resp.code}).")
                }
                val body = resp.body
                    ?: return@withContext UpdateInstallOutcome.Error("Empty response from update server.")
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: artifact.sizeBytes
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
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 120L || (totalBytes > 0L && downloaded >= totalBytes)) {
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
                val expectedSha = artifact.sha256.trim().lowercase()
                if (expectedSha.isNotEmpty() && actualSha != expectedSha) {
                    partFile.delete()
                    return@withContext UpdateInstallOutcome.Error(
                        "Checksum verification failed (SHA-256 mismatch). Download discarded for safety.",
                    )
                }

                if (finalApk.exists()) finalApk.delete()
                if (!partFile.renameTo(finalApk)) {
                    partFile.copyTo(finalApk, overwrite = true)
                    partFile.delete()
                }
                verifiedPendingApk = finalApk
            }
        } catch (t: Throwable) {
            partFile.delete()
            if (t is kotlinx.coroutines.CancellationException) throw t
            return@withContext UpdateInstallOutcome.Error(
                t.message?.takeIf { it.isNotBlank() } ?: "Unable to download Android TV update.",
            )
        }

        if (!canInstallPackagesDirectly()) {
            return@withContext UpdateInstallOutcome.NeedsInstallPermission
        }

        commitApkToPackageInstaller(finalApk, onProgress)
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
        commitApkToPackageInstaller(apk, onProgress)
    }

    private fun commitApkToPackageInstaller(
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

        var session: PackageInstaller.Session? = null
        return try {
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(apkFile.length())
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
}
