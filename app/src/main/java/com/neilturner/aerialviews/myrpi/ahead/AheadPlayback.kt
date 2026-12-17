package com.neilturner.aerialviews.myrpi.ahead

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.neilturner.aerialviews.R
import com.neilturner.aerialviews.databinding.ImageViewBinding
import com.neilturner.aerialviews.databinding.VideoViewBinding
import com.neilturner.aerialviews.models.enums.AerialMediaType
import com.neilturner.aerialviews.models.prefs.GeneralPrefs
import com.neilturner.aerialviews.models.videos.AerialMedia
import com.neilturner.aerialviews.ui.core.ExtractedVideoMetadata
import com.neilturner.aerialviews.ui.core.ImagePlayerView.OnImagePlayerEventListener
import com.neilturner.aerialviews.ui.core.VideoPlayerView
import com.neilturner.aerialviews.ui.core.VideoPlayerView.OnVideoPlayerEventListener
import com.neilturner.aerialviews.ui.helpers.ColourHelper
import timber.log.Timber

/**
 * Loads the next item in a hidden second player while the current one plays, so changing item is
 * only the two short fades. The decisions are in [AheadMachine]; this class turns them into views.
 *
 * It owns the hidden video player and the hidden photo player, and creates each one when it is
 * first needed. The screen swaps them with the ones on screen at the black moment of the dip
 * ([swapVideo], [swapImage]). Main thread only.
 */
