package com.neilturner.aerialviews.myrpi.panel

import android.view.KeyEvent.KEYCODE_BACK
import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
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
        down(KEYCODE_BACK)
        up(KEYCODE_BACK)
    }

    @Test
    fun `closed keys pass through unchanged`() {
        for (key in listOf(KEYCODE_DPAD_LEFT, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_UP, KEYCODE_DPAD_DOWN, KEYCODE_DPAD_CENTER)) {
            assertFalse(down(key), "down $key")
            assertFalse(up(key), "up $key")
        }
        assertFalse(store.isOpen)
    }

    @Test
    fun `disabled router passes everything including back`() {
        router.enabled = false
        assertFalse(down(KEYCODE_BACK))
        assertFalse(up(KEYCODE_BACK))
        assertFalse(store.isOpen)
    }

    @Test
    fun `back opens the panel and is consumed with its release`() {
        assertTrue(down(KEYCODE_BACK))
        assertTrue(store.isOpen)
        assertTrue(up(KEYCODE_BACK))
        assertTrue(store.isOpen)
        // nothing moved
        assertEquals(PanelLayout.opening, store.state.value.selection)
    }

    @Test
    fun `holding back that opened the panel keeps it open`() {
        down(KEYCODE_BACK)
        assertTrue(down(KEYCODE_BACK, 1))
        assertTrue(down(KEYCODE_BACK, 2))
        up(KEYCODE_BACK)
        assertTrue(store.isOpen)
        assertEquals(PanelLayout.opening, store.state.value.selection)
        // a new press closes it
        down(KEYCODE_BACK)
        assertFalse(store.isOpen)
    }

    @Test
    fun `up never opens the panel`() {
        assertFalse(down(KEYCODE_DPAD_UP))
        assertFalse(up(KEYCODE_DPAD_UP))
        assertFalse(store.isOpen)
    }

    @Test
    fun `while open every key goes to the panel and nothing passes`() {
        open()
        assertTrue(down(KEYCODE_DPAD_RIGHT))
        assertTrue(up(KEYCODE_DPAD_RIGHT))
        assertEquals(1, store.state.value.selection.col)
        assertTrue(down(KEYCODE_DPAD_CENTER)) // opens Sources
        assertTrue(up(KEYCODE_DPAD_CENTER))
        assertTrue(down(KEYCODE_DPAD_CENTER)) // first card
        assertTrue(up(KEYCODE_DPAD_CENTER))
        assertTrue(effects.any { it is PanelEffect.SourcesChanged })
        assertTrue(down(24)) // volume: swallowed too
        assertTrue(up(24))
    }

    @Test
    fun `back closes only the panel, its release is swallowed, the next back opens it again`() {
        open()
        assertTrue(down(KEYCODE_BACK))
        assertFalse(store.isOpen)
        assertTrue(up(KEYCODE_BACK))
        assertEquals(listOf(PanelEffect.Close(false, false)), effects)
        assertTrue(down(KEYCODE_BACK))
        assertTrue(store.isOpen)
        assertTrue(up(KEYCODE_BACK))
    }

    @Test
    fun `the repeat count reaches the reducer as a repeat flag`() {
        val title = AppearanceSettings.TITLE_SIZE
        open()
        // Settings, the Info page, the Title slider (34 sp)
        for (k in listOf(KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_CENTER, KEYCODE_DPAD_CENTER)) {
            down(k)
            up(k)
        }
        now = 1_000
        down(KEYCODE_DPAD_LEFT) // first press: steps at once
        assertEquals("33.5", store.state.value.stepped(title))
        now = 1_050
        down(KEYCODE_DPAD_LEFT, 1) // repeat 50 ms later: held back
        assertEquals("33.5", store.state.value.stepped(title))
        now = 1_200
        down(KEYCODE_DPAD_LEFT, 2) // repeat 200 ms after the step
        assertEquals("33", store.state.value.stepped(title))
        // A second press 10 ms later is a new press, not a repeat, so it isn't throttled
        up(KEYCODE_DPAD_LEFT)
        now = 1_210
        down(KEYCODE_DPAD_RIGHT)
        assertEquals("33.5", store.state.value.stepped(title))
    }

    @Test
    fun `back repeats after the panel closed are swallowed`() {
        open()
        down(KEYCODE_BACK)
        assertTrue(down(KEYCODE_BACK, 1))
        assertTrue(up(KEYCODE_BACK))
        assertFalse(store.isOpen)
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
    fun `the back press after closing opens it again`() {
        open()
        down(KEYCODE_BACK)
        up(KEYCODE_BACK)
        assertTrue(down(KEYCODE_BACK))
        assertTrue(store.isOpen)
        assertTrue(up(KEYCODE_BACK))
    }
}
