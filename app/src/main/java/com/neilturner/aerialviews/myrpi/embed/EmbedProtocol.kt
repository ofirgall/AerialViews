package com.neilturner.aerialviews.myrpi.embed

/** The binder contract with the launcher (hand-written, no AIDL). See the change's design.md. */
object EmbedProtocol {
    const val ACTION = "com.neilturner.aerialviews.EMBED"
    const val PERMISSION = "com.neilturner.aerialviews.permission.EMBED"
    const val DESCRIPTOR = "com.neilturner.aerialviews.embed.IEmbed"

    /** attach(hostToken: IBinder, displayId: int, width: int, height: int) -> SurfacePackage? */
    const val TX_ATTACH = 1

    /** key(keyCode: int, action: int, repeatCount: int) -> int (1 used, 0 not used) */
    const val TX_KEY = 2

    /** detach() */
    const val TX_DETACH = 3

    /** setRowsHidden(hidden: boolean) */
    const val TX_SET_ROWS_HIDDEN = 4
}
