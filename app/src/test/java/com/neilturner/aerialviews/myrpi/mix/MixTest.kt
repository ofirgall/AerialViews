package com.neilturner.aerialviews.myrpi.mix

import com.neilturner.aerialviews.myrpi.panel.PanelScene
import com.neilturner.aerialviews.myrpi.panel.PanelSource
import com.neilturner.aerialviews.myrpi.panel.SourceInfo
import com.neilturner.aerialviews.myrpi.photos.PiPhoto
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

private class FakeMixStore : MixStore {
    val bools = mutableMapOf<String, Boolean>()
    val sets = mutableMapOf<String, Set<String>>()

    override fun getBool(
        key: String,
        default: Boolean,
    ) = bools[key] ?: default

    override fun setBool(
        key: String,
        value: Boolean,
    ) {
        bools[key] = value
    }

    override fun getSet(key: String) = sets[key]

    override fun setSet(
        key: String,
        value: Set<String>,
    ) {
        sets[key] = value
    }
}

private val allDay = setOf("SUNRISE", "DAY", "SUNSET", "NIGHT")

@DisplayName("Mix: preferences")
internal class MixPrefsTest {
    private val store = FakeMixStore()
    private val prefs = MixPrefs(store)

    @Test
    fun `defaults are the design's scenes`() {
        assertEquals(
            setOf(PanelScene.NATURE, PanelScene.SEA, PanelScene.BEACH, PanelScene.SPACE, PanelScene.AERIAL),
            prefs.scenesOn(),
        )
    }

    @Test
    fun `community on if either collection is on, switching it writes both`() {
        store.bools["comm1_videos_enabled"] = false
        store.bools["comm2_videos_enabled"] = true
        assertTrue(PanelSource.COMMUNITY in prefs.sourcesOn())

        prefs.saveSources(setOf(PanelSource.APPLE))
        assertEquals(false, store.bools["comm1_videos_enabled"])
        assertEquals(false, store.bools["comm2_videos_enabled"])
        prefs.saveSources(setOf(PanelSource.APPLE, PanelSource.COMMUNITY))
        assertEquals(true, store.bools["comm1_videos_enabled"])
        assertEquals(true, store.bools["comm2_videos_enabled"])
    }

    @Test
    fun `pi photos follow their own switch`() {
        assertFalse(PanelSource.PI_PHOTOS in prefs.sourcesOn())
        prefs.saveSources(setOf(PanelSource.PI_PHOTOS, PanelSource.AMAZON))
        assertEquals(true, store.bools["pi_photos_enabled"])
        assertEquals(false, store.bools["apple_videos_enabled"])
        assertEquals(setOf(PanelSource.PI_PHOTOS, PanelSource.AMAZON), prefs.sourcesOn())
    }

    @Test
    fun `each source gets only the scene values it knows`() {
        prefs.saveScenes(setOf(PanelScene.NATURE, PanelScene.ABSTRACT, PanelScene.AERIAL))
        assertEquals(setOf("NATURE", "COUNTRYSIDE"), store.sets["apple_videos_scene_type"])
        assertEquals(setOf("NATURE", "PATTERNS", "FIRE"), store.sets["amazon_videos_scene_type"])
        assertEquals(setOf("NATURE", "COUNTRYSIDE"), store.sets["comm1_videos_scene_type"])
        assertEquals(setOf("NATURE", "WATERFALL"), store.sets["comm2_videos_scene_type"])
        assertEquals(setOf("nature", "abstract", "aerial"), store.sets["pi_photos_scene_type"])
        assertEquals(setOf("nature", "abstract", "aerial"), store.sets["panel_scenes"])
    }

    @Test
    fun `sea beach city space map to their own values, aerial to none`() {
        prefs.saveScenes(setOf(PanelScene.SEA, PanelScene.BEACH, PanelScene.CITY, PanelScene.SPACE))
        assertEquals(setOf("SEA", "BEACH", "CITY", "SPACE"), store.sets["apple_videos_scene_type"])
        assertEquals(setOf("SEA", "BEACH"), store.sets["comm2_videos_scene_type"])
        prefs.saveScenes(setOf(PanelScene.AERIAL))
        assertEquals(emptySet<String>(), store.sets["apple_videos_scene_type"])
    }

