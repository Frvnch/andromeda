package dev.couchplay.shared.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Base64
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileNameExtensionFilter

actual val supportsLocalFilePicker: Boolean = true
actual val platformDeviceLabel: String = run {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    when {
        os.contains("mac") -> "Andromeda Mac"
        os.contains("win") -> "Andromeda Windows"
        else -> "Andromeda Desktop"
    }
}
actual val platformFeedbackKey: String = run {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    when {
        os.contains("mac") -> "macos"
        os.contains("win") -> "windows"
        else -> "macos"
    }
}

actual fun showNativeDesktopNotification(title: String, body: String) {
    val cleanTitle = title.trim().take(120)
    val cleanBody = body.trim().take(240)
    if (cleanTitle.isBlank() && cleanBody.isBlank()) return
    val os = System.getProperty("os.name").orEmpty().lowercase()
    Thread({
        runCatching {
            when {
                os.contains("mac") -> {
                    // Pass strings as argv parameters so arbitrary characters never break AppleScript syntax
                    ProcessBuilder(
                        "osascript",
                        "-e",
                        "on run argv",
                        "-e",
                        "display notification (item 2 of argv) with title (item 1 of argv)",
                        "-e",
                        "end run",
                        cleanTitle,
                        cleanBody,
                    ).redirectErrorStream(true).start()
                }
                os.contains("win") -> {
                    val psScript = """
                        try {
                          [Windows.UI.Notifications.ToastNotificationManager, Windows.UI.Notifications, ContentType = WindowsRuntime] > ${'$'}null
                          [Windows.Data.Xml.Dom.XmlDocument, Windows.Data.Xml.Dom.XmlDocument, ContentType = WindowsRuntime] > ${'$'}null
                          ${'$'}t = [System.Security.SecurityElement]::Escape(${'$'}env:ANDROMEDA_NOTIF_TITLE)
                          ${'$'}b = [System.Security.SecurityElement]::Escape(${'$'}env:ANDROMEDA_NOTIF_BODY)
                          ${'$'}xml = New-Object Windows.Data.Xml.Dom.XmlDocument
                          ${'$'}xml.LoadXml("<toast><visual><binding template='ToastGeneric'><text>${'$'}t</text><text>${'$'}b</text></binding></visual></toast>")
                          ${'$'}toast = New-Object Windows.UI.Notifications.ToastNotification ${'$'}xml
                          [Windows.UI.Notifications.ToastNotificationManager]::CreateToastNotifier("Andromeda").Show(${'$'}toast)
                        } catch {
                          Add-Type -AssemblyName System.Windows.Forms
                          ${'$'}ni = New-Object System.Windows.Forms.NotifyIcon
                          ${'$'}ni.Icon = [System.Drawing.SystemIcons]::Information
                          ${'$'}ni.Visible = ${'$'}true
                          ${'$'}ni.ShowBalloonTip(6000, ${'$'}env:ANDROMEDA_NOTIF_TITLE, ${'$'}env:ANDROMEDA_NOTIF_BODY, [System.Windows.Forms.ToolTipIcon]::Info)
                          Start-Sleep -Milliseconds 6500
                          ${'$'}ni.Dispose()
                        }
                    """.trimIndent()
                    val pb = ProcessBuilder(
                        "powershell.exe",
                        "-NoProfile",
                        "-NonInteractive",
                        "-WindowStyle",
                        "Hidden",
                        "-Command",
                        psScript,
                    ).redirectErrorStream(true)
                    pb.environment()["ANDROMEDA_NOTIF_TITLE"] = cleanTitle
                    pb.environment()["ANDROMEDA_NOTIF_BODY"] = cleanBody
                    pb.start()
                }
            }
        }
    }, "andromeda-desktop-notif").apply {
        isDaemon = true
        start()
    }
}

