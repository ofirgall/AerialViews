package com.neilturner.aerialviews.myrpi.transition

import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.appearance.AppearanceStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TransitionTest {
    private class MapStore(
        private val strings: Map<String, String> = emptyMap(),
    ) : AppearanceStore {
        override fun get(setting: AppearanceSettings.Stepped) = strings[setting.key] ?: setting.default

        override fun set(
            setting: AppearanceSettings.Stepped,
            value: String,
        ) = Unit

        override fun get(setting: AppearanceSettings.Toggle) = setting.default

        override fun set(
            setting: AppearanceSettings.Toggle,
            value: Boolean,
        ) = Unit
    }

    private fun settings(vararg pairs: Pair<String, String>) = TransitionSettings.read(MapStore(mapOf(*pairs)))

    private val crossfade = arrayOf("transition_style" to "crossfade")

    @Test
    fun `the defaults are a dip of 300 and 200 ms with no pause and a linear curve`() {
        val s = settings()
        assertEquals(TransitionSettings(TransitionStyle.DIP, 300, 200, 0, TransitionCurve.LINEAR), s)
        val plan = Transition.plan(s, nextReady = true)
        assertFalse(plan.crossfade)
        assertEquals(300, plan.outMs)
        assertEquals(0, plan.blackMs)
        assertEquals(200, plan.inMs)
    }

    @Test
    fun `the settings are read from the store each time`() {
        val s =
            settings(
                "media_fade_out_duration" to "1250",
                "media_fade_in_duration" to "50",
                "transition_black_ms" to "400",
                "transition_curve" to "emphasized",
            )
        assertEquals(TransitionSettings(TransitionStyle.DIP, 1250, 50, 400, TransitionCurve.EMPHASIZED), s)
    }

    @Test
    fun `unknown words fall back to a linear dip`() {
        val s = settings("transition_style" to "wipe", "transition_curve" to "bouncy")
        assertEquals(TransitionStyle.DIP, s.style)
        assertEquals(TransitionCurve.LINEAR, s.curve)
    }

    @Test
    fun `a dip uses the fade out, the black pause and the fade in, and the info fades with them`() {
        val plan =
            Transition.plan(
                settings(
                    "media_fade_out_duration" to "500",
                    "media_fade_in_duration" to "250",
                    "transition_black_ms" to "100",
                ),
                true,
            )
        assertFalse(plan.crossfade)
        assertEquals(500, plan.outMs)
        assertEquals(100, plan.blackMs)
        assertEquals(250, plan.inMs)
        assertEquals(500, plan.infoOutMs)
        assertEquals(250, plan.infoInMs)
        assertEquals(500, plan.audioOutMs)
    }

    @Test
    fun `a crossfade of a ready item has no black and lasts the fade in time`() {
        val plan =
            Transition.plan(
                settings(
                    *crossfade,
                    "media_fade_in_duration" to "600",
                    "media_fade_out_duration" to "900",
                    "transition_black_ms" to "300",
                ),
                true,
            )
        assertTrue(plan.crossfade)
        assertEquals(0, plan.outMs)
        assertEquals(0, plan.blackMs)
        assertEquals(600, plan.inMs)
        assertEquals(600, plan.audioOutMs)
    }

    @Test
    fun `in a crossfade the info leaves in the first half and returns in the second`() {
        val plan = Transition.plan(settings(*crossfade, "media_fade_in_duration" to "650"), true)
        assertEquals(325, plan.infoOutMs)
        assertEquals(325, plan.infoInMs)
        val odd = Transition.plan(settings(*crossfade, "media_fade_in_duration" to "50"), true)
        assertEquals(50, odd.infoOutMs + odd.infoInMs)
    }

    @Test
    fun `a crossfade falls back to the dip when the next item is not ready`() {
        val plan = Transition.plan(settings(*crossfade), nextReady = false)
        assertFalse(plan.crossfade)
        assertEquals(300, plan.outMs)
        assertEquals(200, plan.inMs)
    }

    @Test
    fun `a crossfade falls back to the dip for the item just left coming back`() {
        val plan = Transition.plan(settings(*crossfade), nextReady = true, freshItem = false)
        assertFalse(plan.crossfade)
    }

    @Test
    fun `a dip style never crossfades, ready or not`() {
        assertFalse(Transition.plan(settings(), true, true).crossfade)
        assertFalse(Transition.plan(settings(), false, true).crossfade)
    }

    @Test
    fun `the fade in of a zero crossfade is zero`() {
        val plan = Transition.plan(settings(*crossfade, "media_fade_in_duration" to "0"), true)
        assertTrue(plan.crossfade)
        assertEquals(0, plan.inMs)
        assertEquals(0, plan.infoOutMs)
        assertEquals(0, plan.infoInMs)
    }

    @Test
    fun `an item is told to end early enough for the change to finish with its time`() {
        assertEquals(300, Transition.leadMs(settings()))
        assertEquals(500, Transition.leadMs(settings("transition_black_ms" to "200")))
        assertEquals(200, Transition.leadMs(settings(*crossfade)))
        assertEquals(1000, Transition.leadMs(settings(*crossfade, "media_fade_in_duration" to "1000")))
    }

    @Test
    fun `curves map to Material's cubic Beziers, linear being none`() {
        assertNull(TransitionCurve.LINEAR.bezier(true))
        assertNull(TransitionCurve.LINEAR.bezier(false))
        assertEquals(Bezier(0.2f, 0f, 0f, 1f), TransitionCurve.EASE_IN_OUT.bezier(true))
        assertEquals(Bezier(0.2f, 0f, 0f, 1f), TransitionCurve.EASE_IN_OUT.bezier(false))
        assertEquals(Bezier(0f, 0f, 0.2f, 1f), TransitionCurve.EASE_OUT.bezier(true))
        assertEquals(Bezier(0.4f, 0f, 1f, 1f), TransitionCurve.EASE_OUT.bezier(false))
        assertEquals(Bezier(0.05f, 0.7f, 0.1f, 1f), TransitionCurve.EMPHASIZED.bezier(true))
        assertEquals(Bezier(0.3f, 0f, 0.8f, 0.15f), TransitionCurve.EMPHASIZED.bezier(false))
    }

    @Test
    fun `every curve on the page is a curve here, with the same word`() {
        assertEquals(AppearanceSettings.TRANSITION_CURVE.values, TransitionCurve.entries.map { it.value }.toSet())
        assertEquals(AppearanceSettings.TRANSITION_STYLE.values, TransitionStyle.entries.map { it.value }.toSet())
    }

    @Test
    fun `video to video crossfades through a still, every other pair fades a view`() {
        val s = settings(*crossfade)
        assertEquals(ChangeMethod.CROSSFADE_STILL, Transition.method(s, MediaKind.VIDEO, MediaKind.VIDEO))
        assertEquals(ChangeMethod.CROSSFADE, Transition.method(s, MediaKind.VIDEO, MediaKind.PHOTO))
        assertEquals(ChangeMethod.CROSSFADE, Transition.method(s, MediaKind.PHOTO, MediaKind.VIDEO))
        assertEquals(ChangeMethod.CROSSFADE, Transition.method(s, MediaKind.PHOTO, MediaKind.PHOTO))
    }

    @Test
    fun `the dip style, nothing shown yet, nothing ready or the same item back are a dip`() {
        assertEquals(ChangeMethod.DIP, Transition.method(settings(), MediaKind.VIDEO, MediaKind.VIDEO))
        val s = settings(*crossfade)
        assertEquals(ChangeMethod.DIP, Transition.method(s, null, MediaKind.VIDEO))
        assertEquals(ChangeMethod.DIP, Transition.method(s, MediaKind.VIDEO, MediaKind.VIDEO, nextReady = false))
        assertEquals(ChangeMethod.DIP, Transition.method(s, MediaKind.VIDEO, MediaKind.VIDEO, freshItem = false))
    }

    @Test
    fun `a still is used when the copy worked within 500 ms`() {
        assertTrue(Transition.stillUsable(copied = true, elapsedMs = 430))
        assertTrue(Transition.stillUsable(copied = true, elapsedMs = 500))
        assertFalse(Transition.stillUsable(copied = true, elapsedMs = 501))
        assertFalse(Transition.stillUsable(copied = false, elapsedMs = 10))
    }

    @Test
    fun `the still is at most Full HD and keeps the shape`() {
        assertEquals(1920 to 1080, Transition.stillSize(1920, 1080))
        assertEquals(1280 to 720, Transition.stillSize(1280, 720))
        assertEquals(1920 to 1080, Transition.stillSize(3840, 2160))
        assertEquals(1440 to 1080, Transition.stillSize(2880, 2160))
        assertEquals(0 to 0, Transition.stillSize(0, 100))
    }
}