    @Test
    fun `choices round-trip through the preferences`() {
        val sources = setOf(PanelSource.AMAZON, PanelSource.COMMUNITY)
        val scenes = setOf(PanelScene.CITY, PanelScene.ABSTRACT)
        prefs.saveSources(sources)
        prefs.saveScenes(scenes)
        val state = MixPrefs(store).initialState()
        assertEquals(sources, state.sourcesOn)
        assertEquals(scenes, state.scenesOn)
    }
}

@DisplayName("Mix: counts")
internal class MixCountsTest {
    private fun v(
        scene: String,
        tod: String = "DAY",
    ) = CatalogVideo(scene, tod)

    private val catalog =
        MixCatalog(
            videos =
                mapOf(
                    VideoSource.APPLE to listOf(v("CITY"), v("CITY"), v("SEA"), v("NATURE", "NIGHT")),
                    VideoSource.AMAZON to listOf(v("CITY"), v("FIRE")),
                    VideoSource.COMM1 to listOf(v("BEACH")),
                    VideoSource.COMM2 to listOf(v("WATERFALL"), v("SEA")),
                ),
            piPhotos =
                listOf(
                    PiPhoto(url = "http://pi/a.jpg", subjects = listOf("city")),
                    PiPhoto(url = "http://pi/b.jpg", subjects = listOf("mountains")),
                ),
            piReachable = true,
        )
    private val tod = VideoSource.entries.associateWith { allDay }

    @Test
    fun `counts follow the chosen scenes and the time of day`() {
        val info = MixCounts.sourceInfo(catalog, setOf(PanelScene.CITY, PanelScene.NATURE), tod)
        assertEquals(3, info.getValue(PanelSource.APPLE).count)
        assertEquals(1, info.getValue(PanelSource.AMAZON).count)
        assertEquals(1, info.getValue(PanelSource.COMMUNITY).count) // comm2's waterfall
        assertEquals(2, info.getValue(PanelSource.PI_PHOTOS).count)

        val day = tod + (VideoSource.APPLE to setOf("DAY"))
        assertEquals(2, MixCounts.sourceInfo(catalog, setOf(PanelScene.CITY, PanelScene.NATURE), day)[PanelSource.APPLE]?.count)
    }

    @Test
    fun `community adds both collections`() {
        val info = MixCounts.sourceInfo(catalog, setOf(PanelScene.SEA, PanelScene.BEACH), tod)
        assertEquals(2, info.getValue(PanelSource.COMMUNITY).count)
    }

    @Test
    fun `city off removes city videos and photos everywhere`() {
        val scenes = setOf(PanelScene.NATURE, PanelScene.SEA, PanelScene.BEACH, PanelScene.SPACE, PanelScene.AERIAL)
        val on = PanelSource.entries.toSet()
        val city = ItemFacts(PanelSource.APPLE, "CITY")
        assertFalse(MixDecision.belongs(city, on, scenes))
        assertFalse(MixDecision.belongs(ItemFacts(PanelSource.AMAZON, "CITY"), on, scenes))
        assertFalse(
            MixDecision.belongs(ItemFacts(PanelSource.PI_PHOTOS, piPhoto = PiPhoto(subjects = listOf("city", "landmarks"))), on, scenes),
        )
        assertTrue(MixDecision.belongs(ItemFacts(PanelSource.PI_PHOTOS, piPhoto = PiPhoto(subjects = listOf("mountains"))), on, scenes))
        assertTrue(MixDecision.belongs(ItemFacts(PanelSource.APPLE, "COUNTRYSIDE"), on, scenes))
        val info = MixCounts.sourceInfo(catalog, scenes, tod)
        assertEquals(0, info.getValue(PanelSource.AMAZON).count)
        assertEquals(1, info.getValue(PanelSource.PI_PHOTOS).count)
    }

