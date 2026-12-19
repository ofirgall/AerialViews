package com.neilturner.aerialviews.myrpi.description

import com.neilturner.aerialviews.models.enums.AerialMediaSource
import com.neilturner.aerialviews.models.videos.AerialMedia
import com.neilturner.aerialviews.myrpi.text.Titles

/**
 * Pure model of the description view: what to say about an item at a playback position.
 * No Android UI in here, so it runs in plain JVM tests.
 */
object DescriptionModel {
    // Sized for the layer's ~60% width (about 576 dp on the TV): the description may take two
    // lines at 18 sp and the source one at 13 sp. The layer's own maxLines is the second safety
    // net. The title is never shortened: it wraps onto as many lines as it needs.
    const val MAX_DESCRIPTION = 120
    const val MAX_SOURCE = 80

    /** [positionSeconds] only matters for items with timed descriptions (Apple). */
    fun describe(
        media: AerialMedia,
        positionSeconds: Long = 0,
    ): DescriptionText {
        val meta = media.metadata
        val cleaned = Titles.clean(meta.title, meta.shortDescription)
        var description = cleaned.subtitle

        val poiKey = poiKeyAt(meta.pointsOfInterest, positionSeconds)
        if (poiKey != NO_POI) {
            val timed = Titles.cleanText(meta.pointsOfInterest[poiKey])
            if (timed.isNotEmpty() && !timed.equals(cleaned.title, ignoreCase = true)) description = timed
        }

        return DescriptionText(
            title = cleaned.title,
            description = shorten(description, MAX_DESCRIPTION),
            source = shorten(sourceOf(media), MAX_SOURCE),
            scene = meta.sceneLabel.ifEmpty { InfoLook.videoSceneText(meta.scene) },
        )
    }

    const val NO_POI = Int.MIN_VALUE

    /**
     * Key of the timed description in effect at [seconds] (the latest one that has started), or
     * [NO_POI] before the first or without any. Allocation-free, so the layer can poll it.
     */
    fun poiKeyAt(
        poi: Map<Int, String>,
        seconds: Long,
    ): Int {
        var best = NO_POI
        for (key in poi.keys) {
            if (key <= seconds && key > best) best = key
        }
        return best
    }

    /** The Pi's credit line for its photos, otherwise the video provider's name. */
    fun sourceOf(media: AerialMedia): String {
        val line = media.metadata.sourceLine.trim()
        if (line.isNotEmpty()) return line
        return when (media.source) {
            AerialMediaSource.APPLE -> "Apple"
            AerialMediaSource.AMAZON -> "Amazon"
            AerialMediaSource.COMM1, AerialMediaSource.COMM2 -> "Community"
            else -> ""
        }
    }

    /** Cuts [text] at a word to at most [max] characters, ending in an ellipsis. */
    fun shorten(
        text: String,
        max: Int,
    ): String {
        if (text.length <= max) return text
        val room = text.substring(0, max - 1)
        val space = room.lastIndexOf(' ')
        val cut = if (space >= max / 2) room.substring(0, space) else room
        return cut.trimEnd(' ', ',', ';', ':', '.', '-', '–', '—') + "…"
    }
}
