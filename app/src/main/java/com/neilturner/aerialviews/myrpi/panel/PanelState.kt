package com.neilturner.aerialviews.myrpi.panel

import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.mix.FilterCounts
import com.neilturner.aerialviews.myrpi.mix.MixFilters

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

/** The bar's buttons, left to right. */
enum class PanelButton { PAUSE, SOURCES, SETTINGS, GOOGLE_SCREENSAVER }

/**
 * What is open. BAR is just the bar. SOURCES is the bottom sheet under the bar, and so is FILTERS, the
 * same sheet showing one scene's filters, opened by Down from the scene chips. SETTINGS_LIST and
 * SETTINGS_PAGE are the right side panel (the category list, and one category's rows); the bar is not on screen then.
 */
enum class PanelPage { BAR, SOURCES, SETTINGS_LIST, SETTINGS_PAGE, FILTERS }

/** Which of the two drawings is on screen: the bottom sheet or the right side panel. They never show together. */
enum class PanelSurface { BAR, SIDE }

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

    /** Category [index] of the Settings list. */
    data class Category(
        val index: Int,
    ) : PanelItem

    /** The last item of the Sources sheet's video row: opens the Filters view. */
    data object AdvancedFilters : PanelItem

    /** A card of the Filters sheet. */
    data class Filter(
        val filter: MixFilters.Filter,
    ) : PanelItem

    /** A row of a category page: an [AppearanceSettings.Stepped] or [AppearanceSettings.Toggle]. */
    data class Setting(
        val setting: Any,
    ) : PanelItem
}

/**
 * Position on the BAR and SOURCES pages: [row] 0 is always the bar (and [col] its button). On the
 * SOURCES page rows 1 to 3 are the video cards, the photo cards and the scene chips. Settings keeps
 * its own position in [PanelState.category] and [PanelState.settingsRow].
 */
data class PanelSelection(
    val row: Int,
    val col: Int,
)

/** Where a panel that timed out was, so opening it again soon puts the user back there. */
data class PanelResume(
    val page: PanelPage,
    val selection: PanelSelection,
    val category: Int,
    val row: Int,
    /** On the Filters page: the scene whose filters were open and the place in them (row 0 = the tabs). */
    val filterChip: PanelScene = PanelScene.NATURE,
    val filterSel: PanelSelection = FilterSheetLayout.tabs,
    val filterFromCard: Boolean = false,
    /** When the panel closed. */
    val at: Long,
)

object PanelLayout {
    const val ROW_BUTTONS = 0
    const val ROW_VIDEOS = 1
    const val ROW_PHOTOS = 2
    const val ROW_SCENES = 3

    /** The video row's last column: the Advanced filters button, after the video cards. */
    val COL_FILTERS: Int get() = PanelSource.videos.size

    val buttons = PanelButton.entries
    val videoSources = PanelSource.videos
    val scenes = PanelScene.entries

    val opening = PanelSelection(ROW_BUTTONS, 0)

    fun colOf(button: PanelButton) = buttons.indexOf(button)

    /** [photoCards] are the cards in the photo row; their number changes when the feed loads. */
    fun rowSize(
        page: PanelPage,
        row: Int,
        photoCards: Int,
    ): Int =
        when {
            row == ROW_BUTTONS -> buttons.size
            page != PanelPage.SOURCES -> 1
            row == ROW_VIDEOS -> videoSources.size + 1
            row == ROW_PHOTOS -> photoCards
            else -> scenes.size
        }

    /** Rows of the bar and Sources pages, the bar included. */
    fun rows(page: PanelPage): Int = if (page == PanelPage.SOURCES) 4 else 1
}

/** What is known about a source: how many items it has (null = unknown) and whether it can be used. */
data class SourceInfo(
    val count: Int? = null,
    val available: Boolean = true,
)

