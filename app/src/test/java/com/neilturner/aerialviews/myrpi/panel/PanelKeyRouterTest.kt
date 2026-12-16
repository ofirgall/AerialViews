package com.neilturner.aerialviews.myrpi.panel

import android.view.KeyEvent.KEYCODE_BACK
import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PanelKeyRouterTest {
    private var now = 0L
    private val store = PanelStore(clock = { now })
    private val router = PanelKeyRouter(store, enabled = true)
    private val effects = mutableListOf<PanelEffect>().also { store.effectListener = it::add }

    private fun down(
        key: Int,
        repeat: Int = 0,
    ) = router.onKey(true, key, repeat)

    private fun up(key: Int) = router.onKey(false, key)

    private fun open() {
        down(KEYCODE_DPAD_UP)
        up(KEYCODE_DPAD_UP)
    }

    @Test
    fun `closed keys pass through unchanged`() {
        for (key in listOf(KEYCODE_DPAD_LEFT, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_DOWN, KEYCODE_DPAD_CENTER, KEYCODE_BACK)) {
            assertFalse(down(key), "down $key")
            assertFalse(up(key), "up $key")
        }
        assertFalse(store.isOpen)
    }

    @Test
    fun `disabled router passes everything including up`() {
        router.enabled = false
        assertFalse(down(KEYCODE_DPAD_UP))
        assertFalse(up(KEYCODE_DPAD_UP))
        assertFalse(store.isOpen)
    }

    @Test
    fun `up opens the panel and is consumed with its release`() {
        assertTrue(down(KEYCODE_DPAD_UP))
        assertTrue(store.isOpen)
        assertTrue(up(KEYCODE_DPAD_UP))
        assertTrue(store.isOpen)
        // nothing moved
        assertEquals(PanelLayout.opening, store.state.value.selection)
    }

    @Test
    fun `holding up that opened the panel doesn't move the selection`() {
        down(KEYCODE_DPAD_UP)
        assertTrue(down(KEYCODE_DPAD_UP, 1))
        assertTrue(down(KEYCODE_DPAD_UP, 2))
        up(KEYCODE_DPAD_UP)
        assertEquals(PanelLayout.opening, store.state.value.selection)
        // a new press does move
        down(KEYCODE_DPAD_UP)
        assertEquals(0, store.state.value.selection.row)
    }

    @Test
    fun `while open every key goes to the panel and nothing passes`() {
        open()
        assertTrue(down(KEYCODE_DPAD_RIGHT))
        assertTrue(up(KEYCODE_DPAD_RIGHT))
        assertEquals(1, store.state.value.selection.col)
        assertTrue(down(KEYCODE_DPAD_CENTER))
        assertTrue(up(KEYCODE_DPAD_CENTER))
        assertTrue(effects.any { it is PanelEffect.SourcesChanged })
        assertTrue(down(24)) // volume: swallowed too
        assertTrue(up(24))
    }

    @Test
    fun `back closes only the panel, its release is swallowed, the next back passes`() {
        open()
        assertTrue(down(KEYCODE_BACK))
        assertFalse(store.isOpen)
        assertTrue(up(KEYCODE_BACK))
        assertEquals(listOf(PanelEffect.Close(false, false)), effects)
        // next Back is a normal key again
        assertFalse(down(KEYCODE_BACK))
        assertFalse(up(KEYCODE_BACK))
    }

    @Test
    fun `back repeats after the panel closed are swallowed`() {
        open()
        down(KEYCODE_BACK)
        assertTrue(down(KEYCODE_BACK, 1))
        assertTrue(up(KEYCODE_BACK))
        assertFalse(down(KEYCODE_BACK))
    }

    @Test
    fun `a key held while the panel times out has its release swallowed`() {
        open()
        now = 1_000
        down(KEYCODE_DPAD_RIGHT)
        now = 11_000
        // repeats arrive after the limit: the panel is closed, the key is still the panel's
        assertTrue(down(KEYCODE_DPAD_RIGHT, 5))
        assertFalse(store.isOpen)
        assertTrue(up(KEYCODE_DPAD_RIGHT))
        // then it's normal again
        assertFalse(down(KEYCODE_DPAD_RIGHT))
        assertFalse(up(KEYCODE_DPAD_RIGHT))
    }

    @Test
    fun `a key pressed closed and released while open doesn't reach the screensaver`() {
        assertFalse(down(KEYCODE_DPAD_RIGHT))
        open()
        assertTrue(up(KEYCODE_DPAD_RIGHT))
    }

    @Test
    fun `a stale open panel is closed before a key reaches it`() {
        open()
        now = 10_000
        // Left after 10 s of nothing: the panel closes and the press goes to the screensaver
        assertFalse(down(KEYCODE_DPAD_LEFT))
        assertFalse(store.isOpen)
        assertFalse(up(KEYCODE_DPAD_LEFT))
    }

    @Test
    fun `a key just inside the limit still acts on the panel`() {
        open()
        now = 9_900
        assertTrue(down(KEYCODE_DPAD_RIGHT))
        assertTrue(store.isOpen)
    }

    @Test
    fun `the up press after closing opens it again`() {
        open()
        down(KEYCODE_BACK)
        up(KEYCODE_BACK)
        assertTrue(down(KEYCODE_DPAD_UP))
        assertTrue(store.isOpen)
        assertTrue(up(KEYCODE_DPAD_UP))
    }
}
