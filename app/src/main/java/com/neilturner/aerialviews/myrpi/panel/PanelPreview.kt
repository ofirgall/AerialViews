package com.neilturner.aerialviews.myrpi.panel

import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.description.Preview

/**
 * What the info, clock and fade should do for [state] (design.md, decision 6). The bar and Sources
 * cover the bottom, so the info is hidden; Settings sits at the side, so everything stays on screen
 * and shows each change. Empty info lines show sample text only on the Info category's page, where
 * a line the item lacks would otherwise be impossible to judge; the Music page likewise shows a sample track. Pure, so it is tested with the reducer.
 */
fun previewOf(state: PanelState): Preview =
    when {
        !state.open -> {
            Preview.None
        }

        state.surface == PanelSurface.SIDE -> {
            val onPage = state.page == PanelPage.SETTINGS_PAGE
            val id = if (onPage) AppearanceSettings.categories[state.category].id else ""
            Preview.Live(Preview.SIDE_PANEL_DP, samples = id == "info", music = id == "music")
        }

        else -> {
            Preview.Hidden
        }
    }
