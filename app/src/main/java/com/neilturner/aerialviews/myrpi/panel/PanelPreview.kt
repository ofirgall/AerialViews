package com.neilturner.aerialviews.myrpi.panel

import com.neilturner.aerialviews.myrpi.description.Preview

/**
 * The preview mode for [state]. STUB until the state rework (tasks 1.2): today's Appearance page
 * counts as Settings. Pure, so it is unit-tested with the reducer.
 */
fun previewOf(state: PanelState): Preview =
    when {
        !state.open -> Preview.None
        state.page == PanelPage.APPEARANCE -> Preview.Live(Preview.SIDE_PANEL_DP, samples = true)
        else -> Preview.Hidden
    }
