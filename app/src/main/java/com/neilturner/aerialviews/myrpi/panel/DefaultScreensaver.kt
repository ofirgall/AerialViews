package com.neilturner.aerialviews.myrpi.panel

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings

/** What [DefaultScreensaver] needs from Android, so its steps can be tested with a fake. */
interface ScreensaverSystem {
    fun hasPermission(): Boolean

    fun dreamInstalled(): Boolean

    /** The `screensaver_components` setting (null when unset). */
    fun getComponents(): String?

    fun putComponents(value: String?)

    /** Starts the TV's sleep action, which starts the selected screensaver. */
    fun startSleep()

    /** The value to put back, kept across a process death between the switch and the restore. */
    fun pendingRestore(): Pending?

    fun setPendingRestore(pending: Pending?)

    /** Runs [action] on the main thread after [delayMs]. */
    fun later(
        delayMs: Long,
        action: () -> Unit,
    )

    data class Pending(
        val value: String?,
    )
}

/**
 * Starts Google's screensaver, a dream service no app can open directly: the screensaver setting is
 * pointed at it, the TV's sleep action starts it, and the setting is put back about 2 s later (the
 * running dream isn't affected). The value put back is the one read just before, also if starting fails.
 */
class DefaultScreensaver(
    private val system: ScreensaverSystem,
) {
    fun available(): Boolean = system.hasPermission() && system.dreamInstalled()

    /**
     * Returns false, changing nothing, when [available] is false or starting failed. With
     * [startItself] false only the setting is switched (and put back later): the caller makes
     * something in front start the screensaver, because Android blocks us from starting an activity
     * from the background (the embedded case, where the launcher does it).
     */
    fun open(startItself: Boolean = true): Boolean {
        if (!available()) return false
        restorePending() // a switch an earlier process didn't get to undo
        val before = system.getComponents()
        system.setPendingRestore(ScreensaverSystem.Pending(before))
        var started = false
        try {
            system.putComponents(BACKDROP)
            if (startItself) system.startSleep()
            started = true
        } catch (_: Exception) {
            // fall through to the restore
        } finally {
            if (started) {
                system.later(RESTORE_DELAY_MS) { restore(before) }
            } else {
                restore(before)
            }
        }
        return started
    }

    /** Puts back a value left over from a switch whose restore never ran. */
    fun restorePending() {
        val pending = system.pendingRestore() ?: return
        restore(pending.value)
    }

    private fun restore(value: String?) {
        try {
            system.putComponents(value)
        } catch (_: Exception) {
            return // keep the pending marker, so the next start tries again
        }
        system.setPendingRestore(null)
    }

    companion object {
        const val BACKDROP = "com.google.android.apps.tv.dreamx/.service.Backdrop"
        const val RESTORE_DELAY_MS = 2_000L
        internal const val SETTING = "screensaver_components"

        fun of(context: Context): DefaultScreensaver = DefaultScreensaver(AndroidScreensaverSystem(context.applicationContext))
    }
}

private class AndroidScreensaverSystem(
    private val context: Context,
) : ScreensaverSystem {
    private val prefs get() = context.getSharedPreferences("default_screensaver", Context.MODE_PRIVATE)

    override fun hasPermission() =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    override fun dreamInstalled(): Boolean =
        try {
            val component = ComponentName.unflattenFromString(DefaultScreensaver.BACKDROP)!!
            context.packageManager.getServiceInfo(component, 0)
            true
        } catch (_: Exception) {
            false
        }

    override fun getComponents(): String? = Settings.Secure.getString(context.contentResolver, DefaultScreensaver.SETTING)

    override fun putComponents(value: String?) {
        if (!Settings.Secure.putString(context.contentResolver, DefaultScreensaver.SETTING, value)) {
            throw IllegalStateException("screensaver_components not written")
        }
    }

    override fun startSleep() {
        context.startActivity(
            Intent("com.google.android.pano.action.SLEEP")
                .setPackage("com.android.tv.settings")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    override fun pendingRestore(): ScreensaverSystem.Pending? =
        if (prefs.contains(PENDING)) ScreensaverSystem.Pending(prefs.getString(PENDING, null)?.takeIf { it != NONE }) else null

    override fun setPendingRestore(pending: ScreensaverSystem.Pending?) {
        prefs.edit().apply { if (pending == null) remove(PENDING) else putString(PENDING, pending.value ?: NONE) }.apply()
    }

    override fun later(
        delayMs: Long,
        action: () -> Unit,
    ) {
        Handler(Looper.getMainLooper()).postDelayed(action, delayMs)
    }

    private companion object {
        const val PENDING = "pending_restore"
        const val NONE = "\u0000none"
    }
}
