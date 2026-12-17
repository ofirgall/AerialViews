package com.neilturner.aerialviews.myrpi.panel

import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings

/** The footer line of the Settings side panel. Pure, so it is tested without a screen. */
object SettingsHints {
    const val LIST = "\u25B2\u25BC choose \u00b7 OK open \u00b7 Back close"
    const val PAGE = "\u25C0 \u25B6 change \u00b7 Back done"
    private const val FROM_NEXT = " \u00b7 from the next item"

    /** On the list the keys; on a page the keys, except on a Timing row, which says what it does. */
    fun of(state: PanelState): String {
        if (state.page != PanelPage.SETTINGS_PAGE) return LIST
        val setting = state.categoryRows[state.settingsRow]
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
                    return PAGE
                }
            }
        return text + FROM_NEXT
    }
}
