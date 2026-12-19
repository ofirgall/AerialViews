package com.neilturner.aerialviews.myrpi.photos

import com.chibatching.kotpref.KotprefModel

/** Same SharedPreferences file as the video prefs. The ADB settings provider writes these keys directly. */
object PiPhotosPrefs : KotprefModel() {
    override val kotprefName = "${context.packageName}_preferences"

    var enabled by booleanPref(false, "pi_photos_enabled")

    /** The full address of `launcher.json`. */
    var url by stringPref("", "pi_photos_url")

    /** Feed source ids switched off. Empty = everything on, and a source the TV hasn't seen is on too. */
    val sourcesOff by stringSetPref("pi_photos_sources_off") { emptySet() }

    /** Photo subjects switched off on the Advanced filters page (lowercase, underscores). Empty = all on. */
    val subjectsOff by stringSetPref("pi_photos_subjects_off") { emptySet() }

    /** Panel scene names (see [PiPhotoScenes.ALL]). */
    val scene by stringSetPref("pi_photos_scene_type") { PiPhotoScenes.ALL.toSet() }
}
