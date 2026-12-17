package com.neilturner.aerialviews.myrpi.embed

/** Where the playback is shown. The launcher owns its rows, so it tells us which one applies. */
enum class PlaybackMode {
    /** Drawn into the launcher's window behind its rows; the launcher forwards the buttons. */
    BEHIND_ROWS,

    /** The system screensaver (DreamActivity) or TestActivity: the whole screen is ours. */
    ON_ITS_OWN,
}
