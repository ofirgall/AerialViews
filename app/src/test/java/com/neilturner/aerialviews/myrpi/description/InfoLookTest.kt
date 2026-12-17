package com.neilturner.aerialviews.myrpi.description

import com.neilturner.aerialviews.models.enums.SceneType
import com.neilturner.aerialviews.myrpi.appearance.SizeStep
import com.neilturner.aerialviews.myrpi.photos.PiPhoto
import com.neilturner.aerialviews.myrpi.photos.PiPhotoScenes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class InfoLookTest {
    @Test
    fun `medium is today's sizes, small and large scale them`() {
        assertEquals(34f, InfoLook.sp(InfoLook.TITLE_SP, SizeStep.M))
        assertEquals(18f, InfoLook.sp(InfoLook.DESCRIPTION_SP, SizeStep.M))
        assertEquals(13f, InfoLook.sp(InfoLook.SOURCE_SP, SizeStep.M))
        assertEquals(13f, InfoLook.sp(InfoLook.SCENE_SP, SizeStep.M))
        assertEquals(18f, InfoLook.sp(InfoLook.CLOCK_SP, SizeStep.M))
        assertEquals(34f * 0.8f, InfoLook.sp(InfoLook.TITLE_SP, SizeStep.S))
        assertEquals(34f * 1.25f, InfoLook.sp(InfoLook.TITLE_SP, SizeStep.L))
        assertEquals(0f, InfoLook.sp(InfoLook.TITLE_SP, SizeStep.OFF))
    }

    @Test
    fun `shadow is off, soft as before, or strong with double the radius and darker`() {
        assertNull(InfoLook.shadow("off"))
        val soft = InfoLook.shadow("soft")!!
        assertEquals(ShadowSpec(0.65f, 8f, 2f), soft)
        val strong = InfoLook.shadow("strong")!!
        assertEquals(soft.radius * 2, strong.radius)
        assertTrue(strong.alpha > soft.alpha)
        assertEquals(soft, InfoLook.shadow("unknown"))
    }

    @Test
    fun `fade height is 25, 40 or 55 percent`() {
        assertEquals(0.25f, InfoLook.fadeHeightFraction("low"))
        assertEquals(0.40f, InfoLook.fadeHeightFraction("medium"))
        assertEquals(0.55f, InfoLook.fadeHeightFraction("high"))
    }

    @Test
    fun `fade strength grows and off draws nothing`() {
        val a = listOf("off", "light", "medium", "strong").map(InfoLook::fadeStrengthAlpha)
        assertEquals(0f, a[0])
        assertEquals(a.sorted(), a)
        assertEquals(a.distinct(), a)
    }

    @Test
    fun `scene names`() {
        assertEquals("", InfoLook.sceneLabel(SceneType.UNKNOWN))
        assertEquals("Nature", InfoLook.sceneLabel(SceneType.NATURE))
        assertEquals("Sea", InfoLook.sceneLabel(SceneType.SEA))
        assertEquals("Space", InfoLook.sceneLabel(SceneType.SPACE))
        for (s in SceneType.entries) if (s != SceneType.UNKNOWN) assertTrue(InfoLook.sceneLabel(s).isNotEmpty(), s.name)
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
    fun `a clock in the bottom right narrows the info so they never meet`() {
        val screen = 960f
        val normal = screen * 0.6f
        assertEquals(normal, InfoLook.infoMaxWidthDp(screen, "top_right", SizeStep.L))
        assertEquals(normal, InfoLook.infoMaxWidthDp(screen, "top_left", SizeStep.L))
        assertEquals(normal, InfoLook.infoMaxWidthDp(screen, "bottom_right", SizeStep.OFF))
        for (step in listOf(SizeStep.S, SizeStep.M, SizeStep.L)) {
            val info = InfoLook.infoMaxWidthDp(screen, "bottom_right", step)
            val infoEnd = InfoLook.START_PADDING_DP + info
            val clockStart = screen - InfoLook.END_PADDING_DP - InfoLook.clockWidthDp(InfoLook.sp(InfoLook.CLOCK_SP, step))
            assertTrue(infoEnd + InfoLook.CLOCK_GAP_DP <= clockStart + 0.001f, "$step: info ends at $infoEnd, clock starts at $clockStart")
            assertTrue(info <= normal)
        }
        // On a narrow screen the info really does give way
        assertTrue(InfoLook.infoMaxWidthDp(400f, "bottom_right", SizeStep.L) < 400f * 0.6f)
    }

    @Test
    fun `long text is cut at a word at every size`() {
        val long = "word ".repeat(60).trim()
        for (step in listOf(SizeStep.S, SizeStep.M, SizeStep.L)) {
            val out = InfoLook.fit(long, DescriptionModel.MAX_DESCRIPTION, step)
            assertTrue(out.length <= InfoLook.maxChars(DescriptionModel.MAX_DESCRIPTION, step), "$step ${out.length}")
            assertTrue(out.endsWith("…"))
            assertTrue(out.removeSuffix("…").endsWith("word"), "cut at a word: $out")
        }
        assertTrue(InfoLook.maxChars(64, SizeStep.L) < InfoLook.maxChars(64, SizeStep.M))
        assertEquals("short", InfoLook.fit("short", 64, SizeStep.L))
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
        val line = InfoLook.sourceLine("Apple", "Aerial", SizeStep.M, SizeStep.L)
        assertEquals(listOf("Apple", " · ", "Aerial"), line.map { it.text })
        assertEquals(listOf(13f, 13f, 13f * 1.25f), line.map { it.sp })
    }

    @Test
    fun `a part that is off or empty takes the dot with it`() {
        assertEquals(listOf("Apple"), InfoLook.sourceLine("Apple", "Aerial", SizeStep.M, SizeStep.OFF).map { it.text })
        assertEquals(listOf("Aerial"), InfoLook.sourceLine("Apple", "Aerial", SizeStep.OFF, SizeStep.S).map { it.text })
        assertEquals(listOf("Apple"), InfoLook.sourceLine("Apple", "", SizeStep.M, SizeStep.M).map { it.text })
        assertTrue(InfoLook.sourceLine("", "", SizeStep.M, SizeStep.M).isEmpty())
    }

    @Test
    fun `opacity is a share of fully opaque`() {
        assertEquals(1f, InfoLook.opacity("100"))
        assertEquals(0.55f, InfoLook.opacity("55"))
        assertEquals(1f, InfoLook.opacity("nonsense"))
        assertEquals(1f, InfoLook.opacity("0"))
    }

    @Test
    fun `an end inset narrows the info beside a bottom right clock`() {
        val plain = InfoLook.infoMaxWidthDp(960f, "bottom_right", SizeStep.L)
        val inset = InfoLook.infoMaxWidthDp(960f, "bottom_right", SizeStep.L, 320f)
        // The clock sits 320 dp further left, so the info gives way by as much as that takes off its room
        val expected =
            960f - 320f - InfoLook.END_PADDING_DP - InfoLook.clockWidthDp(InfoLook.sp(InfoLook.CLOCK_SP, SizeStep.L)) -
                InfoLook.CLOCK_GAP_DP - InfoLook.START_PADDING_DP
        assertEquals(expected, inset, 0.01f)
        assertTrue(inset < plain)
    }

    @Test
    fun `an end inset changes nothing without a bottom right clock`() {
        val normal = 960f * 0.6f
        assertEquals(normal, InfoLook.infoMaxWidthDp(960f, "top_right", SizeStep.L, 320f), 0.01f)
        assertEquals(normal, InfoLook.infoMaxWidthDp(960f, "bottom_right", SizeStep.OFF, 320f), 0.01f)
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
}
