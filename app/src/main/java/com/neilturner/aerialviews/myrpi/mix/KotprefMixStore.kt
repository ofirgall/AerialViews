package com.neilturner.aerialviews.myrpi.mix

import com.chibatching.kotpref.KotprefModel
import com.neilturner.aerialviews.models.prefs.AmazonVideoPrefs
import com.neilturner.aerialviews.models.prefs.AppleVideoPrefs
import com.neilturner.aerialviews.models.prefs.Comm1VideoPrefs
import com.neilturner.aerialviews.models.prefs.Comm2VideoPrefs
import com.neilturner.aerialviews.myrpi.photos.PiPhotosPrefs

/** The panel's own choice of scenes. Same SharedPreferences file as the rest. */
object PanelPrefs : KotprefModel() {
    override val kotprefName = "${context.packageName}_preferences"

    /** Panel scene names, lowercase. */
    val scenes by stringSetPref("panel_scenes") { MixScenes.defaultScenes.map(MixScenes::name).toSet() }
}

/**
 * Writes through upstream's own Kotpref models, not straight to SharedPreferences: Kotpref keeps
 * string sets in memory, and the playlist is rebuilt from those models in this same process.
 */
object KotprefMixStore : MixStore {
    override fun getBool(
        key: String,
        default: Boolean,
    ): Boolean =
        when (key) {
            MixScenes.PI_ENABLED_KEY -> PiPhotosPrefs.enabled
            VideoSource.APPLE.enabledKey -> AppleVideoPrefs.enabled
            VideoSource.AMAZON.enabledKey -> AmazonVideoPrefs.enabled
            VideoSource.COMM1.enabledKey -> Comm1VideoPrefs.enabled
            VideoSource.COMM2.enabledKey -> Comm2VideoPrefs.enabled
            else -> default
        }

    override fun setBool(
        key: String,
        value: Boolean,
    ) {
        when (key) {
            MixScenes.PI_ENABLED_KEY -> PiPhotosPrefs.enabled = value
            VideoSource.APPLE.enabledKey -> AppleVideoPrefs.enabled = value
            VideoSource.AMAZON.enabledKey -> AmazonVideoPrefs.enabled = value
            VideoSource.COMM1.enabledKey -> Comm1VideoPrefs.enabled = value
            VideoSource.COMM2.enabledKey -> Comm2VideoPrefs.enabled = value
        }
    }

    private fun set(key: String): MutableSet<String>? =
        when (key) {
            MixScenes.PANEL_SCENES_KEY -> PanelPrefs.scenes
            MixScenes.PI_SCENES_KEY -> PiPhotosPrefs.scene
            MixScenes.PI_SOURCES_OFF_KEY -> PiPhotosPrefs.sourcesOff
            MixScenes.PI_SUBJECTS_OFF_KEY -> PiPhotosPrefs.subjectsOff
            VideoSource.APPLE.sceneKey -> AppleVideoPrefs.scene
            VideoSource.AMAZON.sceneKey -> AmazonVideoPrefs.scene
            VideoSource.COMM1.sceneKey -> Comm1VideoPrefs.scene
            VideoSource.COMM2.sceneKey -> Comm2VideoPrefs.scene
            VideoSource.APPLE.timeOfDayKey -> AppleVideoPrefs.timeOfDay
            VideoSource.AMAZON.timeOfDayKey -> AmazonVideoPrefs.timeOfDay
            VideoSource.COMM1.timeOfDayKey -> Comm1VideoPrefs.timeOfDay
            VideoSource.COMM2.timeOfDayKey -> Comm2VideoPrefs.timeOfDay
            else -> null
        }

    override fun getSet(key: String): Set<String>? = set(key)?.toSet()

    override fun setSet(
        key: String,
        value: Set<String>,
    ) {
        val target = set(key) ?: return
        target.clear()
        target.addAll(value)
    }
}
