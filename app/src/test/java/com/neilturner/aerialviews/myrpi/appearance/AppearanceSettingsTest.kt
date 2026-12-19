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
        assertEquals("16", size.step("off", 1))
        assertEquals("34.5", size.step("34", 1))
        assertEquals("34.5", size.step("bogus", 1))
        assertEquals("33.5", size.step(null, -1))
    }

    @Test
    fun `every stepped setting is allowed with exactly its choices`() {
        for (s in AppearanceSettings.stepped) {
            val setting = SettingsAllowList.byKey[s.key] ?: error("${s.key} is not allowed")
            assertEquals(Kind.STRING, setting.kind, s.key)
            val extra = if (s == AppearanceSettings.CLOCK_FORMAT) setOf("DEFAULT") else emptySet()
            for (v in s.values + extra) assertNull(setting.check(v), "${s.key}=$v")
            for (v in listOf(
                "",
                "bogus",
                "XL",
                "-1",
                "OFF",
                " m",
                "m",
                "s",
                "l",
                "soft",
                "strong",
                "light",
                "medium",
                "high",
                "low",
                "34.0",
            )) {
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
        assertNull(SettingsAllowList.byKey.getValue("slideshow_speed").check("35"))
        assertNotNull(SettingsAllowList.byKey.getValue("slideshow_speed").check("31"))
        assertNull(SettingsAllowList.byKey.getValue("playback_max_video_length").check("0"))
        assertNull(SettingsAllowList.byKey.getValue("playback_max_video_length").check("40"))
        assertNotNull(SettingsAllowList.byKey.getValue("playback_max_video_length").check("45"))
    }

    private val sliders =
        listOf(
            AppearanceSettings.TITLE_SIZE,
            AppearanceSettings.TEXT_SIZE,
            AppearanceSettings.SOURCE_SIZE,
            AppearanceSettings.SCENE_SIZE,
            AppearanceSettings.INFO_SHADOW,
            AppearanceSettings.INFO_OPACITY,
            AppearanceSettings.CLOCK_SIZE,
            AppearanceSettings.CLOCK_SHADOW,
            AppearanceSettings.CLOCK_OPACITY,
            AppearanceSettings.MUSIC_SIZE,
            AppearanceSettings.MUSIC_OPACITY,
            AppearanceSettings.FADE_STRENGTH,
            AppearanceSettings.FADE_HEIGHT,
            AppearanceSettings.PHOTO_TIME,
            AppearanceSettings.VIDEO_LIMIT,
            AppearanceSettings.FADE_OUT,
            AppearanceSettings.FADE_IN,
            AppearanceSettings.BLACK_PAUSE,
        )

    private val choices =
        listOf(
            AppearanceSettings.TRANSITION_STYLE,
            AppearanceSettings.TRANSITION_CURVE,
            AppearanceSettings.INFO_FONT,
            AppearanceSettings.CLOCK_FONT,
            AppearanceSettings.CLOCK_FORMAT,
            AppearanceSettings.CLOCK_CORNER,
            AppearanceSettings.MUSIC_CORNER,
        )

    @Test
    fun `sizes, shadows, opacities, fade and timing are sliders, fonts, format and corner are choices`() {
        for (s in sliders) assertEquals(AppearanceSettings.Control.SLIDER, s.control, s.key)
        for (s in choices) assertEquals(AppearanceSettings.Control.CHOICE, s.control, s.key)
        assertEquals(AppearanceSettings.stepped.toSet(), (sliders + choices).toSet())
    }

    @Test
    fun `index finds the current value and falls back to the default`() {
        val size = AppearanceSettings.TITLE_SIZE
        assertEquals(0, size.index("off"))
        assertEquals(37, size.index("34"))
        assertEquals(37, size.index("bogus"))
        assertEquals(37, size.index("m"))
        assertEquals(37, size.index(null))
    }

    @Test
    fun `opacity grows to the right and the default stays 100`() {
        for (s in listOf(AppearanceSettings.INFO_OPACITY, AppearanceSettings.CLOCK_OPACITY)) {
            assertEquals((40..100 step 5).map { "$it" }, s.choices.map { it.value })
            assertEquals("85%", s.label("85"))
            assertEquals("100", s.default)
            assertEquals("75", s.step("70", 1))
        }
    }

    @Test
    fun `the clock corners are in screen order`() {
        assertEquals(listOf("top_left", "top_right", "bottom_right"), AppearanceSettings.CLOCK_CORNER.choices.map { it.value })
        assertEquals("top_right", AppearanceSettings.CLOCK_CORNER.default)
    }

    @Test
    fun `sizes start at Off and the video limit ends at No limit`() {
        assertEquals(
            "off",
            AppearanceSettings.TITLE_SIZE.choices
                .first()
                .value,
        )
        assertEquals(
            "Off",
            AppearanceSettings.CLOCK_SIZE.choices
                .first()
                .label,
        )
        assertEquals(
            "0",
            AppearanceSettings.VIDEO_LIMIT.choices
                .last()
                .value,
        )
        assertEquals(
            "No limit",
            AppearanceSettings.VIDEO_LIMIT.choices
                .last()
                .label,
        )
        assertEquals("0", AppearanceSettings.VIDEO_LIMIT.default)
    }

    @Test
    fun `a choice cycles to the next option and wraps`() {
        val corner = AppearanceSettings.CLOCK_CORNER
        assertEquals("top_right", corner.cycle("top_left"))
        assertEquals("bottom_right", corner.cycle("top_right"))
        assertEquals("top_left", corner.cycle("bottom_right"))
        assertEquals("open_sans", AppearanceSettings.INFO_FONT.cycle("google_sans"))
        assertEquals("google_sans", AppearanceSettings.INFO_FONT.cycle("open_sans"))
    }

    @Test
    fun `the categories each fit a page of seven rows, and Advanced filters, which scrolls, is not one`() {
        assertEquals(
            listOf("Info", "Clock", "Music", "Bottom fade", "Timing", "Transition"),
            AppearanceSettings.categories.map { it.title },
        )
        assertEquals("Advanced filters", AppearanceSettings.filtersPage.title)
        for (c in AppearanceSettings.categories.filterNot { it.scrolls }) assertTrue(c.settings.size in 1..7, c.id)
        assertEquals(
            listOf(
                AppearanceSettings.TITLE_SIZE,
                AppearanceSettings.TEXT_SIZE,
                AppearanceSettings.SOURCE_SIZE,
                AppearanceSettings.SCENE_SIZE,
                AppearanceSettings.INFO_SHADOW,
                AppearanceSettings.INFO_FONT,
                AppearanceSettings.INFO_OPACITY,
            ),
            AppearanceSettings.categories[0].settings,
        )
        assertEquals(
            listOf(AppearanceSettings.PHOTO_TIME, AppearanceSettings.VIDEO_LIMIT, AppearanceSettings.LOOP_VIDEO),
            AppearanceSettings.categories[4].settings,
        )
        assertEquals(
            listOf(
                AppearanceSettings.TRANSITION_STYLE,
                AppearanceSettings.FADE_OUT,
                AppearanceSettings.FADE_IN,
                AppearanceSettings.BLACK_PAUSE,
                AppearanceSettings.TRANSITION_CURVE,
                AppearanceSettings.TRY_IT,
            ),
            AppearanceSettings.categories[5].settings,
        )
    }

    @Test
    fun `the fades are sliders in 50 ms stops with clean labels`() {
        val out = AppearanceSettings.FADE_OUT
        assertEquals((0..2000 step 50).map { "$it" }, out.choices.map { it.value })
        assertEquals(41, out.choices.size)
        assertEquals((0..2000 step 50).map { "$it" }, AppearanceSettings.FADE_IN.choices.map { it.value })
        assertEquals((0..1000 step 50).map { "$it" }, AppearanceSettings.BLACK_PAUSE.choices.map { it.value })
        assertEquals(21, AppearanceSettings.BLACK_PAUSE.choices.size)
        assertEquals("300", out.default)
        assertEquals("200", AppearanceSettings.FADE_IN.default)
        assertEquals("0", AppearanceSettings.BLACK_PAUSE.default)
        assertEquals(listOf("0 ms", "50 ms", "100 ms"), out.choices.take(3).map { it.label })
        assertEquals("950 ms", out.label("950"))
        assertEquals("1 s", out.label("1000"))
        assertEquals("1.05 s", out.label("1050"))
        assertEquals("1.25 s", out.label("1250"))
        assertEquals("1.5 s", out.label("1500"))
        assertEquals("2 s", out.label("2000"))
        assertEquals("350", out.step("300", 1))
        assertEquals("2000", out.step("2000", 1))
    }

    @Test
    fun `style and curve are choices with today's look as the defaults`() {
        val style = AppearanceSettings.TRANSITION_STYLE
        assertEquals(listOf("dip", "crossfade"), style.choices.map { it.value })
        assertEquals(listOf("Dip to black", "Crossfade (experimental)"), style.choices.map { it.label })
        assertEquals("dip", style.default)
        val curve = AppearanceSettings.TRANSITION_CURVE
        assertEquals(listOf("linear", "ease_in_out", "ease_out", "emphasized"), curve.choices.map { it.value })
        assertEquals(listOf("Linear", "In-out", "Out", "Strong"), curve.choices.map { it.label })
        assertEquals("linear", curve.default)
        assertEquals(AppearanceSettings.Control.CHOICE, style.control)
        assertEquals(AppearanceSettings.Control.CHOICE, curve.control)
        assertEquals(AppearanceSettings.Control.SLIDER, AppearanceSettings.FADE_OUT.control)
    }

    @Test
    fun `the Transition summary names the style, the times and the curve`() {
        assertEquals("Dip \u00b7 300 / 200 ms \u00b7 Linear", summary("transition"))
        assertEquals(
            "Crossfade \u00b7 200 ms \u00b7 In-out",
            summary("transition", mapOf("transition_style" to "crossfade", "transition_curve" to "ease_in_out")),
        )
        assertEquals(
            "Dip \u00b7 1 s / 1.25 s \u00b7 150 ms black \u00b7 Strong",
            summary(
                "transition",
                mapOf(
                    "media_fade_out_duration" to "1000",
                    "media_fade_in_duration" to "1250",
                    "transition_black_ms" to "150",
                    "transition_curve" to "emphasized",
                ),
            ),
        )
    }

    @Test
    fun `the allow-list takes the Transition keys with their stops only`() {
        for (s in AppearanceSettings.categories[5].settings.filterIsInstance<AppearanceSettings.Stepped>()) {
            val setting = SettingsAllowList.byKey.getValue(s.key)
            for (v in s.values) assertNull(setting.check(v), "${s.key}=$v")
            assertNotNull(setting.check("bogus"), s.key)
        }
        // Not a stop: 280 is what the old fades were
        assertNotNull(SettingsAllowList.byKey.getValue("media_fade_out_duration").check("280"))
        assertNotNull(SettingsAllowList.byKey.getValue("transition_black_ms").check("1050"))
        assertEquals(1, SettingsAllowList.settings.count { it.key == "media_fade_out_duration" })
    }

    private fun summary(
        id: String,
        values: Map<String, String> = emptyMap(),
        loop: Boolean = false,
        toggles: Map<String, Boolean> = emptyMap(),
    ) = AppearanceSettings.summary(
        AppearanceSettings.categories.first { it.id == id },
        { values[it.key] ?: it.default },
        { toggles[it.key] ?: if (it.key == "loop_until_skipped") loop else it.default },
    )

    @Test
    fun `the Transition summary ignores the Try it row`() {
        val category = AppearanceSettings.categories.first { it.id == "transition" }
        assertEquals(AppearanceSettings.TRY_IT, category.settings.last())
        assertEquals(false, summary("transition").contains("Next item"))
    }

    @Test
    fun `summaries are one line from the current values`() {
        assertEquals("18 sp \u00b7 Top right \u00b7 12 hour", summary("clock"))
        assertEquals(
            "22.5 sp \u00b7 Bottom right \u00b7 24 hour",
            summary("clock", mapOf("clock_overlay_size" to "22.5", "clock_overlay_corner" to "bottom_right", "clock_format" to "HOUR_24")),
        )
        assertEquals("Title 34 \u00b7 Description 18", summary("info"))
        assertEquals(
            "Title Off \u00b7 Description 14.5",
            summary(
                "info",
                mapOf(
                    "description_title_size" to "off",
                    "description_text_size" to "14.5",
                ),
            ),
        )
        assertEquals("60% \u00b7 40% high", summary("fade"))
        assertEquals("Photos 30 s \u00b7 Videos No limit", summary("timing"))
        assertEquals(
            "Photos 1 min \u00b7 Videos 5 min \u00b7 Loop",
            summary("timing", mapOf("slideshow_speed" to "60", "playback_max_video_length" to "300"), loop = true),
        )
        assertEquals(
            "Photos 1 min 5 s \u00b7 Videos 50 s",
            summary("timing", mapOf("slideshow_speed" to "65", "playback_max_video_length" to "50")),
        )
    }

    @Test
    fun `a hidden clock and a fade that is off say Off`() {
        assertEquals("Off", summary("clock", mapOf("clock_overlay_size" to "off")))
        assertEquals("Off", summary("fade", mapOf("bottom_fade_strength" to "0")))
    }

    private fun values(s: AppearanceSettings.Stepped) = s.choices.map { it.value }

    @Test
    fun `size stops run in half sp steps with Off first`() {
        val expected =
            listOf(
                Triple(AppearanceSettings.TITLE_SIZE, 16 to 60, 90),
                Triple(AppearanceSettings.TEXT_SIZE, 10 to 32, 46),
                Triple(AppearanceSettings.SOURCE_SIZE, 8 to 24, 34),
                Triple(AppearanceSettings.SCENE_SIZE, 8 to 24, 34),
                Triple(AppearanceSettings.CLOCK_SIZE, 10 to 48, 78),
            )
        for ((s, range, count) in expected) {
            val v = values(s)
            assertEquals(count, v.size, s.key)
            assertEquals(listOf("off", "${range.first}", "${range.first}.5"), v.take(3), s.key)
            assertEquals("${range.second}", v.last(), s.key)
            assertEquals("${range.second - 1}.5", v[v.size - 2], s.key)
            assertEquals(v.size, v.toSet().size, s.key)
            assertTrue(v.none { it.endsWith(".0") }, s.key)
            assertEquals("Off", s.choices.first().label)
        }
        assertEquals(listOf("34", "18", "13", "13", "18"), expected.map { it.first.default })
        assertEquals("34 sp", AppearanceSettings.TITLE_SIZE.label("34"))
        assertEquals("34.5 sp", AppearanceSettings.TITLE_SIZE.label("34.5"))
        assertEquals("Off", AppearanceSettings.TITLE_SIZE.label("off"))
    }

    @Test
    fun `shadow, fade and opacity stops are in fives with their defaults`() {
        for (s in listOf(AppearanceSettings.INFO_SHADOW, AppearanceSettings.CLOCK_SHADOW)) {
            assertEquals(listOf("off") + (5..100 step 5).map { "$it" }, values(s))
            assertEquals(21, s.choices.size)
            assertEquals("50", s.default)
            assertEquals("Off", s.label("off"))
            assertEquals("85%", s.label("85"))
        }
        assertEquals((0..100 step 5).map { "$it" }, values(AppearanceSettings.FADE_STRENGTH))
        assertEquals("Off", AppearanceSettings.FADE_STRENGTH.label("0"))
        assertEquals("5%", AppearanceSettings.FADE_STRENGTH.label("5"))
        assertEquals("60", AppearanceSettings.FADE_STRENGTH.default)
        assertEquals((10..70 step 5).map { "$it" }, values(AppearanceSettings.FADE_HEIGHT))
        assertEquals(13, AppearanceSettings.FADE_HEIGHT.choices.size)
        assertEquals("40", AppearanceSettings.FADE_HEIGHT.default)
        assertEquals(13, AppearanceSettings.INFO_OPACITY.choices.size)
    }

    @Test
    fun `photo time and video limit stops and their labels`() {
        val photo = AppearanceSettings.PHOTO_TIME
        assertEquals((5..300 step 5).map { "$it" }, values(photo))
        assertEquals(60, photo.choices.size)
        assertEquals("30", photo.default)
        assertEquals("5 s", photo.label("5"))
        assertEquals("45 s", photo.label("45"))
        assertEquals("1 min", photo.label("60"))
        assertEquals("1 min 5 s", photo.label("65"))
        assertEquals("5 min", photo.label("300"))
        val video = AppearanceSettings.VIDEO_LIMIT
        assertEquals((10..600 step 10).map { "$it" } + "0", values(video))
        assertEquals(61, video.choices.size)
        assertEquals("0", video.default)
        assertEquals("No limit", video.label("0"))
        assertEquals("1 min 10 s", video.label("70"))
        assertEquals("10 min", video.label("600"))
        assertEquals("600", video.step("0", -1))
    }

    @Test
    fun `every stored timing stop is a whole number of seconds ItemTiming reads`() {
        for (s in listOf(AppearanceSettings.PHOTO_TIME, AppearanceSettings.VIDEO_LIMIT)) {
            for (v in values(s)) assertEquals(v.toLong(), v.toLong(), v)
        }
        assertEquals(
            10_000L,
            com.neilturner.aerialviews.myrpi.ahead.ItemTiming
                .limitMs("10"),
        )
        assertEquals(
            0L,
            com.neilturner.aerialviews.myrpi.ahead.ItemTiming
                .limitMs("0"),
        )
    }

    @Test
    fun `the number format has no trailing zero`() {
        assertEquals("34", AppearanceSettings.num(34.0))
        assertEquals("34.5", AppearanceSettings.num(34.5))
    }

    @Test
    fun `the Music rows, keys and defaults`() {
        val rows = AppearanceSettings.categories.first { it.id == "music" }.settings
        assertEquals(
            listOf("music_show", "music_corner", "music_size", "music_art", "music_opacity"),
            rows.map { (it as? AppearanceSettings.Stepped)?.key ?: (it as AppearanceSettings.Toggle).key },
        )
        assertEquals(true, AppearanceSettings.MUSIC_SHOW.default)
        assertEquals(true, AppearanceSettings.MUSIC_ART.default)
        assertEquals("top_left", AppearanceSettings.MUSIC_CORNER.default)
        assertEquals("16", AppearanceSettings.MUSIC_SIZE.default)
        assertEquals("100", AppearanceSettings.MUSIC_OPACITY.default)
    }

    @Test
    fun `the music corner never offers the info's bottom left`() {
        assertEquals(listOf("top_left", "top_right", "bottom_right"), AppearanceSettings.MUSIC_CORNER.choices.map { it.value })
    }

    @Test
    fun `music size stops are Off then half sp from 10 to 32, and opacity 40 to 100 by 5`() {
        val sizes = AppearanceSettings.MUSIC_SIZE.choices
        assertEquals(listOf("off", "10", "10.5"), sizes.take(3).map { it.value })
        assertEquals("32", sizes.last().value)
        assertEquals("16 sp", AppearanceSettings.MUSIC_SIZE.label("16"))
        assertEquals("Off", AppearanceSettings.MUSIC_SIZE.label("off"))
        assertEquals(46, sizes.size)
        assertEquals(
            listOf("40", "45"),
            AppearanceSettings.MUSIC_OPACITY.choices
                .take(2)
                .map { it.value },
        )
        assertEquals(
            "100",
            AppearanceSettings.MUSIC_OPACITY.choices
                .last()
                .value,
        )
    }

    @Test
    fun `the Music summary`() {
        assertEquals("On \u00b7 Top left \u00b7 16 sp", summary("music"))
        assertEquals(
            "On \u00b7 Bottom right \u00b7 22.5 sp",
            summary("music", mapOf("music_corner" to "bottom_right", "music_size" to "22.5")),
        )
        assertEquals("Off", summary("music", mapOf("music_size" to "off")))
        assertEquals("Off", summary("music", toggles = mapOf("music_show" to false)))
    }

    @Test
    fun `the Music keys are on the ADB allow-list with their values`() {
        for (k in listOf(
            "music_corner",
            "music_size",
            "music_opacity",
        )) {
            assertEquals(Kind.STRING, SettingsAllowList.byKey.getValue(k).kind, k)
        }
        for (k in listOf("music_show", "music_art")) assertEquals(Kind.BOOL, SettingsAllowList.byKey.getValue(k).kind, k)
        val corner = SettingsAllowList.byKey.getValue("music_corner")
        assertNull(corner.check("top_right"))
        assertTrue(corner.check("bottom_left") != null)
        assertNull(SettingsAllowList.byKey.getValue("music_size").check("off"))
        assertTrue(SettingsAllowList.byKey.getValue("music_size").check("9") != null)
    }
}