class AheadPlayback(
    private val context: Context,
    private val host: Host,
    config: AheadConfig = AheadConfig(),
) : AheadEffects<AerialMedia> {
    interface Host {
        /** Both video players live in this one view, so they can change places without being detached. */
        val videoStack: ViewGroup

        /** The photo player's view that is on screen. */
        val imageRoot: View

        /** Gives a new video player the screen's mute settings. */
        fun configure(player: VideoPlayerView)

        /** Moves the playlist one step and returns that item. */
        fun pickItem(previous: Boolean): AerialMedia?

        /**
         * Starts the change of item (the dip to black, or a crossfade); false if it can't start now.
         * [fresh] is false when the item coming is the one just left, which has no new frame to show.
         * [next] is the item coming.
         */
        fun startDip(
            fresh: Boolean,
            next: AerialMedia,
        ): Boolean

        /**
         * The screen is black: put [media], loaded ahead, on screen. This is the point where the next
         * item appears (and where the info block can swap its text); [startDip] is where the dip starts.
         */
        fun commit(media: AerialMedia)

        /** Lets go of the photo held in the player that isn't showing one (a video is on screen). */
        fun releaseIdlePhoto()
    }

    private val machine = AheadMachine(this, config)
    private val handler = Handler(Looper.getMainLooper())
    private val timers = AheadTimer.entries.associateWith { Runnable { machine.onTimer(it) } }

    private var hiddenVideo: VideoViewBinding? = null
    private var hiddenImage: ImageViewBinding? = null
    private var preparingTicket = 0
    private var metadata: ExtractedVideoMetadata? = null

    // The item just left, still in a player (paused where it was left, or a decoded photo). It is in
    // the hidden player of its type if the item now on screen has that type too; otherwise it never
    // moved, and is still in the screen's own player of its type ([keptInOwn]).
    private var kept: AerialMedia? = null
    private var keptInOwn = false

    // Set while the item being put on screen is the kept one, in the player that is already its own
    private var restoreInPlace = false

    // What the screen tells us

    /** An item ended by itself ([explicit] false) or Next/Previous was pressed. */
    fun changeItem(
        explicit: Boolean,
        previous: Boolean,
    ) {
        if (explicit) {
            machine.skip(if (previous) Direction.PREVIOUS else Direction.NEXT)
        } else {
            machine.finished()
        }
    }

    fun nearEnd() = machine.nearEnd()

    /** [media] was put on screen the old way (the first item, an error, blackout over): the next one loads soon. */
    fun shown(media: AerialMedia) = machine.shown(media)

    /** The screen's own video player was replaced; a video held in it is gone. */
    fun ownVideoReplaced() {
        if (kept?.type == AerialMediaType.VIDEO && keptInOwn) {
            kept = null
            machine.keptLost()
        }
    }

    fun onPausedChanged(paused: Boolean) = machine.onPausedChanged(paused)

    fun playlistReplaced() = machine.playlistReplaced()

    fun onDipFinished() = machine.onDipFinished()

    /** Drops what was prepared. */
    fun cancel() = machine.cancel()

    fun release() {
        machine.release()
        kept = null
        crossfading = false
        pendingPrepare = null
        afterCrossfade.clear()
        timers.values.forEach { handler.removeCallbacks(it) }
        hiddenVideo?.let {
            it.videoPlayer.release()
            (it.root.parent as? ViewGroup)?.removeView(it.root)
        }
        hiddenImage?.let {
            it.imagePlayer.release()
            (it.root.parent as? ViewGroup)?.removeView(it.root)
        }
        hiddenVideo = null
        hiddenImage = null
    }

    // During a crossfade the player that was left is still on screen, though it is the hidden one now:
    // what would load into it, or let go of what it holds, waits for [endCrossfade]
    private var crossfading = false
    private var pendingPrepare: Pair<AerialMedia, Int>? = null
    private val afterCrossfade = mutableListOf<() -> Unit>()

    /** The crossfade is over and the player that was left is hidden: what waited for it goes ahead. */
    fun endCrossfade() {
        crossfading = false
        val prepare = pendingPrepare
        pendingPrepare = null
        val later = afterCrossfade.toList()
        afterCrossfade.clear()
        later.forEach { it() }
        if (prepare != null) prepare(prepare.first, prepare.second)
    }

    /**
     * Puts the prepared video player on screen; [active] is the one that was, and becomes the hidden one.
     * With [crossfade] the one that was stays on screen until [endCrossfade]: below the new one, which
     * is on top at full alpha (a video surface never has a partial alpha). With [still] a copy of the
     * leaving picture covers both, so the one that was is hidden at once and fades out as the copy.
     */
    fun swapVideo(
        active: VideoViewBinding,
        crossfade: Boolean = false,
        still: Boolean = false,
    ): VideoViewBinding {
        val prepared =
            if (restoreInPlace) {
                restoreInPlace = false
                active
            } else {
                checkNotNull(hiddenVideo) { "No video was prepared" }.also {
                    hiddenVideo = active
                    if (crossfade && still) {
                        // Covered by the copy of its last picture; its audio plays on
                        active.videoPlayer.setSurfaceOnTop(false)
                    } else if (crossfade && active.root.visibility == View.VISIBLE) {
                        active.videoPlayer.setSurfaceBelow()
                    } else if (crossfade) {
                        // It wasn't on screen (a photo was): it stays unseen
                        active.videoPlayer.setSurfaceOnTop(false)
                    } else {
                        active.root.visibility = View.INVISIBLE
                        active.videoPlayer.setSurfaceOnTop(false)
                    }
                }
            }
        if (crossfade) crossfading = true
        prepared.videoPlayer.setSurfaceOnTop(true)
        prepared.root.visibility = View.VISIBLE
        prepared.root.bringToFront()
        prepared.root.requestLayout()
        return prepared
    }

    fun swapImage(
        active: ImageViewBinding,
        crossfade: Boolean = false,
    ): ImageViewBinding {
        if (restoreInPlace) {
            restoreInPlace = false
            return active
        }
        val prepared = checkNotNull(hiddenImage) { "No photo was prepared" }
        hiddenImage = active
        if (crossfade) crossfading = true else active.root.visibility = View.INVISIBLE
        return prepared
    }

    /** What the player found out about the video while it was hidden; the screen applies it to the item. */
    fun takeMetadata(): ExtractedVideoMetadata? = metadata.also { metadata = null }

    // What the machine asks for

    override fun pick(direction: Direction): AerialMedia? = host.pickItem(previous = direction == Direction.PREVIOUS)

    override fun unpick(direction: Direction) {
        host.pickItem(previous = direction == Direction.NEXT)
    }

    override fun prepare(
        item: AerialMedia,
        ticket: Int,
    ) {
        if (crossfading) {
            pendingPrepare = item to ticket
            return
        }
        preparingTicket = ticket
        metadata = null
        if (item.type == AerialMediaType.VIDEO) {
            val slot = videoSlot()
            slot.root.visibility = View.VISIBLE
            host.configure(slot.videoPlayer)
            slot.videoPlayer.setOnPlayerListener(HiddenVideoListener(ticket))
            slot.videoPlayer.prepareAhead(item)
        } else {
            val slot = imageSlot()
            slot.imagePlayer.setOnPlayerListener(HiddenImageListener(ticket))
            slot.imagePlayer.prepareAhead(item)
        }
    }

    override fun discard(item: AerialMedia) {
        if (crossfading) {
            // What it would have loaded never started; the hidden player is still the one on its way out
            if (pendingPrepare?.first == item) pendingPrepare = null
            return
        }
        metadata = null
        if (item.type == AerialMediaType.VIDEO) {
            hiddenVideo?.let {
                it.videoPlayer.setOnPlayerListener(null)
                it.videoPlayer.suspendPlayback()
                it.root.visibility = View.INVISIBLE
            }
        } else {
            hiddenImage?.let {
                it.imagePlayer.setOnPlayerListener(null)
                it.imagePlayer.stop()
            }
        }
    }

    override fun startDip(item: AerialMedia): Boolean = host.startDip(fresh = kept == null || item != kept, next = item)

    override fun commit(
        item: AerialMedia,
        left: AerialMedia?,
    ) {
        val takingKept = kept != null && item == kept
        restoreInPlace = takingKept && keptInOwn
        kept = null
        host.commit(item)
        restoreInPlace = false
        kept = left
        keptInOwn = left != null && left.type != item.type
    }

    override fun discardKept(item: AerialMedia) {
        val held = kept ?: return
        kept = null
        if (crossfading) {
            val own = keptInOwn
            afterCrossfade += { discardHeld(held, own) }
            return
        }
        discardHeld(held, keptInOwn)
    }

    private fun discardHeld(
        held: AerialMedia,
        keptInOwnNow: Boolean,
    ) {
        // A held video keeps its decoder, as a hidden player always has; a photo's bitmap is freed
        if (held.type != AerialMediaType.IMAGE) return
        if (keptInOwnNow) {
            host.releaseIdlePhoto()
        } else {
            hiddenImage?.let {
                it.imagePlayer.setOnPlayerListener(null)
                it.imagePlayer.stop()
            }
        }
    }

    override fun schedule(
        timer: AheadTimer,
        delayMs: Long,
    ) {
        val runnable = timers.getValue(timer)
        handler.removeCallbacks(runnable)
        handler.postDelayed(runnable, delayMs)
    }

    override fun cancel(timer: AheadTimer) {
        handler.removeCallbacks(timers.getValue(timer))
    }

    override fun log(message: String) {
        Timber.i("Ahead: $message")
    }

    // The hidden players

    private fun videoSlot(): VideoViewBinding {
        hiddenVideo?.let { return it }
        val stack = host.videoStack
        val root = LayoutInflater.from(context).inflate(R.layout.video_view, stack, false)
        root.visibility = View.INVISIBLE
        // First in the stack, so the one on screen is above it
        stack.addView(root, 0)
        return VideoViewBinding.bind(root).also {
            it.root.setBackgroundColor(ColourHelper.colourFromString(GeneralPrefs.backgroundVideos))
            it.videoPlayer.setSurfaceOnTop(false)
            hiddenVideo = it
        }
    }

    private fun imageSlot(): ImageViewBinding {
        hiddenImage?.let { return it }
        val shown = host.imageRoot
        val parent = shown.parent as ViewGroup
        val root = LayoutInflater.from(context).inflate(R.layout.image_view, parent, false)
        root.visibility = View.INVISIBLE
        parent.addView(root, parent.indexOfChild(shown) + 1)
        return ImageViewBinding.bind(root).also {
            it.root.setBackgroundColor(ColourHelper.colourFromString(GeneralPrefs.backgroundPhotos))
            hiddenImage = it
        }
    }

    private inner class HiddenVideoListener(
        private val ticket: Int,
    ) : OnVideoPlayerEventListener {
        override fun onVideoAlmostFinished() = Unit

        override fun onVideoPrepared() = Unit

        override fun onVideoPlaybackSpeedChanged() = Unit

        override fun onVideoMetadataExtracted(metadata: ExtractedVideoMetadata) {
            if (ticket == preparingTicket) this@AheadPlayback.metadata = metadata
        }

        override fun onVideoAheadReady() = machine.onPrepared(ticket)

        override fun onVideoError() {
            // A player that failed is thrown away, as the screen does for the one on screen
            if (ticket == preparingTicket) dropHiddenVideo()
            machine.onFailed(ticket)
        }
    }

    private fun dropHiddenVideo() {
        val failed = hiddenVideo ?: return
        hiddenVideo = null
        failed.videoPlayer.release()
        (failed.root.parent as? ViewGroup)?.removeView(failed.root)
    }

    private inner class HiddenImageListener(
        private val ticket: Int,
    ) : OnImagePlayerEventListener {
        override fun onImageFinished() = Unit

        override fun onImagePrepared() = Unit

        override fun onImageDecodedAhead() = machine.onPrepared(ticket)

        override fun onImageError() = machine.onFailed(ticket)
    }
}
