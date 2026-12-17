package com.neilturner.aerialviews.myrpi.embed

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.PixelCopy
import android.view.SurfaceView
import com.neilturner.aerialviews.ui.core.ImagePlayerView
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Copies the picture on screen into a small software bitmap for [LastPlayback]. */
object PictureCopy {
    /** How long leaving may wait for the video's picture. */
    private const val VIDEO_WAIT_MS = 1000L
    private const val NO_ANSWER = -1

    private val callbacks by lazy { Handler(HandlerThread("last-picture").apply { start() }.looper) }
    private val work = Executors.newSingleThreadExecutor()

    /** The video's current picture, waiting at most [VIDEO_WAIT_MS] on this thread; null if it couldn't be copied. */
    fun video(surface: SurfaceView): Bitmap? {
        if (surface.holder.surface?.isValid != true) return null
        val picture = Bitmap.createBitmap(LastPlayback.FRAME_WIDTH, LastPlayback.FRAME_HEIGHT, Bitmap.Config.ARGB_8888)
        val done = CountDownLatch(1)
        var result = NO_ANSWER
        val started = android.os.SystemClock.uptimeMillis()
        try {
            PixelCopy.request(surface, picture, {
                result = it
                done.countDown()
            }, callbacks)
        } catch (e: IllegalArgumentException) {
            Log.w(EmbedService.TAG, "the video's picture can't be copied", e)
            return null
        }
        if (!done.await(VIDEO_WAIT_MS, TimeUnit.MILLISECONDS) || result != PixelCopy.SUCCESS) {
            Log.w(
                EmbedService.TAG,
                "copying the video's picture failed: $result after ${android.os.SystemClock.uptimeMillis() - started} ms",
            )
            return null
        }
        Log.i(EmbedService.TAG, "copied the video's picture in ${android.os.SystemClock.uptimeMillis() - started} ms")
        return picture
    }

    /**
     * Copies the video's current picture into [into] without waiting; [done] gets the PixelCopy result
     * on a background thread. False if the copy couldn't even be asked for ([done] is not called then).
     */
    fun videoInto(
        surface: SurfaceView,
        into: Bitmap,
        done: (Int) -> Unit,
    ): Boolean {
        if (surface.holder.surface?.isValid != true) return false
        return try {
            PixelCopy.request(surface, into, { done(it) }, callbacks)
            true
        } catch (e: IllegalArgumentException) {
            Log.w(EmbedService.TAG, "the video's picture can't be copied", e)
            false
        }
    }

    /**
     * Draws [shown] as it was on screen, over [background], then keeps it. Done off the main thread:
     * a photo decoded into graphics memory has to be copied out before it can be drawn.
     */
    fun keepPhoto(
        shown: ImagePlayerView.ShownPicture,
        background: Int,
        cacheDir: File,
    ) {
        work.execute {
            runCatching {
                val source = shown.bitmap
                val soft = if (source.config == Bitmap.Config.HARDWARE) source.copy(Bitmap.Config.ARGB_8888, false) else source
                val picture = Bitmap.createBitmap(LastPlayback.FRAME_WIDTH, LastPlayback.FRAME_HEIGHT, Bitmap.Config.ARGB_8888)
                Canvas(picture).apply {
                    drawColor(background)
                    scale(LastPlayback.FRAME_WIDTH / shown.viewWidth.toFloat(), LastPlayback.FRAME_HEIGHT / shown.viewHeight.toFloat())
                    concat(shown.matrix)
                    drawBitmap(
                        soft,
                        null,
                        RectF(0f, 0f, shown.drawWidth.toFloat(), shown.drawHeight.toFloat()),
                        Paint(Paint.FILTER_BITMAP_FLAG),
                    )
                }
                if (soft !== source) soft.recycle()
                LastPlayback.saveFrame(picture, cacheDir)
            }.onFailure { Log.w(EmbedService.TAG, "could not keep the photo's picture", it) }
        }
    }
}
