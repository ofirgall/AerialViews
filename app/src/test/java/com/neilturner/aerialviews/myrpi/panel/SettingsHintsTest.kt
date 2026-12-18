package com.neilturner.aerialviews.myrpi.panel

import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SettingsHintsTest {
    private fun page(
        category: String,
        row: Int,
        values: Map<String, String> = emptyMap(),
    ) = PanelState(
        open = true,
        page = PanelPage.SETTINGS_PAGE,
        category = AppearanceSettings.categories.indexOfFirst { it.id == category },
        rowMemory = mapOf(AppearanceSettings.categories.indexOfFirst { it.id == category } to row),
        appearance = values,
    )

    @Test
    fun `the list shows the keys`() {
        assertEquals(
            "\u25B2\u25BC choose \u00b7 OK open \u00b7 Back close",
            SettingsHints.of(PanelState(open = true, page = PanelPage.SETTINGS_LIST)),
        )
    }

    @Test
    fun `a page shows the keys`() {
        assertEquals("\u25C0 \u25B6 change \u00b7 Back done", SettingsHints.of(page("info", 0)))
    }

    @Test
    fun `timing rows say what they do`() {
        assertEquals(
            "Photos change every 1 min \u00b7 from the next item",
            SettingsHints.of(page("timing", 0, mapOf("slideshow_speed" to "60"))),
        )
        assertEquals(
            "Videos longer than 2 min move on \u00b7 from the next item",
            SettingsHints.of(page("timing", 1, mapOf("playback_max_video_length" to "120"))),
        )
        assertEquals("Videos play to the end \u00b7 from the next item", SettingsHints.of(page("timing", 1)))
        assertEquals("Videos move on when done \u00b7 from the next item", SettingsHints.of(page("timing", 2)))
        assertEquals(
            "Repeats a video until Right or Left \u00b7 from the next item",
            SettingsHints.of(page("timing", 2, mapOf("loop_until_skipped" to "true"))),
        )
    }

    @Test
    fun `transition rows say what they do now, from the next change`() {
        val next = " \u00b7 from the next change"
        assertEquals("Fades out to black, then in to the next item$next", SettingsHints.of(page("transition", 0)))
        assertEquals("Out to black over 300 ms$next", SettingsHints.of(page("transition", 1)))
        assertEquals("Out to black over 1.25 s$next", SettingsHints.of(page("transition", 1, mapOf("media_fade_out_duration" to "1250"))))
        assertEquals("Each item fades in over 200 ms$next", SettingsHints.of(page("transition", 2)))
        assertEquals("No pause at black$next", SettingsHints.of(page("transition", 3)))
        assertEquals("Holds black for 250 ms$next", SettingsHints.of(page("transition", 3, mapOf("transition_black_ms" to "250"))))
        assertEquals("Linear: the same speed all through$next", SettingsHints.of(page("transition", 4)))
        assertEquals(
            "Ease in-out: slow at the start and the end$next",
            SettingsHints.of(page("transition", 4, mapOf("transition_curve" to "ease_in_out"))),
        )
    }

    @Test
    fun `Try it says what OK does, without a from-the-next suffix`() {
        assertEquals("OK shows the next item with these settings", SettingsHints.of(page("transition", 5)))
    }

    @Test
    fun `transition rows in a crossfade`() {
        val cross = mapOf("transition_style" to "crossfade", "media_fade_in_duration" to "400")
        val next = " \u00b7 from the next change"
        assertEquals("Fades straight into the next item$next", SettingsHints.of(page("transition", 0, cross)))
        assertEquals("Not used in a crossfade$next", SettingsHints.of(page("transition", 1, cross)))
        assertEquals("The crossfade lasts 400 ms$next", SettingsHints.of(page("transition", 2, cross)))
        assertEquals("Not used in a crossfade$next", SettingsHints.of(page("transition", 3, cross)))
    }

    @Test
    fun `clock rows dim when the clock is off, and the fade height when the fade is off`() {
        val clock = AppearanceSettings.categories.first { it.id == "clock" }.settings
        val off = PanelState(appearance = mapOf("clock_overlay_size" to "off", "bottom_fade_strength" to "0"))
        assertFalse(off.dimmed(clock[0]))
        assertTrue(clock.drop(1).all { off.dimmed(it) })
        assertTrue(off.dimmed(AppearanceSettings.FADE_HEIGHT))
        assertFalse(off.dimmed(AppearanceSettings.FADE_STRENGTH))
        assertFalse(off.dimmed(AppearanceSettings.TITLE_SIZE))
        val on = PanelState()
        assertTrue(clock.none { on.dimmed(it) })
        assertFalse(on.dimmed(AppearanceSettings.FADE_HEIGHT))
    }

    @Test
    fun `music rows say what they do`() {
        assertEquals("Shows what a Sonos speaker on the network is playing", SettingsHints.of(page("music", 0)))
        for (row in 1..4) {
            assertEquals("Found automatically; nothing shows while no speaker plays", SettingsHints.of(page("music", row)), "row $row")
        }
    }
}
