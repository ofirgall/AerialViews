package com.neilturner.aerialviews.myrpi.panel

import com.neilturner.aerialviews.myrpi.mix.FilterCounts

/** Things that can happen to the panel. Times are milliseconds from any steady clock. */
sealed interface PanelEvent {
    data class Open(
        val now: Long,
    ) : PanelEvent

    /** A button press (not release) while open. [keyCode] is an Android key code; [repeat] is an auto-repeat of a held key. */
    data class Key(
        val keyCode: Int,
        val now: Long,
        val repeat: Boolean = false,
    ) : PanelEvent

    /** Time passing; closes the panel after the idle limit ([PanelState.idleLimitMs]). */
    data class Tick(
        val now: Long,
    ) : PanelEvent

    /** Counts and availability from outside; replaces what is known about the given sources. */
    data class SourceInfoChanged(
        val info: Map<PanelSource, SourceInfo>,
    ) : PanelEvent

    /** Counts under the Filters cards (see [FilterCounts]). */
    data class FilterCountsChanged(
        val counts: FilterCounts,
    ) : PanelEvent

    /**
     * The feed's photo sources ([ids], sorted by name) and which of them are [on]. Replaces the photo
     * cards; the video sources are untouched. Empty [ids]: feed not loaded or Pi not reachable.
     */
    data class PhotoSourcesLoaded(
        val ids: List<String>,
        val on: Set<String>,
    ) : PanelEvent

    /** The screensaver paused or resumed, or a new item started (which always plays). */
    data class PlaybackPaused(
        val paused: Boolean,
    ) : PanelEvent

    /** The stored Settings values, read when the panel opens (by setting key). */
    data class AppearanceLoaded(
        val values: Map<String, String>,
    ) : PanelEvent

    /** Whether Google's screensaver can be started (permission granted and the dream installed). */
    data class DefaultSaverChecked(
        val available: Boolean,
    ) : PanelEvent

    /** A message from outside, such as "Nothing matches..." (null clears it). */
    data class ShowMessage(
        val text: String?,
    ) : PanelEvent
}

/** Things for the caller to carry out. */
sealed interface PanelEffect {
    data class TogglePause(
        val paused: Boolean,
    ) : PanelEffect

    /** Save the sources now; the playlist changes on close. */
    data class SourcesChanged(
        val sources: Set<PanelSource>,
    ) : PanelEffect

    /** The chips that are on, and the video tags and photo subjects switched off under them. */
    data class ScenesChanged(
        val scenes: Set<PanelScene>,
        val tagsOff: Set<String> = emptySet(),
        val subjectsOff: Set<String> = emptySet(),
    ) : PanelEffect

    /** A Settings value changed to [value] (a toggle is "true" or "false"); the store saves it before listeners run. */
    data class AppearanceChanged(
        val key: String,
        val value: String,
    ) : PanelEffect

    /** Change to the next item now, as Right does on the playback (the Transition page's "Try it"). */
    data object NextItem : PanelEffect

    /** Start Google's screensaver. Comes after [Close]. */
    data object OpenDefaultScreensaver : PanelEffect

    data class Close(
        val changedSources: Boolean,
        val changedScenes: Boolean,
    ) : PanelEffect
}

data class PanelResult(
    val state: PanelState,
    val effects: List<PanelEffect> = emptyList(),
)
