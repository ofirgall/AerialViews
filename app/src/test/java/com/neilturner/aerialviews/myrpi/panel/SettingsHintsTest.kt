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
    fun `clock rows dim when the clock is off, and the fade height when the fade is off`() {
        val clock = AppearanceSettings.categories.first { it.id == "clock" }.settings
        val off = PanelState(appearance = mapOf("clock_overlay_size" to "off", "bottom_fade_strength" to "off"))
        assertFalse(off.dimmed(clock[0]))
        assertTrue(clock.drop(1).all { off.dimmed(it) })
        assertTrue(off.dimmed(AppearanceSettings.FADE_HEIGHT))
        assertFalse(off.dimmed(AppearanceSettings.FADE_STRENGTH))
        assertFalse(off.dimmed(AppearanceSettings.TITLE_SIZE))
        val on = PanelState()
        assertTrue(clock.none { on.dimmed(it) })
        assertFalse(on.dimmed(AppearanceSettings.FADE_HEIGHT))
    }
}
