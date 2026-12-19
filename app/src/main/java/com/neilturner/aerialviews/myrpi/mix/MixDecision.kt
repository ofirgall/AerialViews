package com.neilturner.aerialviews.myrpi.mix

import com.neilturner.aerialviews.myrpi.panel.PanelScene
import com.neilturner.aerialviews.myrpi.panel.PanelSource
import com.neilturner.aerialviews.myrpi.photos.PiPhoto
import com.neilturner.aerialviews.myrpi.photos.PiPhotoScenes

/**
 * What the panel needs to know about an item to say whether it still belongs. [source] is null for
 * sources the panel doesn't govern (local files, Immich, ...); those always belong.
 */
data class ItemFacts(
    val source: PanelSource?,
    /** A video's scene value (`SceneType` name); null for photos or unknown. */
    val videoScene: String? = null,
    /** A Pi photo as found in the feed; null if not known. */
    val piPhoto: PiPhoto? = null,
)

/** What to do with a freshly built playlist when the panel closes. */
sealed interface PlaylistChange {
    /** Use the new playlist from the next item; skip the one on screen only if [skipCurrent]. */
    data class Replace(
        val skipCurrent: Boolean,
    ) : PlaylistChange

    /** Keep the old playlist (the new one was empty or could not be built). */
    data object Keep : PlaylistChange
}

object MixDecision {
    fun belongs(
        item: ItemFacts,
        sourcesOn: Set<PanelSource>,
        scenesOn: Set<PanelScene>,
        tagsOff: Set<String> = emptySet(),
        subjectsOff: Set<String> = emptySet(),
    ): Boolean {
        val source = item.source ?: return true
        if (source == PanelSource.PhotosPlaceholder) {
            // A photo whose source isn't known: it belongs while any photo source is on
            if (sourcesOn.none { it is PanelSource.Photo }) return false
            val photo = item.piPhoto ?: return true
            return PiPhotoScenes.matches(photo, scenesOn.map(MixScenes::name).toSet(), subjectsOff)
        }
        if (source !in sourcesOn) return false
        if (source is PanelSource.Photo) {
            val photo = item.piPhoto ?: return true
            return PiPhotoScenes.matches(photo, scenesOn.map(MixScenes::name).toSet(), subjectsOff)
        }
        val tag = item.videoScene?.uppercase() ?: return true
        val scene = MixScenes.panelSceneOfVideo(tag) ?: return true
        return scene in scenesOn && tag !in tagsOff
    }

    /**
     * [newSize] is the new playlist's length, or null if building it failed. The item on screen
     * ([current], null if nothing yet) is only skipped if it no longer belongs.
     */
    fun change(
        newSize: Int?,
        current: ItemFacts?,
        sourcesOn: Set<PanelSource>,
        scenesOn: Set<PanelScene>,
        tagsOff: Set<String> = emptySet(),
        subjectsOff: Set<String> = emptySet(),
    ): PlaylistChange {
        if (newSize == null || newSize <= 0) return PlaylistChange.Keep
        val skip = current != null && !belongs(current, sourcesOn, scenesOn, tagsOff, subjectsOff)
        return PlaylistChange.Replace(skip)
    }
}
