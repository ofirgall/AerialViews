package com.neilturner.aerialviews.myrpi.mix

import com.neilturner.aerialviews.myrpi.panel.PanelScene
import com.neilturner.aerialviews.myrpi.panel.PanelSource
import com.neilturner.aerialviews.myrpi.panel.PanelState
import com.neilturner.aerialviews.myrpi.photos.PiPhotoScenes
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

    /**
     * Video tags switched off under the chips that are on: a tag no source has in its scene setting. A source
     * that has never saved its setting has all it knows.
     */
    fun tagsOff(scenes: Set<PanelScene>): Set<String> {
        val on =
            VideoSource.entries
                .flatMap { vs -> store.getSet(vs.sceneKey)?.map { it.uppercase() } ?: vs.knownScenes }
                .toSet()
        return MixFilters.tags
            .filter { it !in on && MixScenes.panelSceneOfVideo(it) in scenes }
            .toSet()
    }

    /** Photo subjects switched off (names the app doesn't know are dropped). */
    fun subjectsOff(): Set<String> =
        store
            .getSet(MixScenes.PI_SUBJECTS_OFF_KEY)
            .orEmpty()
            .map(PiPhotoScenes::normalSubject)
            .filter { it in PiPhotoScenes.SUBJECTS }
            .toSet()

    fun initialState(): PanelState {
        val scenes = scenesOn()
        val choice = MixFilters.normalize(MixFilters.Choice(scenes, tagsOff(scenes), subjectsOff()))
        return PanelState(
            sourcesOn = sourcesOn(),
            scenesOn = choice.scenes,
            tagsOff = choice.tagsOff,
            subjectsOff = choice.subjectsOff,
        )
    }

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

    /**
     * Each source gets only the values it knows and none of [tagsOff]; the Pi's photos keep the panel's own
     * names, and [subjectsOff] goes to `pi_photos_subjects_off`.
     */
    fun saveScenes(
        scenes: Set<PanelScene>,
        tagsOff: Set<String> = emptySet(),
        subjectsOff: Set<String> = emptySet(),
    ) {
        store.setSet(MixScenes.PANEL_SCENES_KEY, scenes.map(MixScenes::name).toSet())
        for (vs in VideoSource.entries) store.setSet(vs.sceneKey, MixScenes.valuesFor(vs, scenes, tagsOff))
        store.setSet(MixScenes.PI_SCENES_KEY, scenes.map(MixScenes::name).toSet())
        store.setSet(MixScenes.PI_SUBJECTS_OFF_KEY, subjectsOff)
    }
}
