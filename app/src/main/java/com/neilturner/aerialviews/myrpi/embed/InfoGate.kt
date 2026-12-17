package com.neilturner.aerialviews.myrpi.embed

/**
 * Decides when the description view may show anything.
 *
 * - ON_ITS_OWN: always (as before). [setRowsHidden] changes nothing.
 * - BEHIND_ROWS: not until the launcher says its rows are gone ([setRowsHidden] true, the info then
 *   fades in as usual), and not any more as soon as it says they come back (false, at once).
 *
 * [onChange] is called only when the answer changes, so the order of events is easy to follow.
 */
class InfoGate(
    mode: PlaybackMode,
    private val onChange: (visible: Boolean) -> Unit,
) {
    private val embedded = mode == PlaybackMode.BEHIND_ROWS

    var visible: Boolean = !embedded
        private set

    /** Tells the listener the starting answer; call once the view exists, before anything shows. */
    fun start() = onChange(visible)

    fun setRowsHidden(hidden: Boolean) {
        if (!embedded) return
        if (hidden == visible) return
        visible = hidden
        onChange(visible)
    }
}
