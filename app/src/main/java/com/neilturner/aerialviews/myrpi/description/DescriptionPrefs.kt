package com.neilturner.aerialviews.myrpi.description

import android.content.SharedPreferences
import com.chibatching.kotpref.KotprefModel
import com.neilturner.aerialviews.myrpi.appearance.AppearanceMigration
import com.neilturner.aerialviews.myrpi.appearance.AppearanceMigrationStore
import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings

/**
 * Same SharedPreferences file as the video prefs. Touching this object runs the two one-time
 * migrations: the old single switch into three, and the three switches into sizes. The lines'
 * sizes live in [AppearanceSettings]; the booleans here only say whether a line is on (not Off).
 */
object DescriptionPrefs : KotprefModel() {
    override val kotprefName = "${context.packageName}_preferences"

    init {
        InfoSwitchMigration.run(SharedPrefsStore(preferences))
        AppearanceMigration.run(SharedPrefsMigrationStore(preferences))
    }

    /** Does nothing, but makes sure the migrations have run before the settings are read. */
    fun ensureMigrated() = Unit

    val titleEnabled: Boolean get() = isOn(InfoPart.TITLE)
    val textEnabled: Boolean get() = isOn(InfoPart.DESCRIPTION)
    val sourceEnabled: Boolean get() = isOn(InfoPart.SOURCE)

    fun isOn(part: InfoPart): Boolean = preferences.getString(sizeSetting(part).key, null) != "off"

    private fun sizeSetting(part: InfoPart) =
        when (part) {
            InfoPart.TITLE -> AppearanceSettings.TITLE_SIZE
            InfoPart.DESCRIPTION -> AppearanceSettings.TEXT_SIZE
            InfoPart.SOURCE -> AppearanceSettings.SOURCE_SIZE
        }

    private class SharedPrefsStore(
        private val prefs: SharedPreferences,
    ) : InfoSwitchStore {
        override fun getBoolean(key: String): Boolean? = if (prefs.contains(key)) prefs.getBoolean(key, true) else null

        override fun putBooleans(values: Map<String, Boolean>) {
            prefs.edit().apply { values.forEach { (k, v) -> putBoolean(k, v) } }.apply()
        }

        override fun remove(key: String) {
            prefs.edit().remove(key).apply()
        }
    }

    private class SharedPrefsMigrationStore(
        private val prefs: SharedPreferences,
    ) : AppearanceMigrationStore {
        override fun getBoolean(key: String): Boolean? = runCatching { prefs.getBoolean(key, true) }.getOrNull()

        override fun hasKey(key: String): Boolean = prefs.contains(key)

        override fun getString(key: String): String? = runCatching { prefs.getString(key, null) }.getOrNull()

        override fun apply(
            puts: Map<String, String>,
            removes: Set<String>,
        ) {
            prefs
                .edit()
                .apply {
                    puts.forEach { (k, v) -> putString(k, v) }
                    removes.forEach { remove(it) }
                }.commit()
        }
    }
}
