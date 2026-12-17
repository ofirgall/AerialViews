package com.neilturner.aerialviews.myrpi.panel

import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings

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

/** The top line, left to right. */
enum class PanelButton { PAUSE, SOURCE_SETTINGS, APPEARANCE, OPEN_DEFAULT }

/** What sits under the top line: nothing, the source cards, or the Appearance list. */
enum class PanelPage { TOP, SOURCES, APPEARANCE }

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

    /** Row [index] of the Appearance page (counting only settings, not headings). */
    data class Setting(
        val index: Int,
    ) : PanelItem
}

/**
 * Position: [row] 0 is always the top line (and [col] its button). On the SOURCES page rows 1 to 3
 * are the video cards, the photo cards and the scene chips. On the APPEARANCE page row `n` is
 * setting `n - 1`, with [col] 0.
 */
data class PanelSelection(
    val row: Int,
    val col: Int,
)

/** The Appearance page as a flat list: group headings between the settings. */
object AppearanceLayout {
    sealed interface Entry {
        data class Heading(
            val text: String,
        ) : Entry

        /** [setting] is an [AppearanceSettings.Stepped] or [AppearanceSettings.Toggle]. */
        data class Row(
            val index: Int,
            val setting: Any,
        ) : Entry
    }

    val entries: List<Entry> =
        buildList {
            var n = 0
            for ((group, settings) in AppearanceSettings.groups) {
                add(Entry.Heading(group))
                for (setting in settings) add(Entry.Row(n++, setting))
            }
        }

    val rows: List<Any> = entries.filterIsInstance<Entry.Row>().map { it.setting }

    /** How many entries (headings count) are drawn at once: they fit a 960x540 dp screen under the top line. */
    const val VISIBLE = 7

    fun flatIndex(row: Int): Int = entries.indexOfFirst { it is Entry.Row && it.index == row }

    /** The first drawn entry that keeps setting [row] in view, starting from [top]; a group's first row shows its heading too. */
    fun scrollTop(
        top: Int,
        row: Int,
    ): Int {
        val flat = flatIndex(row)
        val need = if (flat > 0 && entries[flat - 1] is Entry.Heading) flat - 1 else flat
        return when {
            need < top -> need
            flat > top + VISIBLE - 1 -> flat - VISIBLE + 1
            else -> top
        }.coerceIn(0, maxOf(0, entries.size - VISIBLE))
    }
}

object PanelLayout {
    const val ROW_BUTTONS = 0
    const val ROW_VIDEOS = 1
    const val ROW_PHOTOS = 2
    const val ROW_SCENES = 3

    val buttons = PanelButton.entries
    val videoSources = PanelSource.videos
    val scenes = PanelScene.entries

    val opening = PanelSelection(ROW_BUTTONS, 0)

    /** The page a top-line button opens, if it opens one. */
    fun pageOf(button: PanelButton): PanelPage =
        when (button) {
            PanelButton.SOURCE_SETTINGS -> PanelPage.SOURCES
            PanelButton.APPEARANCE -> PanelPage.APPEARANCE
            else -> PanelPage.TOP
        }

    fun buttonOf(page: PanelPage): PanelButton? = buttons.firstOrNull { it != PanelButton.PAUSE && pageOf(it) == page }

    /** [photoCards] are the cards in the photo row; their number changes when the feed loads. */
    fun rowSize(
        page: PanelPage,
        row: Int,
        photoCards: Int,
    ): Int =
        when {
            row == ROW_BUTTONS -> buttons.size
            page == PanelPage.APPEARANCE -> 1
            row == ROW_VIDEOS -> videoSources.size
            row == ROW_PHOTOS -> photoCards
            else -> scenes.size
        }

    /** Rows of a page, the top line included. */
    fun rows(page: PanelPage): Int =
        when (page) {
            PanelPage.TOP -> 1
            PanelPage.SOURCES -> 4
            PanelPage.APPEARANCE -> 1 + AppearanceLayout.rows.size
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
    val page: PanelPage = PanelPage.TOP,
    /** Appearance values by setting key (a toggle is "true" or "false"); a missing key means its default. */
    val appearance: Map<String, String> = emptyMap(),
    /** First drawn entry of the Appearance list ([AppearanceLayout.entries]). */
    val appearanceTop: Int = 0,
    /** False without the permission or Google's dream: the button says "Not available". */
    val defaultSaverAvailable: Boolean = true,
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
    val paused: Boolean = false,
    val sourceInfo: Map<PanelSource, SourceInfo> = emptyMap(),
    val message: String? = null,
    /** Time (ms) of the last button press while open, or of opening. */
    val lastInputAt: Long = 0L,
    /** Choices as they were when the panel opened, to tell on close what changed. */
    val sourcesAtOpen: Set<PanelSource> = sourcesOn,
    val scenesAtOpen: Set<PanelScene> = scenesOn,
) {
    fun stepped(setting: AppearanceSettings.Stepped): String = appearance[setting.key] ?: setting.default

    fun toggled(setting: AppearanceSettings.Toggle): Boolean = appearance[setting.key]?.let { it == "true" } ?: setting.default

    fun info(source: PanelSource): SourceInfo = sourceInfo[source] ?: SourceInfo()

    /** The cards of the photo row: one per feed source, or the single placeholder. */
    val photoCards: List<PanelSource>
        get() = if (photoIds.isEmpty()) listOf(PanelSource.PhotosPlaceholder) else photoIds.map { PanelSource.Photo(it) }

    fun rowSize(row: Int): Int = PanelLayout.rowSize(page, row, photoCards.size)

    val selectedItem: PanelItem
        get() =
            when {
                selection.row == PanelLayout.ROW_BUTTONS -> PanelItem.Button(PanelLayout.buttons[selection.col])
                page == PanelPage.APPEARANCE -> PanelItem.Setting(selection.row - 1)
                selection.row == PanelLayout.ROW_VIDEOS -> PanelItem.Source(PanelLayout.videoSources[selection.col])
                selection.row == PanelLayout.ROW_PHOTOS -> PanelItem.Source(photoCards[selection.col])
                else -> PanelItem.Scene(PanelLayout.scenes[selection.col])
            }

    companion object {
        const val IDLE_LIMIT_MS = 10_000L
        const val MSG_ONE_SOURCE = "One source is needed"
        const val MSG_NOT_AVAILABLE = "Not available"
        const val MSG_LOADING = "The photos are still loading"
        const val MSG_NO_PHOTOS = "The Pi has no photos yet"
    }
}
