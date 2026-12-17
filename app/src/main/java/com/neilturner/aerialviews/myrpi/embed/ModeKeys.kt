package com.neilturner.aerialviews.myrpi.embed

import android.view.KeyEvent
import com.neilturner.aerialviews.myrpi.panel.PanelKeyRouter

/** What a button did, besides what the panel did with it. */
enum class KeyEffect { NONE, PANEL, PREVIOUS, NEXT }

/**
 * [used]: the button was ours, so nobody else acts on it (the launcher, or the screensaver's own
 * handling). [effect]: what we did.
 */
data class KeyResult(
    val used: Boolean,
    val effect: KeyEffect = KeyEffect.NONE,
)

/**
 * The key table from the design, for both modes. Plain values in, a [KeyResult] out; the panel's
 * own rules (open and close, what a held key does) stay in [PanelKeyRouter].
 *
 * - Panel open: every press and release is the panel's, in both modes.
 * - BEHIND_ROWS, panel closed: Back opens the panel, Left/Right go to the previous/next item. OK
 *   (Center, Enter, Numpad Enter), Up, Down and every other key are not used, so the launcher acts
 *   on them: Up, Down and OK bring its rows back.
 * - ON_ITS_OWN, panel closed: Back opens the panel. Everything else is not used and goes to
 *   InputHelper as before (Left/Right as configured, Up/Down end the screensaver).
 *
 * In BEHIND_ROWS both the press and the release arrive. A key taken on press is taken on release
 * too, and a key left to the launcher on press is left to it on release too (even if the panel
 * opened in between), so the launcher never sees half of a pair. Skips happen once, on the first press.
 */
class ModeKeys(
    private val mode: PlaybackMode,
    private val panel: PanelKeyRouter,
    private val skip: (previous: Boolean) -> Unit,
) {
    // Keys whose press we took here (not the panel), so their repeats and release are ours too
    private val held = mutableSetOf<Int>()

    // Keys we told the launcher to act on, so their release goes to it as well
    private val passed = mutableSetOf<Int>()

    fun onKey(
        down: Boolean,
        keyCode: Int,
        repeatCount: Int = 0,
    ): KeyResult {
        if (mode == PlaybackMode.ON_ITS_OWN) {
            return if (panel.onKey(down, keyCode, repeatCount)) KeyResult(true, KeyEffect.PANEL) else KeyResult(false)
        }
        if (panel.onKey(down, keyCode, repeatCount)) {
            // A release of a key the launcher got the press of belongs to the launcher, whatever the panel did meanwhile
            if (!down && passed.remove(keyCode)) return KeyResult(false)
            return KeyResult(true, KeyEffect.PANEL)
        }

        if (!down) {
            passed.remove(keyCode)
            return KeyResult(held.remove(keyCode))
        }
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                held.add(keyCode)
                if (repeatCount > 0) return KeyResult(true)
                val previous = keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                skip(previous)
                KeyResult(true, if (previous) KeyEffect.PREVIOUS else KeyEffect.NEXT)
            }

            else -> {
                passed.add(keyCode)
                KeyResult(false)
            }
        }
    }
}
