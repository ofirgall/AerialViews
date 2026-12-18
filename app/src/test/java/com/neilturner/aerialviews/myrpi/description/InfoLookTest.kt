package com.neilturner.aerialviews.myrpi.description

import com.neilturner.aerialviews.models.enums.SceneType
import com.neilturner.aerialviews.myrpi.appearance.AppearanceMigration
import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.photos.PiPhoto
import com.neilturner.aerialviews.myrpi.photos.PiPhotoScenes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class InfoLookTest {
    @Test
    fun `the default sizes are the old Medium`() {
        assertEquals(34f, InfoLook.sizeSp(AppearanceSettings.TITLE_SIZE.default))
        assertEquals(18f, InfoLook.sizeSp(AppearanceSettings.TEXT_SIZE.default))
        assertEquals(13f, InfoLook.sizeSp(AppearanceSettings.SOURCE_SIZE.default))
        assertEquals(13f, InfoLook.sizeSp(AppearanceSettings.SCENE_SIZE.default))
        assertEquals(18f, InfoLook.sizeSp(AppearanceSettings.CLOCK_SIZE.default))
    }

    @Test
    fun `a stored size is its sp, and off or nonsense is zero`() {
        assertEquals(34.5f, InfoLook.sizeSp("34.5"))
        assertEquals(0f, InfoLook.sizeSp("off"))
        assertEquals(0f, InfoLook.sizeSp("m"))
        assertEquals(0f, InfoLook.sizeSp("-3"))
    }

    @Test
    fun `shadow is off, or alpha 0_4 plus half s and radius 16 s`() {
        assertNull(InfoLook.shadow("off"))
        val soft = InfoLook.shadow("50")!!
        assertEquals(0.65f, soft.alpha, 1e-6f)
        assertEquals(8f, soft.radius, 1e-6f)
        assertEquals(2f, soft.dy)
        val strong = InfoLook.shadow("100")!!
        assertEquals(0.9f, strong.alpha, 1e-6f)
        assertEquals(16f, strong.radius, 1e-6f)
        val faint = InfoLook.shadow("5")!!
        assertEquals(0.425f, faint.alpha, 1e-6f)
        assertEquals(0.8f, faint.radius, 1e-6f)
        val a = (5..100 step 5).map { InfoLook.shadow("$it")!!.alpha }
        assertEquals(a.sorted(), a)
        assertEquals(soft.alpha, InfoLook.shadow("unknown")!!.alpha, 1e-6f)
    }

    @Test
    fun `fade height is the stored percentage`() {
        assertEquals(0.25f, InfoLook.fadeHeightFraction("25"))
        assertEquals(0.40f, InfoLook.fadeHeightFraction("40"))
        assertEquals(0.55f, InfoLook.fadeHeightFraction("55"))
        assertEquals(0.40f, InfoLook.fadeHeightFraction("medium"))
    }

    @Test
    fun `fade strength is the stored percentage and 0 draws nothing`() {
        assertEquals(0f, InfoLook.fadeStrengthAlpha("0"))
        assertEquals(0.35f, InfoLook.fadeStrengthAlpha("35"))
        assertEquals(0.6f, InfoLook.fadeStrengthAlpha("60"))
        assertEquals(0.85f, InfoLook.fadeStrengthAlpha("85"))
        assertEquals(1f, InfoLook.fadeStrengthAlpha("100"))
        assertEquals(0.6f, InfoLook.fadeStrengthAlpha("bogus"))
    }

    private fun migrated(
        s: AppearanceSettings.Stepped,
        old: String,
    ) = AppearanceMigration.convert(s, old)!!

    @Test
    fun `migrated shadows draw what Soft and Strong drew`() {
        for (s in listOf(AppearanceSettings.INFO_SHADOW, AppearanceSettings.CLOCK_SHADOW)) {
            val soft = InfoLook.shadow(migrated(s, "soft"))!!
            assertEquals(0.65f, soft.alpha, 1e-6f)
            assertEquals(8f, soft.radius, 1e-6f)
            assertEquals(2f, soft.dy)
            val strong = InfoLook.shadow(migrated(s, "strong"))!!
            assertEquals(0.9f, strong.alpha, 1e-6f)
            assertEquals(16f, strong.radius, 1e-6f)
            assertEquals(2f, strong.dy)
        }
    }

    @Test
    fun `migrated fades draw what the old words drew`() {
        val oldAlpha = mapOf("off" to 0f, "light" to 0.35f, "medium" to 0.6f, "strong" to 0.85f)
        for ((word, alpha) in oldAlpha) {
            assertEquals(alpha, InfoLook.fadeStrengthAlpha(migrated(AppearanceSettings.FADE_STRENGTH, word)), 1e-6f, word)
        }
        val oldHeight = mapOf("low" to 0.25f, "medium" to 0.4f, "high" to 0.55f)
        for ((word, f) in oldHeight) {
            assertEquals(f, InfoLook.fadeHeightFraction(migrated(AppearanceSettings.FADE_HEIGHT, word)), 1e-6f, word)
        }
    }

    @Test
    fun `a clock in the bottom right narrows the info so they never meet`() {
        val screen = 960f
        val normal = screen * 0.6f
        assertEquals(normal, InfoLook.infoMaxWidthDp(screen, "top_right", 22.5f))
        assertEquals(normal, InfoLook.infoMaxWidthDp(screen, "top_left", 22.5f))
        assertEquals(normal, InfoLook.infoMaxWidthDp(screen, "bottom_right", 0f))
        for (sp in listOf(14.5f, 18f, 22.5f, 48f)) {
            val info = InfoLook.infoMaxWidthDp(screen, "bottom_right", sp)
            val infoEnd = InfoLook.START_PADDING_DP + info
            val clockStart = screen - InfoLook.END_PADDING_DP - InfoLook.clockWidthDp(sp)
            assertTrue(infoEnd + InfoLook.CLOCK_GAP_DP <= clockStart + 0.001f, "$sp: info ends at $infoEnd, clock starts at $clockStart")
            assertTrue(info <= normal)
        }
        // On a narrow screen the info really does give way
        assertTrue(InfoLook.infoMaxWidthDp(400f, "bottom_right", 22.5f) < 400f * 0.6f)
    }

    @Test
    fun `long text is cut at a word at every size`() {
        val long = "word ".repeat(60).trim()
        val base = InfoLook.DESCRIPTION_SP
        for (sp in listOf(14.5f, 18f, 22.5f, 32f)) {
            val out = InfoLook.fit(long, DescriptionModel.MAX_DESCRIPTION, sp, base)
            assertTrue(out.length <= InfoLook.maxChars(DescriptionModel.MAX_DESCRIPTION, sp, base), "$sp ${out.length}")
            assertTrue(out.endsWith("…"))
            assertTrue(out.removeSuffix("…").endsWith("word"), "cut at a word: $out")
        }
        assertTrue(InfoLook.maxChars(64, 22.5f, base) < InfoLook.maxChars(64, 18f, base))
        assertEquals(64, InfoLook.maxChars(64, 14.5f, base))
        assertEquals(51, InfoLook.maxChars(64, 22.5f, base))
        assertEquals("short", InfoLook.fit("short", 64, 22.5f, base))
    }

    @Test
    fun `fade times come from the stored text or fall back`() {
        assertEquals(280L, InfoLook.fadeMillis("280", 999))
        assertEquals(0L, InfoLook.fadeMillis("0", 999))
        assertEquals(210L, InfoLook.fadeMillis(null, 210))
        assertEquals(210L, InfoLook.fadeMillis("abc", 210))
        assertEquals(210L, InfoLook.fadeMillis("-5", 210))
    }

    @Test
    fun `the source and the scene share a line with a dot between them`() {
        val line = InfoLook.sourceLine("Apple", "Aerial", 13f, 16.5f)
        assertEquals(listOf("Apple", " · ", "Aerial"), line.map { it.text })
        assertEquals(listOf(13f, 13f, 16.5f), line.map { it.sp })
    }

    @Test
    fun `a part that is off or empty takes the dot with it`() {
        assertEquals(listOf("Apple"), InfoLook.sourceLine("Apple", "Aerial", 13f, 0f).map { it.text })
        assertEquals(listOf("Aerial"), InfoLook.sourceLine("Apple", "Aerial", 0f, 10.5f).map { it.text })
        assertEquals(listOf("Apple"), InfoLook.sourceLine("Apple", "", 13f, 13f).map { it.text })
        assertTrue(InfoLook.sourceLine("", "", 13f, 13f).isEmpty())
    }

    @Test
    fun `opacity is a share of fully opaque`() {
        assertEquals(1f, InfoLook.opacity("100"))
        assertEquals(0.55f, InfoLook.opacity("55"))
        assertEquals(1f, InfoLook.opacity("nonsense"))
        assertEquals(1f, InfoLook.opacity("0"))
    }

    @Test
    fun `a photo's scene comes from its subjects`() {
        assertEquals(SceneType.NATURE, PiPhotoScenes.sceneTypeOf(PiPhoto(subjects = listOf("Mountains"))))
        assertEquals(SceneType.SEA, PiPhotoScenes.sceneTypeOf(PiPhoto(subjects = listOf("coast"))))
        assertEquals(SceneType.SPACE, PiPhotoScenes.sceneTypeOf(PiPhoto(subjects = listOf("earth from space"))))
        assertEquals(SceneType.UNKNOWN, PiPhotoScenes.sceneTypeOf(PiPhoto(subjects = listOf("other"))))
        assertEquals(SceneType.UNKNOWN, PiPhotoScenes.sceneTypeOf(PiPhoto()))
    }

    @Test
    fun `an end inset narrows the info beside a bottom right clock`() {
        val plain = InfoLook.infoMaxWidthDp(960f, "bottom_right", 22.5f)
        val inset = InfoLook.infoMaxWidthDp(960f, "bottom_right", 22.5f, 320f)
        // The clock sits 320 dp further left, so the info gives way by as much as that takes off its room
        val expected =
            960f - 320f - InfoLook.END_PADDING_DP - InfoLook.clockWidthDp(22.5f) -
                InfoLook.CLOCK_GAP_DP - InfoLook.START_PADDING_DP
        assertEquals(expected, inset, 0.01f)
        assertTrue(inset < plain)
    }

    @Test
    fun `an end inset changes nothing without a bottom right clock`() {
        val normal = 960f * 0.6f
        assertEquals(normal, InfoLook.infoMaxWidthDp(960f, "top_right", 22.5f, 320f), 0.01f)
        assertEquals(normal, InfoLook.infoMaxWidthDp(960f, "bottom_right", 0f, 320f), 0.01f)
    }

    @Test
    fun `preview text keeps the item's text and samples only the empty`() {
        assertEquals("Real", InfoLook.previewText("Real", "Sample", true))
        assertEquals("Sample", InfoLook.previewText("", "Sample", true))
        assertEquals("", InfoLook.previewText("", "Sample", false))
        assertEquals("Real", InfoLook.previewText("Real", "Sample", false))
    }

    @Test
    fun `only a right corner clock shifts`() {
        assertEquals(320f, InfoLook.clockShiftDp("top_right", 320f), 0f)
        assertEquals(320f, InfoLook.clockShiftDp("bottom_right", 320f), 0f)
        assertEquals(0f, InfoLook.clockShiftDp("top_left", 320f), 0f)
        assertEquals(0f, InfoLook.clockShiftDp("top_right", 0f), 0f)
    }

    @Test
    fun `the info is narrowed for music in the bottom right, and not for the other corners`() {
        val screen = 960f
        val normal = screen * 0.6f
        assertEquals(normal, InfoLook.infoMaxWidthDp(screen, "top_right", 18f, 0f, "top_left", 16f))
        assertEquals(normal, InfoLook.infoMaxWidthDp(screen, "top_right", 18f, 0f, "top_right", 16f))
        assertEquals(normal, InfoLook.infoMaxWidthDp(screen, "top_right", 18f, 0f, "bottom_right", 0f))
        val narrowed = InfoLook.infoMaxWidthDp(screen, "top_right", 18f, 0f, "bottom_right", 16f)
        assertTrue(narrowed < normal)
        // The info's right edge stays left of the music's left edge
        assertTrue(InfoLook.START_PADDING_DP + narrowed < screen - InfoLook.END_PADDING_DP - InfoLook.musicMaxWidthDp(screen))
        // A bigger inset (Settings open) narrows it further
        assertTrue(InfoLook.infoMaxWidthDp(screen, "top_right", 18f, 320f, "bottom_right", 16f) < narrowed)
    }

    @Test
    fun `the clock and the music both in the bottom right leave room for the wider`() {
        val screen = 960f
        val both = InfoLook.infoMaxWidthDp(screen, "bottom_right", 18f, 0f, "bottom_right", 16f)
        assertEquals(
            both,
            minOf(
                InfoLook.infoMaxWidthDp(screen, "bottom_right", 18f),
                InfoLook.infoMaxWidthDp(screen, "top_left", 0f, 0f, "bottom_right", 16f),
            ),
        )
    }

    @Test
    fun `music art grows with the text and the artist is smaller`() {
        assertEquals(40f, InfoLook.musicArtDp(16f))
        assertEquals(12.8f, InfoLook.musicArtistSp(16f), 0.001f)
    }

    @Test
    fun `music is off by the toggle or by size Off`() {
        val store = FakeStore()
        assertEquals(16f, Look.read(store).music)
        store.toggles["music_show"] = false
        assertEquals(0f, Look.read(store).music)
        store.toggles["music_show"] = true
        store.values["music_size"] = "off"
        assertEquals(0f, Look.read(store).music)
    }

    private class FakeStore : com.neilturner.aerialviews.myrpi.appearance.AppearanceStore {
        val values = mutableMapOf<String, String>()
        val toggles = mutableMapOf<String, Boolean>()

        override fun get(setting: AppearanceSettings.Stepped) = values[setting.key] ?: setting.default

        override fun set(
            setting: AppearanceSettings.Stepped,
            value: String,
        ) {
            values[setting.key] = value
        }

        override fun get(setting: AppearanceSettings.Toggle) = toggles[setting.key] ?: setting.default

        override fun set(
            setting: AppearanceSettings.Toggle,
            value: Boolean,
        ) {
            toggles[setting.key] = value
        }
    }
}
