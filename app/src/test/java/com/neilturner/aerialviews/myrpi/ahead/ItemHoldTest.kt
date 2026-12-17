package com.neilturner.aerialviews.myrpi.ahead

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemHoldTest {
    @Test
    fun `an end without a hold moves on`() {
        assertTrue(ItemHold().onEnd())
    }

    @Test
    fun `an end while held is kept and release moves on`() {
        val hold = ItemHold().apply { hold() }
        assertFalse(hold.onEnd())
        assertTrue(hold.release())
    }

    @Test
    fun `release without an end does nothing`() {
        val hold = ItemHold().apply { hold() }
        assertFalse(hold.release())
    }

    @Test
    fun `release without a hold does nothing`() {
        assertFalse(ItemHold().release())
    }

    @Test
    fun `a recorded end moves on only once`() {
        val hold = ItemHold().apply { hold() }
        hold.onEnd()
        assertTrue(hold.release())
        assertFalse(hold.release())
        assertTrue(hold.onEnd())
    }

    @Test
    fun `holding twice keeps the recorded end`() {
        val hold = ItemHold().apply { hold() }
        hold.onEnd()
        hold.hold()
        assertTrue(hold.release())
    }

    @Test
    fun `a new item forgets the old end`() {
        val hold = ItemHold().apply { hold() }
        hold.onEnd()
        hold.itemChanged()
        assertFalse(hold.release())
    }
}
