package com.neilturner.aerialviews.myrpi.embed

import android.view.KeyEvent.KEYCODE_BACK
import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
import android.view.KeyEvent.KEYCODE_ENTER
import android.view.KeyEvent.KEYCODE_MENU
import android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
import com.neilturner.aerialviews.myrpi.panel.PanelKeyRouter
import com.neilturner.aerialviews.myrpi.panel.PanelStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ModeKeysTest {
    private var now = 0L
    private val store = PanelStore(clock = { now })
    private val skips = mutableListOf<Boolean>()

    private fun keys(mode: PlaybackMode) = ModeKeys(mode, PanelKeyRouter(store, enabled = true)) { skips.add(it) }

    private fun ModeKeys.press(key: Int) = onKey(true, key)

    private fun ModeKeys.release(key: Int) = onKey(false, key)

    private fun ModeKeys.openPanel() {
        press(KEYCODE_BACK)
        release(KEYCODE_BACK)
        assertTrue(store.isOpen)
    }

    // ---- Behind rows ------------------------------------------------------------------------

    @Test
    fun `behind rows, panel closed - back opens the panel, press and release are used`() {
        val k = keys(PlaybackMode.BEHIND_ROWS)
        assertEquals(KeyResult(true, KeyEffect.PANEL), k.press(KEYCODE_BACK))
        assertTrue(store.isOpen)
        // The release of the Back that opened it must not close it
        assertEquals(KeyResult(true, KeyEffect.PANEL), k.release(KEYCODE_BACK))
        assertTrue(store.isOpen)
    }

    @Test
    fun `behind rows, panel open - back closes it and its release does nothing more`() {
        val k = keys(PlaybackMode.BEHIND_ROWS)
        k.openPanel()
        assertTrue(k.press(KEYCODE_BACK).used)
        assertFalse(store.isOpen)
        assertTrue(k.release(KEYCODE_BACK).used)
        assertFalse(store.isOpen)
    }

    @Test
    fun `behind rows, panel closed - left and right skip once and are used with their release`() {
        val k = keys(PlaybackMode.BEHIND_ROWS)
        assertEquals(KeyResult(true, KeyEffect.PREVIOUS), k.press(KEYCODE_DPAD_LEFT))
        assertEquals(KeyResult(true), k.onKey(true, KEYCODE_DPAD_LEFT, 3)) // held: no more skips
        assertEquals(KeyResult(true), k.release(KEYCODE_DPAD_LEFT))
        assertEquals(KeyResult(true, KeyEffect.NEXT), k.press(KEYCODE_DPAD_RIGHT))
        assertEquals(KeyResult(true), k.release(KEYCODE_DPAD_RIGHT))
        assertEquals(listOf(true, false), skips)
    }

    @Test
    fun `behind rows, panel closed - OK, Enter and Numpad Enter are not used, press and release, so the launcher gets them`() {
        val k = keys(PlaybackMode.BEHIND_ROWS)
        for (key in listOf(KEYCODE_DPAD_CENTER, KEYCODE_ENTER, KEYCODE_NUMPAD_ENTER)) {
            assertEquals(KeyResult(false), k.press(key), "press $key")
            assertEquals(KeyResult(false), k.onKey(true, key, 2), "repeat $key")
            assertEquals(KeyResult(false), k.release(key), "release $key")
        }
        assertTrue(skips.isEmpty())
        assertFalse(store.isOpen)
    }

    @Test
    fun `behind rows - OK pressed before the panel opened has its release left to the launcher, even if the panel is open by then`() {
        val k = keys(PlaybackMode.BEHIND_ROWS)
        assertEquals(KeyResult(false), k.press(KEYCODE_DPAD_CENTER))
        k.openPanel()
        assertEquals(KeyResult(false), k.release(KEYCODE_DPAD_CENTER))
        assertTrue(store.isOpen)
        // The next OK is the panel's again, press and release
        assertTrue(k.press(KEYCODE_DPAD_CENTER).used)
        assertTrue(k.release(KEYCODE_DPAD_CENTER).used)
    }

    @Test
    fun `behind rows - OK pressed with the panel open is the panel's, and its release stays the panel's after it closes`() {
        val k = keys(PlaybackMode.BEHIND_ROWS)
        k.openPanel()
        assertTrue(k.press(KEYCODE_DPAD_CENTER).used)
        now = 10_000 // the panel is left alone and closes
        assertTrue(k.release(KEYCODE_DPAD_CENTER).used)
    }

    @Test
    fun `behind rows, panel closed - up, down and other keys are not used`() {
        val k = keys(PlaybackMode.BEHIND_ROWS)
        for (key in listOf(KEYCODE_DPAD_UP, KEYCODE_DPAD_DOWN, KEYCODE_MENU)) {
            assertEquals(KeyResult(false), k.press(key), "press $key")
            assertEquals(KeyResult(false), k.release(key), "release $key")
        }
        assertFalse(store.isOpen)
        assertTrue(skips.isEmpty())
    }

    @Test
    fun `behind rows, panel open - every key is the panel's and nothing skips`() {
        val k = keys(PlaybackMode.BEHIND_ROWS)
        k.openPanel()
        for (key in listOf(KEYCODE_DPAD_UP, KEYCODE_DPAD_DOWN, KEYCODE_DPAD_LEFT, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_CENTER, KEYCODE_MENU)) {
            if (!store.isOpen) k.openPanel()
            assertTrue(k.press(key).used, "press $key")
            assertTrue(k.release(key).used, "release $key")
        }
        assertTrue(skips.isEmpty())
    }

    @Test
    fun `behind rows - a skip key held while the panel opens still has its release used`() {
        val k = keys(PlaybackMode.BEHIND_ROWS)
        k.press(KEYCODE_DPAD_RIGHT)
        k.openPanel()
        assertTrue(k.release(KEYCODE_DPAD_RIGHT).used)
    }

    @Test
    fun `behind rows - a stale panel closes and the key acts as a closed-panel key`() {
        val k = keys(PlaybackMode.BEHIND_ROWS)
        k.openPanel()
        now = 10_000
        assertEquals(KeyResult(false), k.press(KEYCODE_DPAD_DOWN)) // the launcher brings the rows back
        assertFalse(store.isOpen)
    }

    // ---- On its own (system screensaver) ----------------------------------------------------

    @Test
    fun `on its own, panel closed - back opens the panel instead of up`() {
        val k = keys(PlaybackMode.ON_ITS_OWN)
        assertEquals(KeyResult(true, KeyEffect.PANEL), k.press(KEYCODE_BACK))
        assertTrue(store.isOpen)
        assertTrue(k.release(KEYCODE_BACK).used)
        assertTrue(store.isOpen)
    }

    @Test
    fun `on its own, panel open - back closes it`() {
        val k = keys(PlaybackMode.ON_ITS_OWN)
        k.openPanel()
        assertTrue(k.press(KEYCODE_BACK).used)
        assertFalse(store.isOpen)
        assertTrue(k.release(KEYCODE_BACK).used)
    }

    @Test
    fun `on its own, panel closed - up never opens the panel, and up, down, left, right, OK pass on`() {
        val k = keys(PlaybackMode.ON_ITS_OWN)
        for (key in listOf(KEYCODE_DPAD_UP, KEYCODE_DPAD_DOWN, KEYCODE_DPAD_LEFT, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_CENTER)) {
            assertEquals(KeyResult(false), k.press(key), "press $key")
            assertEquals(KeyResult(false), k.release(key), "release $key")
        }
        assertFalse(store.isOpen)
        // InputHelper does the skipping and ending in this mode, not us
        assertTrue(skips.isEmpty())
    }

    @Test
    fun `on its own, panel open - every key is the panel's`() {
        val k = keys(PlaybackMode.ON_ITS_OWN)
        k.openPanel()
        for (key in listOf(KEYCODE_DPAD_UP, KEYCODE_DPAD_DOWN, KEYCODE_DPAD_LEFT, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_CENTER)) {
            if (!store.isOpen) k.openPanel()
            assertTrue(k.press(key).used, "press $key")
            assertTrue(k.release(key).used, "release $key")
        }
    }
}
