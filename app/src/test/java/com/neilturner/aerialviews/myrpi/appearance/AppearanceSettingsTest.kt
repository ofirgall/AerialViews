package com.neilturner.aerialviews.myrpi.appearance

import com.neilturner.aerialviews.myrpi.settings.Kind
import com.neilturner.aerialviews.myrpi.settings.SettingsAllowList
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AppearanceSettingsTest {
    @Test
    fun `stepping stops at both ends`() {
        for (s in AppearanceSettings.stepped) {
            val first = s.choices.first().value
            val last = s.choices.last().value
            assertEquals(first, s.step(first, -1), s.key)
            assertEquals(last, s.step(last, 1), s.key)
            assertEquals(last, s.step(first, 100), s.key)
            assertEquals(first, s.step(last, -100), s.key)
        }
    }

    @Test
    fun `stepping moves one choice and starts from the default when unknown`() {
        val size = AppearanceSettings.TITLE_SIZE
        assertEquals("s", size.step("off", 1))
        assertEquals("l", size.step("m", 1))
        assertEquals("l", size.step("bogus", 1))
        assertEquals("s", size.step(null, -1))
    }

    @Test
    fun `every stepped setting is allowed with exactly its choices`() {
        for (s in AppearanceSettings.stepped) {
            val setting = SettingsAllowList.byKey[s.key] ?: error("${s.key} is not allowed")
            assertEquals(Kind.STRING, setting.kind, s.key)
            val extra = if (s == AppearanceSettings.CLOCK_FORMAT) setOf("DEFAULT") else emptySet()
            for (v in s.values + extra) assertNull(setting.check(v), "${s.key}=$v")
            for (v in listOf("", "bogus", "XL", "-1", "OFF", " m")) {
                if (v !in s.values + extra) assertNotNull(setting.check(v), "${s.key}=$v should be rejected")
            }
        }
    }

    @Test
    fun `clock format also accepts DEFAULT`() {
        val setting = SettingsAllowList.byKey.getValue("clock_format")
        assertNull(setting.check("DEFAULT"))
        assertNull(setting.check("HOUR_12"))
        assertNull(setting.check("HOUR_24"))
        assertNotNull(setting.check("HOUR_36"))
    }

    @Test
    fun `every toggle is an allowed boolean`() {
        for (t in AppearanceSettings.toggles) assertEquals(Kind.BOOL, SettingsAllowList.byKey.getValue(t.key).kind, t.key)
        assertTrue(AppearanceSettings.toggles.any { it.key == "loop_until_skipped" })
    }

    @Test
    fun `the old enabled keys are no longer allowed`() {
        for (k in listOf("description_title_enabled", "description_text_enabled", "description_source_enabled")) {
            assertFalse(k in SettingsAllowList.byKey, k)
        }
        for (k in listOf("description_title_size", "description_text_size", "description_source_size", "description_scene_size")) {
            assertTrue(k in SettingsAllowList.byKey, k)
        }
    }

    @Test
    fun `timing values are the strings upstream stores`() {
        assertNull(SettingsAllowList.byKey.getValue("slideshow_speed").check("30"))
        assertNotNull(SettingsAllowList.byKey.getValue("slideshow_speed").check("31"))
        assertNull(SettingsAllowList.byKey.getValue("playback_max_video_length").check("0"))
        assertNotNull(SettingsAllowList.byKey.getValue("playback_max_video_length").check("45"))
    }
}
