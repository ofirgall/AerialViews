package com.neilturner.aerialviews.myrpi.settings

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException

/**
 * Settings over ADB, without anything opening on the TV. The manifest restricts it to holders of
 * android.permission.DUMP, which the shell has and ordinary apps don't. With AUTH = <applicationId>.settings:
 *   adb shell content read  --uri content://AUTH                         print the listed settings
 *   adb shell 'content write --uri content://AUTH' < file                stage a file (nothing changes yet)
 *   adb shell content call  --uri content://AUTH --method check          validate the staged file
 *   adb shell content call  --uri content://AUTH --method load           validate and save it, all or nothing
 */
class SettingsProvider : ContentProvider() {
    private fun staged(): File = File(requireContext().cacheDir, "adb_settings.avsettings")

    private fun service(): SettingsService = SettingsService(SharedPreferencesStore(requireContext()))

    override fun openFile(
        uri: Uri,
        mode: String,
    ): ParcelFileDescriptor {
        // The manifest's permission covers this entry point.
        if (mode.contains("w")) {
            return ParcelFileDescriptor.open(staged(), ParcelFileDescriptor.parseMode("wt"))
        }
        val bytes = service().read().toByteArray(Charsets.UTF_8)
        return openPipeHelper(uri, "text/plain", null, bytes) { output, _, _, _, data ->
            try {
                FileOutputStream(output.fileDescriptor).use { it.write(data) }
            } catch (_: IOException) {
                // The reader went away.
            }
        }
    }

    override fun call(
        method: String,
        arg: String?,
        extras: Bundle?,
    ): Bundle {
        // call() isn't covered by the manifest's permission, unlike the other entry points.
        requireContext().enforceCallingPermission(android.Manifest.permission.DUMP, null)
        val result = Bundle()
        if (method != "check" && method != "load") {
            result.putString("error", "unknown method $method")
            return result
        }
        val file = staged()
        try {
            if (!file.isFile) throw FileNotFoundException("nothing staged: run 'content write' first")
            if (file.length() > MAX_BYTES) throw IOException("file is too big")
            val text = file.readText(Charsets.UTF_8)
            val outcome = if (method == "check") service().check(text) else service().write(text)
            // New settings may change what the playlist holds, so the home screen builds it again
            if (method != "check") {
                com.neilturner.aerialviews.myrpi.embed.LastPlayback
                    .forget()
            }
            when (outcome) {
                is WriteResult.Saved -> result.putInt(if (method == "check") "valid" else "saved", outcome.count)
                is WriteResult.Rejected -> result.putString("error", outcome.errors.joinToString("; "))
            }
        } catch (e: IOException) {
            result.putString("error", e.message ?: e.toString())
        } finally {
            if (method == "load") file.delete()
        }
        return result
    }

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = "text/plain"

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = null

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<String>?,
    ): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String>?,
    ): Int = 0

    private companion object {
        const val MAX_BYTES = 64 * 1024L
    }
}

/** The preferences file Kotpref and the import/export use. Edits are applied in one commit(). */
class SharedPreferencesStore(
    context: Context,
) : SettingsStore {
    private val prefs = context.getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE)

    override fun read(): Map<String, Any> {
        val all = prefs.all
        return SettingsAllowList.byKey.keys
            .mapNotNull { key -> all[key]?.let { key to it } }
            .toMap()
    }

    @Suppress("UNCHECKED_CAST")
    override fun commit(values: Map<String, Any>): Boolean {
        val editor = prefs.edit()
        for ((key, value) in values) {
            when (value) {
                is Boolean -> editor.putBoolean(key, value)
                is String -> editor.putString(key, value)
                is Set<*> -> editor.putStringSet(key, value as Set<String>)
            }
        }
        return editor.commit()
    }
}
