package com.neilturner.aerialviews.myrpi.panel

import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.mix.MixFilters

/** The footer line of the Settings side panel. Pure, so it is tested without a screen. */
object SettingsHints {
    const val LIST = "\u25B2\u25BC choose \u00b7 OK open \u00b7 Back close"
    const val PAGE = "\u25C0 \u25B6 change \u00b7 Back done"
    const val FILTERS = "Switch single tags and photo subjects; the line under each says which sources it affects"
    const val MUSIC_SHOW = "Shows what a Sonos speaker on the network is playing"
    const val MUSIC_FOUND = "Found automatically; nothing shows while no speaker plays"
    private const val FROM_NEXT = " \u00b7 from the next item"
    private const val FROM_NEXT_CHANGE = " \u00b7 from the next change"

    /** On the list the keys; on a page the keys, except on a Timing row, which says what it does. */
    fun of(state: PanelState): String {
        if (state.page == PanelPage.FILTERS) return FILTERS
        if (state.page != PanelPage.SETTINGS_PAGE) return LIST
        val setting = state.categoryRows[state.settingsRow]
        if (setting is MixFilters.Row) return FILTERS
        if (setting === AppearanceSettings.MUSIC_SHOW) return MUSIC_SHOW
        if (setting in AppearanceSettings.musicRows) return MUSIC_FOUND
        val text =
            when {
                setting === AppearanceSettings.PHOTO_TIME -> {
                    "Photos change every ${AppearanceSettings.PHOTO_TIME.label(state.stepped(AppearanceSettings.PHOTO_TIME))}"
                }

                setting === AppearanceSettings.VIDEO_LIMIT -> {
                    val value = state.stepped(AppearanceSettings.VIDEO_LIMIT)
                    if (value == "0") {
                        "Videos play to the end"
                    } else {
                        "Videos longer than ${AppearanceSettings.VIDEO_LIMIT.label(value)} move on"
                    }
                }

                setting === AppearanceSettings.LOOP_VIDEO -> {
                    if (state.toggled(AppearanceSettings.LOOP_VIDEO)) "Repeats a video until Right or Left" else "Videos move on when done"
                }

                else -> {
                    return transition(state, setting) ?: PAGE
                }
            }
        return text + FROM_NEXT
    }

    /** A Transition row says what it does now; null for any other row. */
    private fun transition(
        state: PanelState,
        setting: Any,
    ): String? {
        if (setting is AppearanceSettings.Action) return setting.hint
        val crossfade = state.stepped(AppearanceSettings.TRANSITION_STYLE) == "crossfade"

        fun label(s: AppearanceSettings.Stepped) = s.label(state.stepped(s))
        val text =
            when {
                setting === AppearanceSettings.TRANSITION_STYLE -> {
                    if (crossfade) "Fades straight into the next item" else "Fades out to black, then in to the next item"
                }

                setting === AppearanceSettings.FADE_OUT -> {
                    if (crossfade) "Not used in a crossfade" else "Out to black over ${label(AppearanceSettings.FADE_OUT)}"
                }

                setting === AppearanceSettings.FADE_IN -> {
                    val time = label(AppearanceSettings.FADE_IN)
                    if (crossfade) "The crossfade lasts $time" else "Each item fades in over $time"
                }

                setting === AppearanceSettings.BLACK_PAUSE -> {
                    when {
                        crossfade -> "Not used in a crossfade"
                        state.stepped(AppearanceSettings.BLACK_PAUSE) == "0" -> "No pause at black"
                        else -> "Holds black for ${label(AppearanceSettings.BLACK_PAUSE)}"
                    }
                }

                setting === AppearanceSettings.TRANSITION_CURVE -> {
                    CURVE_HINTS[state.stepped(AppearanceSettings.TRANSITION_CURVE)] ?: CURVE_HINTS.getValue("linear")
                }

                else -> {
                    return null
                }
            }
        return text + FROM_NEXT_CHANGE
    }

    /** What each curve does, since its button can only hold a word. */
    private val CURVE_HINTS =
        mapOf(
            "linear" to "Linear: the same speed all through",
            "ease_in_out" to "Ease in-out: slow at the start and the end",
            "ease_out" to "Ease out: quick at first, settling gently",
            "emphasized" to "Emphasized: fast, then a long gentle settle",
        )
}
