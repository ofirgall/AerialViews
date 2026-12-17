package com.neilturner.aerialviews.myrpi.panel

import android.view.KeyEvent

/**
 * Decides who gets each button: the panel or the screensaver's own handling.
 *
 * - Closed: Back opens the panel and is consumed, with its repeats and release. Everything else passes.
 * - Open: every press and release goes to the panel and is consumed. Back closes only the panel.
 * - A key pressed while open keeps being consumed (repeats, release) after the panel closes, so a
 *   Back that closes the panel can't act again with its release.
 *
 * [enabled] stays false until something draws the panel, so Back isn't swallowed for nothing.
 */
class PanelKeyRouter(
    private val store: PanelStore,
    var enabled: Boolean = false,
) {
    // Keys whose press the panel took, and whose release (or repeat) must not reach anyone else
    private val held = mutableSetOf<Int>()

    // The Back that opened the panel; its auto-repeats must not move the selection
    private var openingKey: Int? = null

    /** Returns true when the event is consumed; false when it should go on to the normal handling. */
    fun onKeyEvent(event: KeyEvent): Boolean =
        when (event.action) {
            KeyEvent.ACTION_DOWN -> onKey(true, event.keyCode, event.repeatCount)
            KeyEvent.ACTION_UP -> onKey(false, event.keyCode, 0)
            else -> store.isOpen
        }

    /** Same rules with plain values. */
    fun onKey(
        down: Boolean,
        keyCode: Int,
        repeatCount: Int = 0,
    ): Boolean {
        if (!enabled) return false
        // A panel left alone is closed before it sees a key
        store.tick()

        if (!down) {
            if (keyCode == openingKey) openingKey = null
            if (held.remove(keyCode)) return true
            return store.isOpen
        }

        if (repeatCount == 0) held.remove(keyCode)

        if (store.isOpen) {
            held.add(keyCode)
            if (repeatCount > 0 && keyCode == openingKey) return true
            store.dispatch(PanelEvent.Key(keyCode, store.clock(), repeat = repeatCount > 0))
            return true
        }
        if (keyCode in held) return true // repeat of a key the panel took before it closed
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            held.add(keyCode)
            openingKey = keyCode
            store.dispatch(PanelEvent.Open(store.clock()))
            return true
        }
        return false
    }
}
