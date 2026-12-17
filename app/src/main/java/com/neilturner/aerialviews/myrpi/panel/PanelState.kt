package com.neilturner.aerialviews.myrpi.panel

import com.neilturner.aerialviews.myrpi.description.InfoPart

enum class PanelSource { APPLE, AMAZON, COMMUNITY, PI_PHOTOS }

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

/** Position in the grid: [row] 0 = buttons, 1 = source cards, 2 = scene chips. */
data class PanelSelection(
    val row: Int,
    val col: Int,
) {
    val item: PanelItem
        get() = PanelLayout.item(this)
}

object PanelLayout {
    const val ROW_BUTTONS = 0
    const val ROW_SOURCES = 1
    const val ROW_SCENES = 2

    val buttons = PanelButton.entries
    val sources = PanelSource.entries
    val scenes = PanelScene.entries
    val rowSizes = listOf(buttons.size, sources.size, scenes.size)

    val opening = PanelSelection(ROW_SOURCES, 0)

    fun item(selection: PanelSelection): PanelItem =
        when (selection.row) {
            ROW_BUTTONS -> PanelItem.Button(buttons[selection.col])
            ROW_SOURCES -> PanelItem.Source(sources[selection.col])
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
    val sourcesOn: Set<PanelSource> = PanelSource.entries.toSet(),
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

    companion object {
        const val IDLE_LIMIT_MS = 10_000L
        const val MSG_ONE_SOURCE = "One source is needed"
        const val MSG_NOT_AVAILABLE = "Not available"
    }
}