    @Test
    fun `nothing matches when every chosen source has nothing`() {
        val info = MixCounts.sourceInfo(catalog, setOf(PanelScene.SPACE), tod)
        assertTrue(MixCounts.nothingMatches(setOf(PanelSource.APPLE, PanelSource.AMAZON), info))
        assertTrue(MixCounts.nothingMatches(PanelSource.entries.toSet(), info))
        assertFalse(MixCounts.nothingMatches(setOf(PanelSource.APPLE), MixCounts.sourceInfo(catalog, setOf(PanelScene.CITY), tod)))
    }

    @Test
    fun `an unknown count is never nothing`() {
        val unknown = mapOf(PanelSource.APPLE to SourceInfo(null))
        assertFalse(MixCounts.nothingMatches(setOf(PanelSource.APPLE), unknown))
    }

    @Test
    fun `an unreachable pi is unavailable and not counted as usable`() {
        val info = MixCounts.sourceInfo(catalog.copy(piReachable = false, piPhotos = emptyList()), setOf(PanelScene.CITY), tod)
        assertFalse(info.getValue(PanelSource.PI_PHOTOS).available)
        assertTrue(MixCounts.nothingMatches(setOf(PanelSource.PI_PHOTOS), info))
    }

    @Test
    fun `counts stay unknown until the lists are loaded`() {
        val info = MixCounts.sourceInfo(MixCatalog(), setOf(PanelScene.CITY), tod)
        assertNull(info.getValue(PanelSource.APPLE).count)
        assertNull(info.getValue(PanelSource.PI_PHOTOS).count)
        assertTrue(info.getValue(PanelSource.PI_PHOTOS).available)
    }
}

@DisplayName("Mix: replacing the playlist")
internal class MixDecisionTest {
    private val scenes = setOf(PanelScene.NATURE, PanelScene.SEA)
    private val apple = ItemFacts(PanelSource.APPLE, "SEA")

    @Test
    fun `source off skips the current item if it came from it`() {
        val on = setOf(PanelSource.AMAZON)
        assertEquals(PlaylistChange.Replace(true), MixDecision.change(10, apple, on, scenes))
        val amazon = ItemFacts(PanelSource.AMAZON, "SEA")
        assertEquals(PlaylistChange.Replace(false), MixDecision.change(10, amazon, on, scenes))
    }

    @Test
    fun `community covers both collections`() {
        val on = setOf(PanelSource.COMMUNITY)
        assertEquals(PlaylistChange.Replace(false), MixDecision.change(5, ItemFacts(PanelSource.COMMUNITY, "SEA"), on, scenes))
    }

    @Test
    fun `source on joins without interrupting`() {
        val on = setOf(PanelSource.APPLE, PanelSource.PI_PHOTOS)
        assertEquals(PlaylistChange.Replace(false), MixDecision.change(10, apple, on, scenes))
    }

    @Test
    fun `scene off skips the current item of that scene`() {
        val on = setOf(PanelSource.APPLE)
        val city = ItemFacts(PanelSource.APPLE, "CITY")
        assertEquals(PlaylistChange.Replace(true), MixDecision.change(10, city, on, scenes))
        assertEquals(PlaylistChange.Replace(false), MixDecision.change(10, apple, on, scenes))
    }

    @Test
    fun `an item the panel does not govern is never skipped`() {
        val local = ItemFacts(null)
        assertEquals(PlaylistChange.Replace(false), MixDecision.change(3, local, setOf(PanelSource.APPLE), scenes))
    }

    @Test
    fun `nothing yet on screen is not skipped`() {
        assertEquals(PlaylistChange.Replace(false), MixDecision.change(3, null, setOf(PanelSource.APPLE), scenes))
    }

    @Test
    fun `an empty or failed playlist keeps the old one`() {
        assertEquals(PlaylistChange.Keep, MixDecision.change(0, apple, setOf(PanelSource.APPLE), scenes))
        assertEquals(PlaylistChange.Keep, MixDecision.change(null, apple, setOf(PanelSource.APPLE), scenes))
    }

    @Test
    fun `a message is shown when nothing matches`() {
        assertEquals("Nothing matches these scenes", MixCounts.NOTHING_MATCHES)
    }
}
