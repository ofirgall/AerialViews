package com.neilturner.aerialviews.myrpi.description

import android.content.SharedPreferences
import com.chibatching.kotpref.KotprefModel

/** Same SharedPreferences file as the video prefs. The ADB settings allow-list uses these key names. */
object DescriptionPrefs : KotprefModel() {
    override val kotprefName = "${context.packageName}_preferences"

    var titleEnabled by booleanPref(true, InfoSwitchMigration.TITLE_KEY)
    var textEnabled by booleanPref(true, InfoSwitchMigration.TEXT_KEY)
    var sourceEnabled by booleanPref(true, InfoSwitchMigration.SOURCE_KEY)

    init {
        InfoSwitchMigration.run(SharedPrefsStore(preferences))
    }

    fun isOn(part: InfoPart): Boolean =
        when (part) {
            InfoPart.TITLE -> titleEnabled
            InfoPart.DESCRIPTION -> textEnabled
            InfoPart.SOURCE -> sourceEnabled
        }

    fun set(
        part: InfoPart,
        on: Boolean,
    ) {
        when (part) {
            InfoPart.TITLE -> titleEnabled = on
            InfoPart.DESCRIPTION -> textEnabled = on
            InfoPart.SOURCE -> sourceEnabled = on
        }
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
}
