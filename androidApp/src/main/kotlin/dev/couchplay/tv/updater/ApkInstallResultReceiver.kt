package dev.couchplay.tv.updater

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import java.util.concurrent.atomic.AtomicReference

/**
 * Receives Android's [PackageInstaller] session commit result and dispatches the system
 * upgrade confirmation prompt directly through the foreground Activity (avoiding Android 12+
 * background BroadcastReceiver activity-start blocks), with automatic FileProvider fallback.
 */
class ApkInstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val rawMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        Log.i(TAG, "PackageInstaller status=$status msg=$rawMsg")

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    val launchedViaActivity = activityLauncherRef.get()?.invoke(confirmIntent) == true
                    if (!launchedViaActivity) {
                        confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        val directOk = runCatching {
                            context.startActivity(confirmIntent)
                            true
                        }.getOrDefault(false)
                        if (!directOk) {
                            val fallbackOk = fallbackInstallerRef.get()?.invoke() == true
                            if (!fallbackOk) {
                                callbackRef.get()?.invoke(
                                    false,
                                    "Could not open Android TV installer prompt. Please retry or install from Settings.",
                                )
                            }
                        }
                    }
                } else {
                    val fallbackOk = fallbackInstallerRef.get()?.invoke() == true
                    if (!fallbackOk) {
                        callbackRef.get()?.invoke(false, "System installer confirmation was missing.")
                    }
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                callbackRef.get()?.invoke(true, null)
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                callbackRef.get()?.invoke(false, "Installation was cancelled.")
            }

            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                callbackRef.get()?.invoke(
                    false,
                    "Signature mismatch with currently installed build. Ensure all APKs use the same release keystore.",
                )
            }

            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                callbackRef.get()?.invoke(
                    false,
                    "This APK is not compatible with this Android TV device.",
                )
            }

            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                callbackRef.get()?.invoke(false, "Not enough free storage space on Android TV to install update.")
            }

            else -> {
                val msg = rawMsg.ifBlank { "Android TV PackageInstaller failed (code $status)." }
                callbackRef.get()?.invoke(false, msg)
            }
        }
    }

    companion object {
        private const val TAG = "AndromedaUpdater"
        const val ACTION_INSTALL_RESULT = "dev.andromeda.tv.action.APK_INSTALL_RESULT"
        private val callbackRef = AtomicReference<((Boolean, String?) -> Unit)?>(null)
        private val activityLauncherRef = AtomicReference<((Intent) -> Boolean)?>(null)
        private val fallbackInstallerRef = AtomicReference<(() -> Boolean)?>(null)

        fun setCallback(callback: ((Boolean, String?) -> Unit)?) {
            callbackRef.set(callback)
        }

        fun setActivityLauncher(launcher: ((Intent) -> Boolean)?) {
            activityLauncherRef.set(launcher)
        }

        fun setFallbackInstaller(fallback: (() -> Boolean)?) {
            fallbackInstallerRef.set(fallback)
        }
    }
}
