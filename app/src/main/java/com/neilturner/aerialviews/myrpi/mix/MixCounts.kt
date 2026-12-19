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

/**
 * What the Filters sheet shows under each card, for the sources that are on. [tags] is per video tag
 * (`SceneType` name) the count of each video source that is on, loaded, and knows the tag; a source
 * missing there is unknown. [subjects] is per photo subject the photos of the Pi sources that are on;
 * null until the feed is read.
 */
data class FilterCounts(
    val tags: Map<String, Map<PanelSource, Int>> = emptyMap(),
    val subjects: Map<String, Int>? = null,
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

    /**
     * Counts for the Filters cards, whatever the chips say: a tag's videos per source in [sourcesOn] (Community sums
     * its two collections), kept to the source's own time-of-day setting; a subject's photos over the Pi sources in [sourcesOn].
     */
    fun filterCounts(
        catalog: MixCatalog,
        sourcesOn: Set<PanelSource>,
        timeOfDay: Map<VideoSource, Set<String>>,
    ): FilterCounts {
        val tags = mutableMapOf<String, Map<PanelSource, Int>>()
        for (tag in MixFilters.tags) {
            val perSource = mutableMapOf<PanelSource, Int>()
            for (source in MixFilters.sourcesOf(MixFilters.Filter.Tag(tag))) {
                if (source !in sourcesOn) continue
                val parts = VideoSource.of(source).filter { it in catalog.videos }
                if (parts.isEmpty()) continue
                perSource[source] =
                    parts.sumOf { part ->
                        val hours = timeOfDay[part].orEmpty()
                        catalog.videos[part].orEmpty().count { it.scene.uppercase() == tag && it.timeOfDay.uppercase() in hours }
                    }
            }
            tags[tag] = perSource
        }
        val subjects =
            catalog.piPhotos?.let { photos ->
                val counts = mutableMapOf<String, Int>()
                for (photo in photos) {
                    if (PanelSource.Photo(PiPhotoSources.idOf(photo)) !in sourcesOn) continue
                    for (subject in photo.subjects.map(PiPhotoScenes::normalSubject).distinct()) counts.merge(subject, 1, Int::plus)
                }
                counts
            }
        return FilterCounts(tags, subjects)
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
