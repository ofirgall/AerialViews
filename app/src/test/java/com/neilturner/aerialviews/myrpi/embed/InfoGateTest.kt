package com.neilturner.aerialviews.myrpi.embed

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class InfoGateTest {
    private val events = mutableListOf<Boolean>()

    private fun gate(mode: PlaybackMode) = InfoGate(mode) { events.add(it) }

    @Test
    fun `behind rows - nothing shows until the rows are hidden`() {
        val g = gate(PlaybackMode.BEHIND_ROWS)
        g.start()
        assertFalse(g.visible)
        assertEquals(listOf(false), events)
    }

    @Test
    fun `behind rows - shows when hidden arrives, goes at once when rows come back`() {
        val g = gate(PlaybackMode.BEHIND_ROWS)
        g.start()
        g.setRowsHidden(true)
        assertTrue(g.visible)
        g.setRowsHidden(false)
        assertFalse(g.visible)
        assertEquals(listOf(false, true, false), events)
    }

    @Test
    fun `behind rows - repeated calls change nothing`() {
        val g = gate(PlaybackMode.BEHIND_ROWS)
        g.start()
        g.setRowsHidden(false)
        g.setRowsHidden(true)
        g.setRowsHidden(true)
        g.setRowsHidden(false)
        g.setRowsHidden(false)
        assertEquals(listOf(false, true, false), events)
    }

    @Test
    fun `on its own - always visible and the launcher's calls are ignored`() {
        val g = gate(PlaybackMode.ON_ITS_OWN)
        g.start()
        g.setRowsHidden(false)
        g.setRowsHidden(true)
        assertTrue(g.visible)
        assertEquals(listOf(true), events)
    }
}
