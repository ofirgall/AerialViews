package com.neilturner.aerialviews.myrpi.transition

import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.appearance.AppearanceStore

enum class TransitionStyle(
    val value: String,
) {
    DIP("dip"),
    CROSSFADE("crossfade"),
    ;

    companion object {
        fun of(value: String?): TransitionStyle = entries.firstOrNull { it.value == value } ?: DIP
    }
}

/** A cubic Bézier easing from (0,0) to (1,1) with control points (x1,y1) and (x2,y2), as CSS and Material write them. */
data class Bezier(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
)

/**
 * The shape of every fade of a change of item. A null curve is a straight line. The fade in and the
 * fade out can differ: "ease out" decelerates into view and accelerates out of it (Material's
 * emphasized decelerate and accelerate), so an item both leaves and arrives smoothly.
 */
enum class TransitionCurve(
    val value: String,
    val into: Bezier?,
    val out: Bezier?,
) {
    LINEAR("linear", null, null),
    EASE_IN_OUT("ease_in_out", Bezier(0.2f, 0f, 0f, 1f), Bezier(0.2f, 0f, 0f, 1f)),
    EASE_OUT("ease_out", Bezier(0f, 0f, 0.2f, 1f), Bezier(0.4f, 0f, 1f, 1f)),
    EMPHASIZED("emphasized", Bezier(0.05f, 0.7f, 0.1f, 1f), Bezier(0.3f, 0f, 0.8f, 0.15f)),
    ;

    /** The curve for something appearing ([fadeIn]) or going away. */
    fun bezier(fadeIn: Boolean): Bezier? = if (fadeIn) into else out

    companion object {
        fun of(value: String?): TransitionCurve = entries.firstOrNull { it.value == value } ?: LINEAR
    }
}

/** The Transition page's five settings, as read at one moment. */
data class TransitionSettings(
    val style: TransitionStyle,
    val fadeOutMs: Long,
    val fadeInMs: Long,
    val blackMs: Long,
    val curve: TransitionCurve,
) {
    companion object {
        /** Read from [store] at each change of item, so a change counts from the next one. */
        fun read(store: AppearanceStore) =
            TransitionSettings(
                style = TransitionStyle.of(store.get(AppearanceSettings.TRANSITION_STYLE)),
                fadeOutMs = store.get(AppearanceSettings.FADE_OUT).toLongOrNull() ?: 0L,
                fadeInMs = store.get(AppearanceSettings.FADE_IN).toLongOrNull() ?: 0L,
                blackMs = store.get(AppearanceSettings.BLACK_PAUSE).toLongOrNull() ?: 0L,
                curve = TransitionCurve.of(store.get(AppearanceSettings.TRANSITION_CURVE)),
            )
    }
}

/**
 * How one change of item runs: what the screen does, for how long. In a dip, [outMs] fades to black,
 * [blackMs] holds it, [inMs] fades back. In a crossfade [inMs] is the whole length, and there is no
 * black. The info block's two fades and the outgoing audio's fade are here too.
 */
data class TransitionPlan(
    val crossfade: Boolean,
    val outMs: Long,
    val blackMs: Long,
    val inMs: Long,
    val infoOutMs: Long,
    val infoInMs: Long,
    val audioOutMs: Long,
    val curve: TransitionCurve,
)

/** Decides how a change of item runs. No Android in here. */
object Transition {
    /**
     * The plan for the next change. A crossfade needs the next item ready in the hidden player
     * ([nextReady]) and a fresh one, not the item just left coming back ([freshItem]); without both
     * it is the dip, with the dip's own settings (dimmed on the page, but still there).
     */
    fun plan(
        settings: TransitionSettings,
        nextReady: Boolean,
        freshItem: Boolean = true,
    ): TransitionPlan =
        if (settings.style == TransitionStyle.CROSSFADE && nextReady && freshItem) {
            val half = settings.fadeInMs / 2
            TransitionPlan(
                crossfade = true,
                outMs = 0,
                blackMs = 0,
                inMs = settings.fadeInMs,
                // The info leaves in the first half and returns in the second, so it is never on two items
                infoOutMs = half,
                infoInMs = settings.fadeInMs - half,
                audioOutMs = settings.fadeInMs,
                curve = settings.curve,
            )
        } else {
            TransitionPlan(
                crossfade = false,
                outMs = settings.fadeOutMs,
                blackMs = settings.blackMs,
                inMs = settings.fadeInMs,
                infoOutMs = settings.fadeOutMs,
                infoInMs = settings.fadeInMs,
                audioOutMs = settings.fadeOutMs,
                curve = settings.curve,
            )
        }

    /**
     * How long before its time is up an item is told to end, so the change finishes when the time
     * does: the whole of a dip up to the fade in, or the crossfade. A crossfade that has to fall back
     * to a dip is a little late.
     */
    fun leadMs(settings: TransitionSettings): Long =
        if (settings.style == TransitionStyle.CROSSFADE) settings.fadeInMs else settings.fadeOutMs + settings.blackMs
}
