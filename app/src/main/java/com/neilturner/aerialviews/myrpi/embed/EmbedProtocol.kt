package com.neilturner.aerialviews.myrpi.embed

/** The binder contract with the launcher (hand-written, no AIDL). See the change's design.md. */
object EmbedProtocol {
    const val ACTION = "com.neilturner.aerialviews.EMBED"
    const val PERMISSION = "com.neilturner.aerialviews.permission.EMBED"
    const val DESCRIPTOR = "com.neilturner.aerialviews.embed.IEmbed"

    /** attach(hostToken: IBinder, displayId: int, width: int, height: int) -> SurfacePackage? */
    const val TX_ATTACH = 1

    /** key(keyCode: int, action: int, repeatCount: int) -> int: 0 not used, 1 used, 2 used and the launcher must start the screensaver now (see [KeyReply]) */
    const val TX_KEY = 2

    /** detach() */
    const val TX_DETACH = 3

    /** setRowsHidden(hidden: boolean) */
    const val TX_SET_ROWS_HIDDEN = 4
}

/** The reply of the binder's `key` call. */
object KeyReply {
    const val NOT_USED = 0
    const val USED = 1

    /** Used, and the launcher must start the screensaver now: the setting is already switched. */
    const val USED_START_SCREENSAVER = 2

    fun of(
        used: Boolean,
        startScreensaver: Boolean,
    ): Int =
        when {
            startScreensaver -> USED_START_SCREENSAVER
            used -> USED
            else -> NOT_USED
        }
}
