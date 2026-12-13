package dev.couchplay.shared.platform

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

actual val supportsLocalFilePicker: Boolean = false
actual val platformDeviceLabel: String = "Andromeda Google TV"
actual val platformFeedbackKey: String = "android-tv"

actual suspend fun pickLocalProfileImage(profileId: String): String? = null

actual fun showNativeDesktopNotification(title: String, body: String) {
    // Android TV uses the non-blocking in-app floating notification banner instead of desktop OS alerts.
}

class AndroidFileStore(private val file: File) : TextFileStore {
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

class AndroidSecureStore(context: Context) : KeyValueSecretStore {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    override fun putSecret(key: String, value: String) {
        synchronized(lock) {
            val clean = value.trim()
            if (clean.isEmpty()) {
                prefs.edit().remove(key).apply()
            } else {
                prefs.edit().putString(key, encrypt(clean)).apply()
            }
        }
    }

    override fun getSecret(key: String): String {
        synchronized(lock) {
            return decrypt(prefs.getString(key, "") ?: "").trim()
        }
    }

    override fun removeSecret(key: String) {
        synchronized(lock) {
            prefs.edit().remove(key).apply()
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        if (ks.containsAlias(KEY_ALIAS)) {
            val entry = ks.getEntry(KEY_ALIAS, null)
            if (entry is KeyStore.SecretKeyEntry) return entry.secretKey
        }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        kg.init(spec)
        return kg.generateKey()
    }

    private fun encrypt(plain: String): String = try {
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val enc = cipher.doFinal(plain.toByteArray(StandardCharsets.UTF_8))
        "v1:" + Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(enc, Base64.NO_WRAP)
    } catch (_: Throwable) {
        "raw:" + Base64.encodeToString(plain.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
    }

    private fun decrypt(stored: String): String {
        if (stored.isEmpty()) return ""
        return try {
            when {
                stored.startsWith("v1:") -> {
                    val parts = stored.split(":", limit = 3)
                    if (parts.size != 3) return ""
                    val iv = Base64.decode(parts[1], Base64.NO_WRAP)
                    val enc = Base64.decode(parts[2], Base64.NO_WRAP)
                    val key = getOrCreateKey()
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                    String(cipher.doFinal(enc), StandardCharsets.UTF_8)
                }
                stored.startsWith("raw:") -> {
                    String(Base64.decode(stored.substring(4), Base64.NO_WRAP), StandardCharsets.UTF_8)
                }
                else -> stored
            }
        } catch (_: Throwable) {
            ""
        }
    }

    companion object {
        private const val KEY_ALIAS = "couchplay_aes_v1"
        private const val PREFS_NAME = "couchplay_secure_prefs"
    }
}