actual suspend fun pickLocalProfileImage(profileId: String): String? = withContext(Dispatchers.IO) {
    val isMac = System.getProperty("os.name").lowercase().contains("mac")
    val picked: File? = if (isMac) {
        runCatching {
            val proc = ProcessBuilder(
                "osascript",
                "-e",
                """POSIX path of (choose file with prompt "Choose Profile Picture" of type {"public.image"})""",
            ).redirectErrorStream(false).start()
            val out = proc.inputStream.bufferedReader().readText().trim()
            if (proc.waitFor() == 0 && out.isNotEmpty()) File(out) else null
        }.getOrNull()
    } else {
        var chosen: File? = null
        runCatching {
            SwingUtilities.invokeAndWait {
                val chooser = JFileChooser().apply {
                    dialogTitle = "Choose Profile Picture"
                    fileFilter = FileNameExtensionFilter("Image files", "png", "jpg", "jpeg", "webp", "gif")
                    isAcceptAllFileFilterUsed = false
                }
                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                    chosen = chooser.selectedFile
                }
            }
        }
        chosen
    }

    val src = picked?.takeIf { it.exists() && it.isFile } ?: return@withContext null
    val avatarsDir = DesktopSecureStore.defaultDataDir().resolve("avatars").apply { mkdirs() }
    val safeId = profileId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
    // Remove older cached avatar copies for this profile
    avatarsDir.listFiles()?.forEach { existing ->
        if (existing.name.startsWith("${safeId}_")) existing.delete()
    }

    val stamp = currentTimeMillis()
    if (isMac) {
        val pngDest = avatarsDir.resolve("${safeId}_$stamp.png")
        val converted = runCatching {
            val p = ProcessBuilder(
                "sips", "-s", "format", "png", "-Z", "512",
                src.absolutePath, "--out", pngDest.absolutePath,
            ).redirectErrorStream(true).start()
            p.waitFor() == 0 && pngDest.exists() && pngDest.length() > 0L
        }.getOrDefault(false)
        if (converted) return@withContext pngDest.toURI().toString()
        pngDest.delete()
    }

    val ext = src.extension.lowercase().takeIf { it in setOf("png", "jpg", "jpeg", "webp", "gif") } ?: "png"
    val rawDest = avatarsDir.resolve("${safeId}_$stamp.$ext")
    runCatching {
        src.copyTo(rawDest, overwrite = true)
        rawDest.toURI().toString()
    }.getOrNull()
}

class DesktopFileStore(private val file: File) : TextFileStore {
    override fun readText(): String? = if (file.exists()) file.readText() else null

    override fun writeText(content: String) {
        val parent = file.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(file)) {
            file.writeText(content)
            tmp.delete()
        }
    }
}

/**
 * Desktop secret storage: uses macOS Keychain via `security` when running on macOS,
 * with a clean base64 file fallback under ~/.couchplay/ for Windows/Linux.
 */
class DesktopSecureStore(
    private val fallbackFile: File = defaultDataDir().resolve("secrets.json"),
) : KeyValueSecretStore {
    private val isMac = System.getProperty("os.name").lowercase().contains("mac")
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    private val lock = Any()

    override fun putSecret(key: String, value: String) {
        val clean = value.trim()
        if (clean.isEmpty()) {
            removeSecret(key)
            return
        }
        if (isMac && putKeychain(key, clean)) return
        synchronized(lock) {
            val map = loadFallbackMap().toMutableMap()
            map[key] = Base64.getEncoder().encodeToString(clean.toByteArray(Charsets.UTF_8))
            saveFallbackMap(map)
        }
    }

    override fun getSecret(key: String): String {
        if (isMac) {
            getKeychain(key)?.let { return it }
        }
        synchronized(lock) {
            val enc = loadFallbackMap()[key] ?: return ""
            return runCatching { String(Base64.getDecoder().decode(enc), Charsets.UTF_8) }.getOrDefault("")
        }
    }

    override fun removeSecret(key: String) {
        if (isMac) deleteKeychain(key)
        synchronized(lock) {
            val map = loadFallbackMap().toMutableMap()
            if (map.remove(key) != null) saveFallbackMap(map)
        }
    }

    private fun putKeychain(key: String, value: String): Boolean = runCatching {
        val p = ProcessBuilder(
            "security", "add-generic-password", "-U",
            "-s", KEYCHAIN_SERVICE, "-a", key, "-w", value,
        ).redirectErrorStream(true).start()
        p.waitFor() == 0
    }.getOrDefault(false)

    private fun getKeychain(key: String): String? = runCatching {
        val p = ProcessBuilder(
            "security", "find-generic-password",
            "-s", KEYCHAIN_SERVICE, "-a", key, "-w",
        ).redirectErrorStream(false).start()
        val out = p.inputStream.bufferedReader().readText().trim()
        if (p.waitFor() == 0 && out.isNotEmpty()) out else null
    }.getOrNull()

    private fun deleteKeychain(key: String) {
        runCatching {
            ProcessBuilder(
                "security", "delete-generic-password",
                "-s", KEYCHAIN_SERVICE, "-a", key,
            ).redirectErrorStream(true).start().waitFor()
        }
    }

    private fun loadFallbackMap(): Map<String, String> = runCatching {
        if (!fallbackFile.exists()) return emptyMap()
        json.decodeFromString<Map<String, String>>(fallbackFile.readText())
    }.getOrDefault(emptyMap())

    private fun saveFallbackMap(map: Map<String, String>) {
        fallbackFile.parentFile?.mkdirs()
        fallbackFile.writeText(json.encodeToString(map))
    }

    companion object {
        private const val KEYCHAIN_SERVICE = "dev.couchplay.secrets"

        fun defaultDataDir(): File = File(System.getProperty("user.home"), ".couchplay")
    }
}
