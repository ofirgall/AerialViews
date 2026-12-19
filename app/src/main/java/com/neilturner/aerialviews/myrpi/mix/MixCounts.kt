package com.neilturner.aerialviews.myrpi.mix

import com.neilturner.aerialviews.myrpi.panel.PanelScene
import com.neilturner.aerialviews.myrpi.panel.PanelSource
import com.neilturner.aerialviews.myrpi.panel.SourceInfo
import com.neilturner.aerialviews.myrpi.photos.PiPhoto
import com.neilturner.aerialviews.myrpi.photos.PiPhotoScenes
import com.neilturner.aerialviews.myrpi.photos.PiPhotoSources

/** One video of a collection: its scene value (`SceneType` name) and time of day (`TimeOfDay` name). */
data class CatalogVideo(
    val scene: String,
    val timeOfDay: String,
)

/**
 * What every source has, before the scene choices, kept in memory so the panel can count while it is
 * open. [piPhotos] is null until the Pi's feed has been read.
 */
data class MixCatalog(
    val videos: Map<VideoSource, List<CatalogVideo>> = emptyMap(),
    val piPhotos: List<PiPhoto>? = null,
    /** null = not known yet. */
    val piReachable: Boolean? = null,
)

object MixCounts {
    const val NOTHING_MATCHES = "Nothing matches these scenes"

    /** Videos of [source] that the provider would keep for [scenes] and its time-of-day setting. */
    fun videoCount(
        catalog: MixCatalog,
        source: VideoSource,
        scenes: Set<PanelScene>,
        timeOfDay: Set<String>,
        tagsOff: Set<String> = emptySet(),
    ): Int {
        val wanted = MixScenes.valuesFor(source, scenes, tagsOff)
        return catalog.videos[source].orEmpty().count { it.scene.uppercase() in wanted && it.timeOfDay.uppercase() in timeOfDay }
    }

    /**
     * Count and availability per source for the chosen [scenes]. [timeOfDay] is each collection's
     * own time-of-day setting. A count is null while it is not known (collection not loaded, feed not read).
     */
    fun sourceInfo(
        catalog: MixCatalog,
        scenes: Set<PanelScene>,
        timeOfDay: Map<VideoSource, Set<String>>,
        tagsOff: Set<String> = emptySet(),
        subjectsOff: Set<String> = emptySet(),
    ): Map<PanelSource, SourceInfo> {
        val info = mutableMapOf<PanelSource, SourceInfo>()
        for (source in PanelSource.videos) {
            val parts = VideoSource.of(source)
            val known = parts.filter { it in catalog.videos }
            val count =
                if (known.isEmpty()) {
                    null
                } else {
                    known.sumOf { videoCount(catalog, it, scenes, timeOfDay[it].orEmpty(), tagsOff) }
                }
            info[source] = SourceInfo(count = count)
        }
        val pi = catalog.piPhotos
        val piScenes = scenes.map(MixScenes::name).toSet()
        val available = catalog.piReachable != false
        val inScenes = pi?.let { PiPhotoScenes.filter(it, piScenes, subjectsOff) }
        for (id in PiPhotoSources.idsIn(pi.orEmpty())) {
            info[PanelSource.Photo(id)] =
                SourceInfo(count = inScenes?.count { PiPhotoSources.idOf(it) == id }, available = available)
        }
        // The single "Photos" card, for before the feed is loaded and for when it can't be
        info[PanelSource.PhotosPlaceholder] = SourceInfo(count = inScenes?.size, available = available)
        return info
    }

    /** True only when every chosen, usable source is known to have nothing; unknown counts never say "nothing". */
    fun nothingMatches(
        sourcesOn: Set<PanelSource>,
        info: Map<PanelSource, SourceInfo>,
    ): Boolean {
        val usable = sourcesOn.filter { info[it]?.available != false }
        if (usable.isEmpty()) return true
        return usable.all { info[it]?.count == 0 }
    }
}
