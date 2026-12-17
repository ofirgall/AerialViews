package com.neilturner.aerialviews.myrpi.panel

import com.neilturner.aerialviews.myrpi.description.InfoPart

/**
 * Where items come from. The three video cards are fixed; there is one photo card per source in
 * the Pi's feed, so those are made from the feed's ids.
 */
sealed interface PanelSource {
    enum class VideoKind { APPLE, AMAZON, COMMUNITY }

    data class Video(
        val kind: VideoKind,
    ) : PanelSource

    /** [id] is the feed's source id, lowercase (`bing`, `nasa`, ...). */
    data class Photo(
        val id: String,
    ) : PanelSource

    /** The single "Photos" card shown until the feed is loaded, or when the Pi can't be reached. Never on. */
    data object PhotosPlaceholder : PanelSource

    companion object {
        val APPLE = Video(VideoKind.APPLE)
        val AMAZON = Video(VideoKind.AMAZON)
        val COMMUNITY = Video(VideoKind.COMMUNITY)
        val videos: List<Video> = listOf(APPLE, AMAZON, COMMUNITY)
    }
}

enum class PanelScene { NATURE, SEA, BEACH, CITY, SPACE, AERIAL, ABSTRACT }

/** The top line, left to right: the three info switches, then Pause and Next. */
enum class PanelButton { TITLE, DESCRIPTION, SOURCE, PAUSE, NEXT }

/** One thing that can be selected in the panel. */
sealed interface PanelItem {
    data class Button(
        val button: PanelButton,
    ) : PanelItem

    data class Source(
        val source: PanelSource,
    ) : PanelItem

    data class Scene(
        val scene: PanelScene,
    ) : PanelItem
}

/** Position in the grid: [row] 0 = buttons, 1 = video cards, 2 = photo cards, 3 = scene chips. */
data class PanelSelection(
    val row: Int,
    val col: Int,
)

object PanelLayout {
    const val ROW_BUTTONS = 0
    const val ROW_VIDEOS = 1
    const val ROW_PHOTOS = 2
    const val ROW_SCENES = 3
    const val ROWS = 4

    val buttons = PanelButton.entries
    val videoSources = PanelSource.videos
    val scenes = PanelScene.entries

    val opening = PanelSelection(ROW_VIDEOS, 0)

    /** [photoCards] are the cards in the photo row; their number changes when the feed loads. */
    fun rowSize(
        row: Int,
        photoCards: Int,
    ): Int =
        when (row) {
            ROW_BUTTONS -> buttons.size
            ROW_VIDEOS -> videoSources.size
            ROW_PHOTOS -> photoCards
            else -> scenes.size
        }

    fun item(
        selection: PanelSelection,
        photoCards: List<PanelSource>,
    ): PanelItem =
        when (selection.row) {
            ROW_BUTTONS -> PanelItem.Button(buttons[selection.col])
            ROW_VIDEOS -> PanelItem.Source(videoSources[selection.col])
            ROW_PHOTOS -> PanelItem.Source(photoCards[selection.col])
            else -> PanelItem.Scene(scenes[selection.col])
        }
}

/** What is known about a source: how many items it has (null = unknown) and whether it can be used. */
data class SourceInfo(
    val count: Int? = null,
    val available: Boolean = true,
)

data class PanelState(
    val open: Boolean = false,
    val selection: PanelSelection = PanelLayout.opening,
    /** Video sources, and the photo sources that are on (only ones in [photoIds]). */
    val sourcesOn: Set<PanelSource> = PanelSource.videos.toSet(),
    /** The feed's photo source ids, sorted by name; empty until the feed is loaded. */
    val photoIds: List<String> = emptyList(),
    val scenesOn: Set<PanelScene> =
        setOf(
            PanelScene.NATURE,
            PanelScene.SEA,
            PanelScene.BEACH,
            PanelScene.SPACE,
            PanelScene.AERIAL,
        ),
    val titleOn: Boolean = true,
    val descriptionOn: Boolean = true,
    val sourceOn: Boolean = true,
    val paused: Boolean = false,
    val sourceInfo: Map<PanelSource, SourceInfo> = emptyMap(),
    val message: String? = null,
    /** Time (ms) of the last button press while open, or of opening. */
    val lastInputAt: Long = 0L,
    /** Choices as they were when the panel opened, to tell on close what changed. */
    val sourcesAtOpen: Set<PanelSource> = sourcesOn,
    val scenesAtOpen: Set<PanelScene> = scenesOn,
) {
    fun infoOn(part: InfoPart): Boolean =
        when (part) {
            InfoPart.TITLE -> titleOn
            InfoPart.DESCRIPTION -> descriptionOn
            InfoPart.SOURCE -> sourceOn
        }

    fun info(source: PanelSource): SourceInfo = sourceInfo[source] ?: SourceInfo()

    /** The cards of the photo row: one per feed source, or the single placeholder. */
    val photoCards: List<PanelSource>
        get() = if (photoIds.isEmpty()) listOf(PanelSource.PhotosPlaceholder) else photoIds.map { PanelSource.Photo(it) }

    fun rowSize(row: Int): Int = PanelLayout.rowSize(row, photoCards.size)

    val selectedItem: PanelItem get() = PanelLayout.item(selection, photoCards)

    companion object {
        const val IDLE_LIMIT_MS = 10_000L
        const val MSG_ONE_SOURCE = "One source is needed"
        const val MSG_NOT_AVAILABLE = "Not available"
        const val MSG_LOADING = "The photos are still loading"
        const val MSG_NO_PHOTOS = "The Pi has no photos yet"
    }
}
