package com.neilturner.aerialviews.myrpi.ahead

import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.appearance.AppearanceStore

/** What a video does when its time is up. */
enum class EndAction { FINISH, LOOP }

/**
 * How long each item stays, from the settings the Appearance page owns. Values are read from the
 * [store] at each call, so a change made by the page, the panel or ADB counts from the next item;
 * nothing is cached here (Kotpref's cached values go stale when another component writes the key).
 */
class ItemTiming(
    private val store: AppearanceStore,
) {
    /** How long a photo stays, in ms. */
    fun photoMs(): Long = seconds(store.get(AppearanceSettings.PHOTO_TIME), DEFAULT_PHOTO_S) * 1000

    /** The longest a video plays in ms; 0 means no limit. */
    fun videoLimitMs(): Long = limitMs(store.get(AppearanceSettings.VIDEO_LIMIT))

    fun loopVideo(): Boolean = store.get(AppearanceSettings.LOOP_VIDEO)

    companion object {
        const val DEFAULT_PHOTO_S = 30L

        /** Upstream ignores a limit under this many seconds. */
        const val MIN_LIMIT_S = 10L

        /** [raw] is upstream's `playback_max_video_length`: seconds as a string, "0" for none. */
        fun limitMs(raw: String?): Long {
            val s = raw?.trim()?.toLongOrNull() ?: return 0
            return if (s >= MIN_LIMIT_S) s * 1000 else 0
        }

        private fun seconds(
            raw: String?,
            default: Long,
        ): Long = raw?.trim()?.toLongOrNull()?.takeIf { it > 0 } ?: default

        /** Where a video's time is up: its own end, or the limit if that comes first ([limitMs] 0 = none). */
        fun endMs(
            durationMs: Long,
            limitMs: Long,
        ): Long = if (limitMs > 0 && durationMs > 0) minOf(durationMs, limitMs) else durationMs

        /** A video carried on with less than this left would end at once, so it starts over instead. */
        const val RESUME_MARGIN_MS = 5000L

        /**
         * Where a video carries on when the home screen comes back: [resumeMs] if it is past [startMs]
         * and well before [endMs] (0 or less: end unknown). Otherwise 0, which plays it from its start.
         */
        fun resumeAt(
            resumeMs: Long,
            startMs: Long,
            endMs: Long,
        ): Long = if (resumeMs > startMs && (endMs <= startMs || resumeMs < endMs - RESUME_MARGIN_MS)) resumeMs else 0L

        /** At the end a video starts again with Loop video on; a photo always moves on. */
        fun endAction(
            isVideo: Boolean,
            loop: Boolean,
        ): EndAction = if (isVideo && loop) EndAction.LOOP else EndAction.FINISH
    }
}
