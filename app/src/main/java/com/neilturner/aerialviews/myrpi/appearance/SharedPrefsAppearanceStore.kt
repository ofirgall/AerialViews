package com.neilturner.aerialviews.myrpi.appearance

import android.content.Context
import android.content.SharedPreferences

/**
 * The real store: the app's own preferences file, read and written directly (not through Kotpref,
 * whose cached values would go stale when the page or ADB writes a key). Upstream's timing keys
 * are strings, as upstream stores them.
 */
class SharedPrefsAppearanceStore(
    private val prefs: SharedPreferences,
) : AppearanceStore {
    constructor(context: Context) : this(context.getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE))

    override fun get(setting: AppearanceSettings.Stepped): String =
        prefs.getString(setting.key, null)?.takeIf { it in setting.values || setting == AppearanceSettings.CLOCK_FORMAT } ?: setting.default

    override fun set(
        setting: AppearanceSettings.Stepped,
        value: String,
    ) {
        require(value in setting.values) { "${setting.key}: $value isn't a choice" }
        prefs.edit().putString(setting.key, value).apply()
    }

    override fun get(setting: AppearanceSettings.Toggle): Boolean = prefs.getBoolean(setting.key, setting.default)

    override fun set(
        setting: AppearanceSettings.Toggle,
        value: Boolean,
    ) {
        prefs.edit().putBoolean(setting.key, value).apply()
    }
}
