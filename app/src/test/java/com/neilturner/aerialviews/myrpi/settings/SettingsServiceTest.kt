package com.neilturner.aerialviews.myrpi.settings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

private class FakeStore(
    initial: Map<String, Any> = emptyMap(),
) : SettingsStore {
    val all = initial.toMutableMap()
    var commits = 0

    // Like the real store: only what the allow-list names is handed out.
    override fun read(): Map<String, Any> = all.filterKeys { it in SettingsAllowList.byKey }

    override fun commit(values: Map<String, Any>): Boolean {
        commits++
        all.putAll(values)
        return true
    }
}

@DisplayName("Settings over ADB")
internal class SettingsServiceTest {
    private val untouched = mapOf<String, Any>("amazon_videos_enabled" to true, "apple_videos_count" to "20")

    private fun rejected(
        text: String,
        store: FakeStore = FakeStore(untouched),
    ): List<String> {
        val before = store.all.toMap()
        val result = SettingsService(store).write(text)
        assertTrue(result is WriteResult.Rejected, "expected a rejection for: $text")
        assertEquals(before, store.all, "nothing may change")
        assertEquals(0, store.commits)
        return (result as WriteResult.Rejected).errors
    }

    @Test
    fun `reads the export format`() {
        val store =
            FakeStore(
                mapOf(
                    "amazon_videos_enabled" to true,
                    "amazon_videos_scene_type" to setOf("SEA", "NATURE"),
                    "amazon_videos_quality" to "VIDEO_1080_SDR",
                    "pi_photos_url" to "https://photos.example.org/feed:8080/launcher.json",
                ),
            )
        val text = SettingsService(store).read()
        assertTrue("bool_amazon_videos_enabled=true" in text)
        assertTrue("stringset_amazon_videos_scene_type=NATURE|||SEA" in text)
        assertTrue("string_amazon_videos_quality=VIDEO_1080_SDR" in text)
        // Escaped as Properties.store does, so upstream's importer reads it back.
        assertTrue("string_pi_photos_url=https\\://photos.example.org/feed\\:8080/launcher.json" in text)
    }

    @Test
    fun `settings outside the list are never returned`() {
        val store =
            FakeStore(
                mapOf(
                    "samba_password" to "hunter2",
                    "immich_api_key" to "token-123",
                    "webdav_hostname" to "10.0.0.5",
                    "custom_feed_url" to "http://192.0.2.1/feed",
                    "amazon_videos_enabled" to false,
                ),
            )
        val text = SettingsService(store).read()
        assertEquals("bool_amazon_videos_enabled=false\n", text)
        for (secret in listOf("hunter2", "token-123", "10.0.0.5", "192.0.2.1", "password")) {
            assertFalse(secret in text)
        }
    }

    @Test
    fun `values stored with another type are not returned`() {
        val store = FakeStore(mapOf("apple_videos_enabled" to "yes", "apple_videos_count" to 5))
        assertEquals("\n", SettingsService(store).read())
    }

    @Test
    fun `the list holds no secrets`() {
        val bad = Regex("password|token|api_key|hostname|username|share|domain", RegexOption.IGNORE_CASE)
        assertTrue(SettingsAllowList.settings.none { bad.containsMatchIn(it.key) })
        assertTrue(SettingsAllowList.settings.none { it.key.startsWith("samba") || it.key.startsWith("immich") })
    }

    @Test
    fun `saves a valid file in one commit`() {
        val store = FakeStore()
        val text =
            """
            # comment
            bool_amazon_videos_enabled=false
            stringset_apple_videos_scene_type=NATURE|||SEA
            string_apple_videos_quality=VIDEO_4K_SDR
            string_apple_videos_count=20
            bool_pi_photos_enabled=true
            string_pi_photos_url=https\://photos.example.org/launcher.json
            string_description_title_size=42.5
            string_slot_top_right1=CLOCK
            stringset_comm2_videos_scene_type=
            """.trimIndent()
        assertEquals(WriteResult.Saved(9), SettingsService(store).write(text))
        assertEquals(1, store.commits)
        assertEquals(false, store.all["amazon_videos_enabled"])
        assertEquals(setOf("NATURE", "SEA"), store.all["apple_videos_scene_type"])
        assertEquals("https://photos.example.org/launcher.json", store.all["pi_photos_url"])
        assertEquals(emptySet<String>(), store.all["comm2_videos_scene_type"])
    }

    @Test
    fun `what is read can be written back`() {
        val source =
            FakeStore(
                mapOf(
                    "pi_photos_url" to "http://photos.example.org:8080/a b".replace(" ", "%20"),
                    "apple_videos_scene_type" to setOf("CITY", "SEA"),
                ),
            )
        val text = SettingsService(source).read()
        val target = FakeStore()
        assertTrue(SettingsService(target).write(text) is WriteResult.Saved)
        assertEquals(source.all, target.all)
    }

