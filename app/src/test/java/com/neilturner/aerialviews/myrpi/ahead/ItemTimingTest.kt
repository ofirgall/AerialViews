package com.neilturner.aerialviews.myrpi.ahead

import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.appearance.AppearanceStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

private class MapStore : AppearanceStore {
    val strings = mutableMapOf<String, String>()
    val bools = mutableMapOf<String, Boolean>()

    override fun get(setting: AppearanceSettings.Stepped) = strings[setting.key] ?: setting.default

    override fun set(
        setting: AppearanceSettings.Stepped,
        value: String,
    ) {
        strings[setting.key] = value
    }

    override fun get(setting: AppearanceSettings.Toggle) = bools[setting.key] ?: setting.default

    override fun set(
        setting: AppearanceSettings.Toggle,
        value: Boolean,
    ) {
        bools[setting.key] = value
    }
}

class ItemTimingTest {
    @Test
    @DisplayName("a limit: a longer video ends at the limit, a shorter one at its own end")
    fun limit() {
        assertEquals(30_000, ItemTiming.endMs(durationMs = 90_000, limitMs = 30_000))
        assertEquals(20_000, ItemTiming.endMs(durationMs = 20_000, limitMs = 30_000))
        assertEquals(30_000, ItemTiming.endMs(durationMs = 30_000, limitMs = 30_000))
    }

    @Test
    @DisplayName("no limit: the video plays to its end")
    fun noLimit() {
        assertEquals(0L, ItemTiming.limitMs("0"))
        assertEquals(90_000, ItemTiming.endMs(durationMs = 90_000, limitMs = ItemTiming.limitMs("0")))
    }

    @Test
    @DisplayName("a limit under 10 s is ignored, like upstream; junk means no limit")
    fun smallLimitIgnored() {
        assertEquals(0L, ItemTiming.limitMs("5"))
        assertEquals(0L, ItemTiming.limitMs("9"))
        assertEquals(10_000, ItemTiming.limitMs("10"))
        assertEquals(0L, ItemTiming.limitMs("abc"))
        assertEquals(0L, ItemTiming.limitMs(null))
        assertEquals(0L, ItemTiming.limitMs("-30"))
    }

    @Test
    @DisplayName("an unknown duration stays unknown")
    fun unknownDuration() {
        assertEquals(-1L, ItemTiming.endMs(durationMs = -1, limitMs = 30_000))
    }

    @Test
    @DisplayName("with Loop video a video loops at its end, and a photo still moves on")
    fun loopAction() {
        assertEquals(EndAction.LOOP, ItemTiming.endAction(isVideo = true, loop = true))
        assertEquals(EndAction.FINISH, ItemTiming.endAction(isVideo = true, loop = false))
        assertEquals(EndAction.FINISH, ItemTiming.endAction(isVideo = false, loop = true))
    }

    @Test
    @DisplayName("values are read again at each call, so a change counts from the next item")
    fun readLive() {
        val store = MapStore()
        val timing = ItemTiming(store)
        assertEquals(30_000, timing.photoMs())
        assertEquals(0L, timing.videoLimitMs())
        assertFalse(timing.loopVideo())

        store.set(AppearanceSettings.PHOTO_TIME, "120")
        store.set(AppearanceSettings.VIDEO_LIMIT, "180")
        store.set(AppearanceSettings.LOOP_VIDEO, true)
        assertEquals(120_000, timing.photoMs())
        assertEquals(180_000, timing.videoLimitMs())
        assertTrue(timing.loopVideo())

        store.set(AppearanceSettings.VIDEO_LIMIT, "0")
        assertEquals(0L, timing.videoLimitMs())
    }

    @Test
    fun `a video carries on where it was, unless that is too near its end`() {
        assertEquals(42_000L, ItemTiming.resumeAt(42_000, 0, 120_000))
        assertEquals(42_000L, ItemTiming.resumeAt(42_000, 0, 0)) // end unknown
        assertEquals(0L, ItemTiming.resumeAt(117_000, 0, 120_000)) // 3 s left: from the start
        assertEquals(0L, ItemTiming.resumeAt(0, 0, 120_000))
        assertEquals(0L, ItemTiming.resumeAt(5_000, 10_000, 120_000)) // before a segment's start
    }
}
