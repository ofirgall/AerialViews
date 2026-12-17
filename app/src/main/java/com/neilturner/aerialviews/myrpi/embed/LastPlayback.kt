package com.neilturner.aerialviews.myrpi.embed

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.neilturner.aerialviews.models.MediaPlaylist
import com.neilturner.aerialviews.models.videos.AerialMedia
import java.io.File
import java.util.concurrent.Executors

/**
 * What was behind the home screen when the launcher last let go of the playback (an app opened,
 * the TV slept), so coming back starts from it: the last picture at once, then the same item from
 * the same point, without building the playlist again.
 *
 * The playlist and the place in it live as long as the process. The picture is also kept on disk,
 * so it still shows when the process was killed while another app ran; the playlist is then built
 * again behind it. Settings loaded over ADB or changed in the settings screens drop the playlist.
 */
object LastPlayback {
    /** Where to carry on: [media] is the playlist's current item, a video at [positionMs]. */
    class Resume(
        val playlist: MediaPlaylist,
        val media: AerialMedia,
        val positionMs: Long,
        val savedAtMs: Long,
    )

    /** A playlist older than this is built again, so new photos and feeds still come in. */
    const val MAX_AGE_MS = 30 * 60 * 1000L

    /** Size of the kept picture: enough for the moment it shows, small to copy and store. */
    const val FRAME_WIDTH = 1280
    const val FRAME_HEIGHT = 720

    private const val FILE_NAME = "last-frame.jpg"
    private const val JPEG_QUALITY = 85

    @Volatile private var resume: Resume? = null

    /** Moves on at each [forget]. A session saves only if it began after the last one. */
    @Volatile var generation: Int = 0
        private set

    @Volatile private var frame: Bitmap? = null

    private val disk = Executors.newSingleThreadExecutor()

    /** True if a resume saved at [savedAtMs] may still be used at [nowMs]. */
    fun fresh(
        savedAtMs: Long,
        nowMs: Long,
    ): Boolean = nowMs - savedAtMs in 0..MAX_AGE_MS

    /**
     * Keeps [point] for the next session. [startedIn] is the [generation] the saving session began
     * in: if settings changed since, its playlist may not match them, and nothing is kept.
     */
    fun save(
        point: Resume?,
        startedIn: Int,
    ) {
        resume = if (startedIn == generation) point else null
    }

    /** The resume point, once: a second session never resumes the same point twice. */
    fun take(nowMs: Long): Resume? {
        val point = resume ?: return null
        resume = null
        return point.takeIf { fresh(it.savedAtMs, nowMs) }
    }

    /** Settings changed outside the panel: the kept playlist may no longer match them. */
    fun forget() {
        generation++
        resume = null
    }

    /** Keeps [picture] (FRAME_WIDTH × FRAME_HEIGHT, software) in memory, and writes it to disk in the background. */
    fun saveFrame(
        picture: Bitmap,
        cacheDir: File,
    ) {
        frame = picture
        disk.execute {
            val file = File(cacheDir, FILE_NAME)
            val temp = File(cacheDir, "$FILE_NAME.tmp")
            runCatching {
                temp.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
                if (!temp.renameTo(file)) temp.delete()
            }.onFailure { Log.w(EmbedService.TAG, "could not store the last picture", it) }
        }
    }

    /** The last picture: from memory, or from disk after the process was killed. Null if there is none. */
    fun frame(cacheDir: File): Bitmap? {
        frame?.let { return it }
        val file = File(cacheDir, FILE_NAME)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.path) }
            .onFailure { Log.w(EmbedService.TAG, "could not read the last picture", it) }
            .getOrNull()
            ?.also { frame = it }
    }
}