    @Test
    fun `an unknown key changes nothing and is named`() {
        val errors = rejected("bool_amazon_videos_enabled=false\nstring_samba_password=x\n")
        assertEquals(listOf("string_samba_password: unknown setting"), errors)
    }

    @Test
    fun `a key without the right type prefix is rejected`() {
        assertTrue(rejected("string_amazon_videos_enabled=true").single().startsWith("string_amazon_videos_enabled"))
        assertTrue(rejected("amazon_videos_enabled=true").single().startsWith("amazon_videos_enabled"))
    }

    @Test
    fun `a wrong boolean changes nothing`() {
        val errors = rejected("bool_amazon_videos_enabled=yes\nstring_apple_videos_count=5")
        assertEquals(1, errors.size)
        assertTrue(errors.single().startsWith("bool_amazon_videos_enabled:"))
    }

    @Test
    fun `a quality outside the enum is rejected`() {
        assertTrue(rejected("string_apple_videos_quality=VIDEO_8K").single().startsWith("string_apple_videos_quality:"))
        // Amazon has no HDR.
        assertTrue(rejected("string_amazon_videos_quality=VIDEO_4K_HDR").isNotEmpty())
    }

    @Test
    fun `a scene outside the enum is rejected`() {
        assertTrue(rejected("stringset_apple_videos_scene_type=NATURE|||VOLCANO").single().contains("VOLCANO"))
        assertTrue(rejected("stringset_comm2_videos_scene_type=CITY").isNotEmpty())
    }

    @Test
    fun `a count that is not a number is rejected`() {
        assertTrue(rejected("string_apple_videos_count=many").single().startsWith("string_apple_videos_count:"))
        assertTrue(rejected("string_apple_videos_count=-5").isNotEmpty())
        assertTrue(rejected("string_apple_videos_count=").isNotEmpty())
    }

    @Test
    fun `the fades between items take the 50 ms stops from 0 to 2000, and the style and curve their words`() {
        val store = FakeStore()
        val result =
            SettingsService(store).write(
                "string_media_fade_out_duration=300\nstring_media_fade_in_duration=1250\n" +
                    "string_transition_black_ms=100\nstring_transition_style=crossfade\nstring_transition_curve=ease_out",
            )
        assertTrue(result is WriteResult.Saved)
        assertEquals("300", store.all["media_fade_out_duration"])
        assertEquals("1250", store.all["media_fade_in_duration"])
        assertEquals("crossfade", store.all["transition_style"])
        for (bad in listOf("fast", "-1", "2050", "280", "")) {
            assertTrue(rejected("string_media_fade_in_duration=$bad").single().startsWith("string_media_fade_in_duration:"), bad)
        }
    }

    @Test
    fun `up and down can end the screensaver or be ignored, nothing else`() {
        val store = FakeStore()
        assertTrue(SettingsService(store).write("string_button_up_press=EXIT\nstring_button_down_press=IGNORE") is WriteResult.Saved)
        assertEquals("EXIT", store.all["button_up_press"])
        assertTrue(rejected("string_button_up_press=SKIP_NEXT").single().startsWith("string_button_up_press:"))
    }

    @Test
    fun `upstream's bottom gradient can be switched off`() {
        val store = FakeStore()
        assertTrue(SettingsService(store).write("bool_gradient_bottom_show=false") is WriteResult.Saved)
        assertEquals(false, store.all["gradient_bottom_show"])
    }

    @Test
    fun `a malformed url is rejected`() {
        for (url in listOf("not a url", "ftp\\://host/x", "http\\://", "photos.example.org/launcher.json")) {
            assertTrue(rejected("string_pi_photos_url=$url").single().startsWith("string_pi_photos_url:"), url)
        }
    }

    @Test
    fun `an empty url clears the feed`() {
        val store = FakeStore()
        assertTrue(SettingsService(store).write("string_pi_photos_url=").let { it is WriteResult.Saved })
        assertEquals("", store.all["pi_photos_url"])
    }

    @Test
    fun `every bad entry is named`() {
        val errors = rejected("bool_pi_photos_enabled=1\nstring_slot_top_left1=MIDDLE\nbool_nope=true")
        assertEquals(3, errors.size)
    }

    @Test
    fun `check validates without saving`() {
        val store = FakeStore()
        assertEquals(WriteResult.Saved(1), SettingsService(store).check("string_description_text_size=off"))
        assertTrue(SettingsService(store).check("string_description_text_size=huge") is WriteResult.Rejected)
        assertEquals(0, store.commits)
        assertTrue(store.all.isEmpty())
    }

