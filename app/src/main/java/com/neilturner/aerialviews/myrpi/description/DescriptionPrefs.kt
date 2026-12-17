package com.neilturner.aerialviews.myrpi.description

import com.chibatching.kotpref.KotprefModel

/** Same SharedPreferences file as the video prefs. The ADB settings allow-list uses this key name. */
object DescriptionPrefs : KotprefModel() {
    override val kotprefName = "${context.packageName}_preferences"

    var enabled by booleanPref(true, "description_view_enabled")
}
