package com.neilturner.aerialviews.myrpi.description

/**
 * How the info, the clock and the bottom fade show while the panel is open (design.md, decision 6).
 * Derived from the panel's state by [com.neilturner.aerialviews.myrpi.panel.previewOf].
 */
sealed interface Preview {
    /** The panel is closed: everything as in normal playback. */
    data object None : Preview

    /** The bar or the Sources sheet covers the bottom: the info, clock and fade are hidden. */
    data object Hidden : Preview

    /**
     * Settings is open on the right: everything stays visible and shows each change at once. A clock
     * in a right corner moves left by [endInsetDp]. With [samples], empty info lines show sample text
     * (the Info category only). The item on screen is held while Live.
     */
    data class Live(
        val endInsetDp: Float,
        val samples: Boolean,
        /** The Music category is open: a sample track shows while no speaker plays. */
        val music: Boolean = false,
    ) : Preview

    companion object {
        /** The Settings side panel's width on the panel's 960×540 dp canvas. */
        const val SIDE_PANEL_DP = 320f
    }
}
