package com.neilturner.aerialviews.myrpi.mix

import com.neilturner.aerialviews.myrpi.panel.PanelScene
import com.neilturner.aerialviews.myrpi.panel.PanelSource
import com.neilturner.aerialviews.myrpi.panel.PanelState

/** Preferences by key (the same keys as the ADB allow-list), so the mapping can be tested without Android. */
interface MixStore {
    fun getBool(
        key: String,
        default: Boolean,
    ): Boolean

    fun setBool(
        key: String,
        value: Boolean,
    )

    fun getSet(key: String): Set<String>?

    fun setSet(
        key: String,
        value: Set<String>,
    )
}

/** Reads the panel's choices from the preferences, and saves them there as they change. */
class MixPrefs(
    private val store: MixStore,
) {
    fun sourcesOn(): Set<PanelSource> {
        val on = mutableSetOf<PanelSource>()
        for (source in PanelSource.entries) {
            val enabled =
                when (source) {
                    PanelSource.PI_PHOTOS -> store.getBool(MixScenes.PI_ENABLED_KEY, false)
                    else -> VideoSource.of(source).any { store.getBool(it.enabledKey, true) }
                }
            if (enabled) on += source
        }
        return on
    }

    fun scenesOn(): Set<PanelScene> = store.getSet(MixScenes.PANEL_SCENES_KEY)?.let(MixScenes::parseScenes) ?: MixScenes.defaultScenes

    fun initialState(): PanelState = PanelState(sourcesOn = sourcesOn(), scenesOn = scenesOn())

    /** Community writes both of its collections. */
    fun saveSources(sources: Set<PanelSource>) {
        for (vs in VideoSource.entries) store.setBool(vs.enabledKey, vs.panelSource in sources)
        store.setBool(MixScenes.PI_ENABLED_KEY, PanelSource.PI_PHOTOS in sources)
    }

    /** Each source gets only the values it knows; the Pi's photos keep the panel's own names. */
    fun saveScenes(scenes: Set<PanelScene>) {
        store.setSet(MixScenes.PANEL_SCENES_KEY, scenes.map(MixScenes::name).toSet())
        for (vs in VideoSource.entries) store.setSet(vs.sceneKey, MixScenes.valuesFor(vs, scenes))
        store.setSet(MixScenes.PI_SCENES_KEY, scenes.map(MixScenes::name).toSet())
    }
}
