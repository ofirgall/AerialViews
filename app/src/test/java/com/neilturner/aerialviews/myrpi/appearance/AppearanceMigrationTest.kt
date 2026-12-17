package com.neilturner.aerialviews.myrpi.appearance

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AppearanceMigrationTest {
    private class FakeStore(
        initial: Map<String, Any> = emptyMap(),
    ) : AppearanceMigrationStore {
        val values = initial.toMutableMap()
        var commits = 0

        override fun getBoolean(key: String) = values[key] as? Boolean

        override fun hasKey(key: String) = key in values

        override fun getString(key: String) = values[key] as? String

        override fun apply(
            puts: Map<String, String>,
            removes: Set<String>,
        ) {
            commits++
            values.putAll(puts)
            removes.forEach { values.remove(it) }
        }
    }

    private val title = "description_title_enabled"
    private val text = "description_text_enabled"
    private val source = "description_source_enabled"

    @Test
    fun `false becomes off, true becomes m, and the old keys go`() {
        val store = FakeStore(mapOf(title to false, text to true, source to false))
        AppearanceMigration.run(store)
        assertEquals("off", store.values["description_title_size"])
        assertEquals("18", store.values["description_text_size"])
        assertEquals("off", store.values["description_source_size"])
        assertFalse(title in store.values || text in store.values || source in store.values)
    }

    @Test
    fun `a missing old key leaves the size unset so it defaults to m`() {
        val store = FakeStore(mapOf(title to false))
        AppearanceMigration.run(store)
        assertEquals("off", store.values["description_title_size"])
        assertNull(store.values["description_text_size"])
        assertNull(store.values["description_source_size"])
    }

    @Test
    fun `runs once - a second run changes nothing`() {
        val store = FakeStore(mapOf(title to false, text to true, source to true))
        AppearanceMigration.run(store)
        val after = store.values.toMap()
        AppearanceMigration.run(store)
        assertEquals(after, store.values)
        assertEquals(2, store.commits)
    }

    @Test
    fun `nothing to migrate writes nothing`() {
        val store = FakeStore(mapOf("description_title_size" to "42.5"))
        AppearanceMigration.run(store)
        assertEquals(0, store.commits)
        assertEquals("42.5", store.values["description_title_size"])
    }

    @Test
    fun `a size that is already set is not overwritten`() {
        val store = FakeStore(mapOf(title to false, "description_title_size" to "l"))
        AppearanceMigration.run(store)
        assertEquals("42.5", store.values["description_title_size"])
        assertFalse(title in store.values)
    }

    private fun migrate(vararg pairs: Pair<String, String>): Map<String, Any> {
        val store = FakeStore(pairs.toMap())
        AppearanceMigration.run(store)
        return store.values
    }

    @Test
    fun `sizes become 0_8, 1 and 1_25 times the base, to the nearest half sp`() {
        val bases =
            mapOf(
                "description_title_size" to Triple("27", "34", "42.5"),
                "description_text_size" to Triple("14.5", "18", "22.5"),
                "description_source_size" to Triple("10.5", "13", "16.5"),
                "description_scene_size" to Triple("10.5", "13", "16.5"),
                "clock_overlay_size" to Triple("14.5", "18", "22.5"),
            )
        for ((key, t) in bases) {
            assertEquals(t.first, migrate(key to "s")[key], key)
            assertEquals(t.second, migrate(key to "m")[key], key)
            assertEquals(t.third, migrate(key to "l")[key], key)
            assertEquals("off", migrate(key to "off")[key], key)
        }
    }

    @Test
    fun `shadows, fades and heights take the matching percentage`() {
        for (key in listOf("description_shadow", "clock_overlay_shadow")) {
            assertEquals("50", migrate(key to "soft")[key])
            assertEquals("100", migrate(key to "strong")[key])
            assertEquals("off", migrate(key to "off")[key])
        }
        val fade = "bottom_fade_strength"
        assertEquals("0", migrate(fade to "off")[fade])
        assertEquals("35", migrate(fade to "light")[fade])
        assertEquals("60", migrate(fade to "medium")[fade])
        assertEquals("85", migrate(fade to "strong")[fade])
        val height = "bottom_fade_height"
        assertEquals("25", migrate(height to "low")[height])
        assertEquals("40", migrate(height to "medium")[height])
        assertEquals("55", migrate(height to "high")[height])
    }

    @Test
    fun `times snap to the nearest stop and no limit stays`() {
        assertEquals("30", migrate("slideshow_speed" to "30")["slideshow_speed"])
        assertEquals("5", migrate("slideshow_speed" to "7")["slideshow_speed"])
        assertEquals("10", migrate("slideshow_speed" to "8")["slideshow_speed"])
        assertEquals("15", migrate("slideshow_speed" to "13")["slideshow_speed"])
        assertEquals("300", migrate("slideshow_speed" to "900")["slideshow_speed"])
        assertEquals("0", migrate("playback_max_video_length" to "0")["playback_max_video_length"])
        assertEquals("30", migrate("playback_max_video_length" to "30")["playback_max_video_length"])
        assertEquals("10", migrate("playback_max_video_length" to "4")["playback_max_video_length"])
        assertEquals("20", migrate("playback_max_video_length" to "15")["playback_max_video_length"])
        assertEquals("abc", migrate("slideshow_speed" to "abc")["slideshow_speed"])
    }

    @Test
    fun `media fades snap to the nearest 50 ms stop, ties up, and stops stay`() {
        val out = "media_fade_out_duration"
        val into = "media_fade_in_duration"
        assertEquals("300", migrate(out to "280")[out])
        assertEquals("200", migrate(into to "210")[into])
        assertEquals("800", migrate(out to "800")[out])
        assertEquals("600", migrate(into to "600")[into])
        assertEquals("300", migrate(out to "275")[out])
        assertEquals("250", migrate(out to "274")[out])
        assertEquals("0", migrate(into to "0")[into])
        assertEquals("2000", migrate(out to "3000")[out])
        assertEquals("fast", migrate(out to "fast")[out])
        assertEquals("1000", migrate("transition_black_ms" to "1200")["transition_black_ms"])
    }

    @Test
    fun `a migrated fade is not touched again`() {
        val store = FakeStore(mapOf("media_fade_out_duration" to "280", "media_fade_in_duration" to "210"))
        AppearanceMigration.run(store)
        assertEquals(1, store.commits)
        AppearanceMigration.run(store)
        assertEquals(1, store.commits)
        assertEquals("300", store.values["media_fade_out_duration"])
    }

    @Test
    fun `opacity and values on a stop are left alone, and a second run changes nothing`() {
        val before =
            mapOf(
                "description_opacity" to "85",
                "description_title_size" to "34.5",
                "bottom_fade_strength" to "35",
                "description_shadow" to "off",
            )
        val store = FakeStore(before)
        AppearanceMigration.run(store)
        assertEquals(before, store.values)
        assertEquals(0, store.commits)
        val old = FakeStore(mapOf("description_title_size" to "l", "description_shadow" to "strong", "bottom_fade_height" to "high"))
        AppearanceMigration.run(old)
        val after = old.values.toMap()
        AppearanceMigration.run(old)
        assertEquals(after, old.values)
        assertEquals(1, old.commits)
    }

    @Test
    fun `every migrated value is one of the setting's stops`() {
        val words = listOf("off", "s", "m", "l", "soft", "strong", "light", "medium", "high", "low")
        for (setting in AppearanceSettings.stepped) {
            for (w in words) {
                val out = AppearanceMigration.convert(setting, w) ?: continue
                assertTrue(out in setting.values, "${setting.key}: $w -> $out")
            }
        }
    }
}