data class PanelState(
    val open: Boolean = false,
    val selection: PanelSelection = PanelLayout.opening,
    val page: PanelPage = PanelPage.BAR,
    /** The category selected in the Settings list, or open on its page; an index into [AppearanceSettings.categories]. */
    val category: Int = 0,
    /** The row each category page last had selected this session, by category index. */
    val rowMemory: Map<Int, Int> = emptyMap(),
    /** Settings values by setting key (a toggle is "true" or "false"); a missing key means its default. */
    val appearance: Map<String, String> = emptyMap(),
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
    /** The Filters sheet: the scene whose filters show, and the place in them: row 0 the tabs, then the cards (see [FilterSheetLayout]). */
    val filterChip: PanelScene = PanelScene.NATURE,
    val filterSel: PanelSelection = FilterSheetLayout.tabs,
    /** Where Up and Down aim after a vertical move in the cards, in photo columns; null after a sideways move. */
    val filterWantCol: Int? = null,
    /** True when Filters was opened from the Advanced filters card, so Back returns to the card, not a chip. */
    val filterFromCard: Boolean = false,
    /** The card each scene had focused when its cards were last left, this session. */
    val filterMemory: Map<PanelScene, PanelSelection> = emptyMap(),
    /** What the cards say under their names. */
    val filterCounts: FilterCounts = FilterCounts(),
    /** Video tags (`SceneType` names) and photo subjects switched off under the chips that are on; see [MixFilters]. */
    val tagsOff: Set<String> = emptySet(),
    val subjectsOff: Set<String> = emptySet(),
    val paused: Boolean = false,
    val sourceInfo: Map<PanelSource, SourceInfo> = emptyMap(),
    val message: String? = null,
    /** Time (ms) of the last button press while open, or of opening. */
    val lastInputAt: Long = 0L,
    /** When a slider last stepped and when a selection last moved, for the throttle on held keys; null = not yet. */
    val lastStepAt: Long? = null,
    /** When the current Left or Right hold began (its first, non-repeat press); the gap between steps shrinks with it. */
    val holdStartAt: Long? = null,
    val lastMoveAt: Long? = null,
    /** Set by an idle close inside Sources or Settings; [PanelReducer] restores it on an open within [RESUME_MS]. */
    val resume: PanelResume? = null,
    /** Choices as they were when the panel opened, to tell on close what changed. */
    val sourcesAtOpen: Set<PanelSource> = sourcesOn,
    val scenesAtOpen: Set<PanelScene> = scenesOn,
    val tagsOffAtOpen: Set<String> = tagsOff,
    val subjectsOffAtOpen: Set<String> = subjectsOff,
) {
    /** The chips and fine filters as one choice. */
    val filters: MixFilters.Choice get() = MixFilters.Choice(scenesOn, tagsOff, subjectsOff)

    val filtersAtOpen: MixFilters.Choice get() = MixFilters.Choice(scenesAtOpen, tagsOffAtOpen, subjectsOffAtOpen)

    fun chipState(scene: PanelScene): MixFilters.ChipState = MixFilters.chipState(filters, scene)

    /** The line under a category's name in the Settings list. */
    fun summary(category: AppearanceSettings.Category): String = AppearanceSettings.summary(category, ::stepped, ::toggled)

    fun stepped(setting: AppearanceSettings.Stepped): String = appearance[setting.key] ?: setting.default

    fun toggled(setting: AppearanceSettings.Toggle): Boolean = appearance[setting.key]?.let { it == "true" } ?: setting.default

    fun info(source: PanelSource): SourceInfo = sourceInfo[source] ?: SourceInfo()

    /** The cards of the photo row: one per feed source, or the single placeholder. */
    val photoCards: List<PanelSource>
        get() = if (photoIds.isEmpty()) listOf(PanelSource.PhotosPlaceholder) else photoIds.map { PanelSource.Photo(it) }

    fun rowSize(row: Int): Int = PanelLayout.rowSize(page, row, photoCards.size)

    val surface: PanelSurface
        get() = if (page == PanelPage.SETTINGS_LIST || page == PanelPage.SETTINGS_PAGE) PanelSurface.SIDE else PanelSurface.BAR

    /**
     * True for a row whose setting has no effect right now, so the page draws it faint (it stays focusable): the Clock page's
     * rows when the clock is Off, the fade's height when the fade is Off, and a crossfade's unused fade out and black pause.
     */
    fun dimmed(setting: Any): Boolean =
        when {
            setting === AppearanceSettings.CLOCK_SIZE -> {
                false
            }

            AppearanceSettings.categories
                .first { it.id == "clock" }
                .settings
                .any { it === setting } -> {
                stepped(AppearanceSettings.CLOCK_SIZE) == "off"
            }

            setting === AppearanceSettings.FADE_HEIGHT -> {
                stepped(AppearanceSettings.FADE_STRENGTH) == "0"
            }

            // A crossfade has no fade out and no black
            setting === AppearanceSettings.FADE_OUT || setting === AppearanceSettings.BLACK_PAUSE -> {
                stepped(AppearanceSettings.TRANSITION_STYLE) == "crossfade"
            }

            else -> {
                false
            }
        }

    /** The open page's category: the one chosen in the Settings list. */
    val openCategory: AppearanceSettings.Category get() = AppearanceSettings.categories[category]

    /** Where the open page keeps its selected row in [rowMemory]. */
    val rowKey: Int get() = category

    /** The rows of the open category page. */
    val categoryRows: List<Any> get() = openCategory.settings

    /** The selected row of the open category page. */
    val settingsRow: Int get() = rowMemory[rowKey] ?: 0

    /** How long the panel may sit untouched before it closes: short on the bar, long where there is something to read or set. */
    val idleLimitMs: Long get() = if (page == PanelPage.BAR) BAR_IDLE_MS else PAGE_IDLE_MS

    val selectedItem: PanelItem
        get() =
            when {
                page == PanelPage.SETTINGS_LIST -> {
                    PanelItem.Category(category)
                }

                page == PanelPage.SETTINGS_PAGE -> {
                    PanelItem.Setting(categoryRows[settingsRow])
                }

                page == PanelPage.FILTERS -> {
                    FilterSheetLayout.filterAt(filterChip, filterSel)?.let { PanelItem.Filter(it) }
                        ?: PanelItem.Scene(filterChip)
                }

                selection.row == PanelLayout.ROW_BUTTONS -> {
                    PanelItem.Button(PanelLayout.buttons[selection.col])
                }

                selection.row == PanelLayout.ROW_VIDEOS && selection.col == PanelLayout.COL_FILTERS -> {
                    PanelItem.AdvancedFilters
                }

                selection.row == PanelLayout.ROW_VIDEOS -> {
                    PanelItem.Source(PanelLayout.videoSources[selection.col])
                }

                selection.row == PanelLayout.ROW_PHOTOS -> {
                    PanelItem.Source(photoCards[selection.col])
                }

                else -> {
                    PanelItem.Scene(PanelLayout.scenes[selection.col])
                }
            }

    companion object {
        const val BAR_IDLE_MS = 10_000L
        const val PAGE_IDLE_MS = 60_000L

        /** An idle close is undone by opening within this long. */
        const val RESUME_MS = 60_000L

        /** Held Left or Right steps a slider at most every this many ms at first; held Up or Down moves every [MOVE_REPEAT_MS]. */
        const val STEP_REPEAT_MS = 200L

        /**
         * A held slider speeds up: a step every 200 ms for the first second, every 100 ms until 2 s,
         * then at every key repeat (about 20 a second on this remote), and two stops a repeat from
         * 3.5 s, so even a 90-stop slider crosses in about 5 seconds. Gaps keep [GAP_SLACK_MS] of
         * slack: repeats come a hair early or late, and an exact gap would drop every other one.
         */
        const val HOLD_FAST_AFTER_MS = 1_000L
        const val HOLD_EVERY_REPEAT_AFTER_MS = 2_000L
        const val HOLD_DOUBLE_AFTER_MS = 3_500L
        const val STEP_FAST_MS = 100L
        const val GAP_SLACK_MS = 10L

        /** The least gap between slider steps of a key held for [heldMs]; 0 steps at every repeat. */
        fun stepGapMs(heldMs: Long): Long =
            when {
                heldMs >= HOLD_EVERY_REPEAT_AFTER_MS -> 0L
                heldMs >= HOLD_FAST_AFTER_MS -> STEP_FAST_MS - GAP_SLACK_MS
                else -> STEP_REPEAT_MS - GAP_SLACK_MS
            }

        /** Stops moved by one step of a key held for [heldMs]. */
        fun stopsPerStep(heldMs: Long): Int = if (heldMs >= HOLD_DOUBLE_AFTER_MS) 2 else 1

        const val MOVE_REPEAT_MS = 120L
        const val MSG_ONE_SOURCE = "One source is needed"
        const val MSG_NOT_AVAILABLE = "Not available"
        const val MSG_LOADING = "The photos are still loading"
        const val MSG_NO_PHOTOS = "The Pi has no photos yet"
    }
}