    @Test
    fun `a failed commit is reported`() {
        val store =
            object : SettingsStore {
                override fun read() = emptyMap<String, Any>()

                override fun commit(values: Map<String, Any>) = false
            }
        assertTrue(SettingsService(store).write("bool_description_text_enabled=false") is WriteResult.Rejected)
    }
}

@DisplayName("Settings over ADB: the panel's scenes")
internal class PanelScenesSettingTest {
    @Test
    fun `panel_scenes is allowed with the seven panel scenes`() {
        val store = FakeStore()
        val ok = SettingsService(store).write("stringset_panel_scenes=nature|||sea|||city")
        assertTrue(ok is WriteResult.Saved)
        assertEquals(setOf("nature", "sea", "city"), store.all["panel_scenes"])
        assertEquals(
            setOf("nature", "sea", "beach", "city", "space", "aerial", "abstract"),
            SettingsAllowList.byKey.getValue("panel_scenes").elements,
        )
    }

    @Test
    fun `panel_scenes rejects a scene the panel does not have`() {
        val result = SettingsService(FakeStore()).write("stringset_panel_scenes=nature|||volcano")
        assertTrue(result is WriteResult.Rejected)
    }

    @Test
    fun `the three info sizes are accepted and the old switches are not`() {
        val store = FakeStore()
        val text = "string_description_title_size=off\nstring_description_text_size=18\nstring_description_source_size=12.5"
        assertEquals(WriteResult.Saved(3), SettingsService(store).write(text))
        assertEquals("off", store.all["description_title_size"])
        assertEquals("12.5", store.all["description_source_size"])
        for (old in listOf("m", "soft")) {
            assertTrue(SettingsService(FakeStore()).write("string_description_text_size=$old") is WriteResult.Rejected)
        }
        assertTrue(SettingsService(FakeStore()).write("string_description_shadow=soft") is WriteResult.Rejected)
        assertTrue(SettingsService(FakeStore()).write("string_description_shadow=50") is WriteResult.Saved)
        assertTrue(SettingsService(FakeStore()).write("bool_description_title_enabled=false") is WriteResult.Rejected)
        assertTrue(SettingsService(FakeStore()).write("bool_description_view_enabled=false") is WriteResult.Rejected)
    }
}

@DisplayName("Settings over ADB: the photo sources")
internal class PhotoSourcesSettingTest {
    @Test
    fun `pi_photos_sources_off takes source ids, also ones the app has not seen`() {
        val store = FakeStore()
        val ok = SettingsService(store).write("stringset_pi_photos_sources_off=bing|||nasa|||earth_view|||new_source_2")
        assertTrue(ok is WriteResult.Saved)
        assertEquals(setOf("bing", "nasa", "earth_view", "new_source_2"), store.all["pi_photos_sources_off"])
        assertTrue(SettingsService(store).write("stringset_pi_photos_sources_off=") is WriteResult.Saved)
        assertEquals(emptySet<String>(), store.all["pi_photos_sources_off"])
    }

    @Test
    fun `pi_photos_sources_off rejects anything that is not a plain id`() {
        for (bad in listOf("Bing", "a b", "a-b", "../x", "x".repeat(33), "bing|||BAD", "caf\u00e9")) {
            val result = SettingsService(FakeStore()).write("stringset_pi_photos_sources_off=$bad")
            assertTrue(result is WriteResult.Rejected, bad)
        }
        val max = "x".repeat(32)
        assertTrue(SettingsService(FakeStore()).write("stringset_pi_photos_sources_off=$max") is WriteResult.Saved)
    }
}

@DisplayName("Settings over ADB: the photo subjects")
internal class PhotoSubjectsSettingTest {
    @Test
    fun `pi_photos_subjects_off takes the known subject names`() {
        val store = FakeStore()
        val ok = SettingsService(store).write("stringset_pi_photos_subjects_off=lakes|||earth_from_space|||coast")
        assertTrue(ok is WriteResult.Saved)
        assertEquals(setOf("lakes", "earth_from_space", "coast"), store.all["pi_photos_subjects_off"])
        assertEquals(
            com.neilturner.aerialviews.myrpi.photos.PiPhotoScenes.SUBJECTS
                .toSet(),
            SettingsAllowList.byKey.getValue("pi_photos_subjects_off").elements,
        )
    }

    @Test
    fun `pi_photos_subjects_off rejects a subject the app does not know`() {
        assertTrue(SettingsService(FakeStore()).write("stringset_pi_photos_subjects_off=lakes|||volcano") is WriteResult.Rejected)
    }
}
