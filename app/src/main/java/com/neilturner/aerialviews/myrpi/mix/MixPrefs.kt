package com.neilturner.aerialviews.myrpi.mix

import com.neilturner.aerialviews.myrpi.panel.PanelScene
import com.neilturner.aerialviews.myrpi.panel.PanelSource
import com.neilturner.aerialviews.myrpi.panel.PanelState
import com.neilturner.aerialviews.myrpi.photos.PiPhotoSources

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
    /** The video sources that are on, and the photo sources among [photoIds] that are on. */
    fun sourcesOn(photoIds: List<String> = emptyList()): Set<PanelSource> {
        val on = mutableSetOf<PanelSource>()
        for (source in PanelSource.videos) {
            if (VideoSource.of(source).any { store.getBool(it.enabledKey, true) }) on += source
        }
        on += photoSourcesOn(photoIds).map { PanelSource.Photo(it) }
        return on
    }

    /** Feed source ids switched off. */
    fun photoSourcesOff(): Set<String> =
        store
            .getSet(MixScenes.PI_SOURCES_OFF_KEY)
            .orEmpty()
            .map(PiPhotoSources::idOf)
            .toSet()

    /** Of the feed's [ids], those that are on: none while the master switch is off, else all not switched off. */
    fun photoSourcesOn(ids: List<String>): Set<String> {
        if (!store.getBool(MixScenes.PI_ENABLED_KEY, false)) return emptySet()
        val off = photoSourcesOff()
        return ids.filter { it !in off }.toSet()
    }

    fun scenesOn(): Set<PanelScene> = store.getSet(MixScenes.PANEL_SCENES_KEY)?.let(MixScenes::parseScenes) ?: MixScenes.defaultScenes

    fun initialState(): PanelState = PanelState(sourcesOn = sourcesOn(), scenesOn = scenesOn())

    /**
     * Community writes both of its collections. [photoIds] are the feed's sources the panel showed;
     * only those are changed in the off list, so a source missing from the feed keeps its choice.
     * Nothing is written for photos while the feed is not known (empty [photoIds]). The master
     * switch follows: on whenever any photo source is on.
     */
    fun saveSources(
        sources: Set<PanelSource>,
        photoIds: List<String> = emptyList(),
    ) {
        for (vs in VideoSource.entries) store.setBool(vs.enabledKey, vs.panelSource in sources)
        if (photoIds.isEmpty()) return
        val on = photoIds.filter { PanelSource.Photo(it) in sources }
        val off = photoSourcesOff() - photoIds.toSet() + (photoIds - on.toSet())
        store.setSet(MixScenes.PI_SOURCES_OFF_KEY, off)
        store.setBool(MixScenes.PI_ENABLED_KEY, on.isNotEmpty())
    }

    /** Each source gets only the values it knows; the Pi's photos keep the panel's own names. */
    fun saveScenes(scenes: Set<PanelScene>) {
        store.setSet(MixScenes.PANEL_SCENES_KEY, scenes.map(MixScenes::name).toSet())
        for (vs in VideoSource.entries) store.setSet(vs.sceneKey, MixScenes.valuesFor(vs, scenes))
        store.setSet(MixScenes.PI_SCENES_KEY, scenes.map(MixScenes::name).toSet())
    }
}
