package com.neilturner.aerialviews.myrpi.description

import com.neilturner.aerialviews.models.videos.AerialMedia

/**
 * The info changes as one block (design.md, "The info changes as one block"): it fades out as the
 * dip starts, the text is swapped while it is invisible, and it fades in as the new item appears.
 * A new item alone ([setMedia]) changes nothing on screen. Pure, so the order of events is testable.
 */
class InfoBlock(
    private val sink: Sink,
    private val fadeOutMillis: () -> Long,
    private val fadeInMillis: () -> Long,
    private val describe: (AerialMedia) -> DescriptionText = { DescriptionModel.describe(it, 0) },
) {
    interface Sink {
        fun fadeBlock(
            visible: Boolean,
            millis: Long,
        )

        /** Called only while the block is invisible. [media] is what the text describes (for timed lines). */
        fun swapText(
            text: DescriptionText,
            media: AerialMedia?,
        )
    }

    /** The item that will be shown; nothing is drawn differently until [itemShown]. */
    var pending: AerialMedia? = null
        private set

    fun setMedia(media: AerialMedia?) {
        pending = media
        if (media == null) sink.swapText(DescriptionText.EMPTY, null)
    }

    fun dipStarting() = sink.fadeBlock(false, fadeOutMillis())

    fun itemShown(media: AerialMedia) {
        pending = media
        sink.swapText(describe(media), media)
        sink.fadeBlock(true, fadeInMillis())
    }
}
