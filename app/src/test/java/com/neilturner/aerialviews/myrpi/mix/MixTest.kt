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

    private val ids = listOf("bing", "commons", "nasa")

    private fun photos(vararg on: String): Set<PanelSource> = on.map { PanelSource.Photo(it) }.toSet()

    @Test
    fun `photo sources are all on once the master switch is on and nothing is switched off`() {
        assertEquals(emptySet<String>(), prefs.photoSourcesOn(ids)) // master off by default
        store.bools["pi_photos_enabled"] = true
        assertEquals(ids.toSet(), prefs.photoSourcesOn(ids))
        assertEquals(photos("bing", "commons", "nasa"), prefs.sourcesOn(ids) - PanelSource.videos.toSet())
    }

    @Test
    fun `a source the tv hasn't seen is on`() {
        store.bools["pi_photos_enabled"] = true
        store.sets["pi_photos_sources_off"] = setOf("bing")
        assertEquals(setOf("commons", "nasa", "flickr"), prefs.photoSourcesOn(ids + "flickr"))
    }

    @Test
    fun `switching a photo source off saves it in the off list and keeps the master on`() {
        store.bools["pi_photos_enabled"] = true
        prefs.saveSources(PanelSource.videos.toSet() + photos("bing", "commons"), ids)
        assertEquals(setOf("nasa"), store.sets["pi_photos_sources_off"])
        assertEquals(true, store.bools["pi_photos_enabled"])
        assertEquals(photos("bing", "commons"), prefs.sourcesOn(ids) - PanelSource.videos.toSet())
    }

    @Test
    fun `all photo sources off turns the master off, and one on turns it on`() {
        store.bools["pi_photos_enabled"] = true
        prefs.saveSources(setOf(PanelSource.APPLE), ids)
        assertEquals(false, store.bools["pi_photos_enabled"])
        assertEquals(ids.toSet(), store.sets["pi_photos_sources_off"])
        prefs.saveSources(setOf(PanelSource.APPLE, PanelSource.Photo("nasa")), ids)
        assertEquals(true, store.bools["pi_photos_enabled"])
        assertEquals(setOf("bing", "commons"), store.sets["pi_photos_sources_off"])
    }

    @Test
    fun `a source missing from the feed keeps its saved choice`() {
        store.bools["pi_photos_enabled"] = true
        store.sets["pi_photos_sources_off"] = setOf("earth_view", "bing")
        // The feed has no earth_view now; the user turns bing on and commons off
        prefs.saveSources(PanelSource.videos.toSet() + photos("bing", "nasa"), ids)
        assertEquals(setOf("earth_view", "commons"), store.sets["pi_photos_sources_off"])
        // It comes back still off
        assertEquals(setOf("bing", "nasa"), prefs.photoSourcesOn(ids + "earth_view"))
    }

    @Test
    fun `saving before the feed is known leaves the photo choices alone`() {
        store.bools["pi_photos_enabled"] = true
        store.sets["pi_photos_sources_off"] = setOf("bing")
        prefs.saveSources(setOf(PanelSource.APPLE))
        assertEquals(true, store.bools["pi_photos_enabled"])
        assertEquals(setOf("bing"), store.sets["pi_photos_sources_off"])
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
        prefs.saveSources(sources, listOf("bing"))
        prefs.saveScenes(scenes)
        val state = MixPrefs(store).initialState()
        assertEquals(sources, state.sourcesOn)
        assertEquals(scenes, state.scenesOn)
        assertEquals(false, store.bools["pi_photos_enabled"])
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
                    PiPhoto(url = "http://pi/a.jpg", source = "bing", subjects = listOf("city")),
                    PiPhoto(url = "http://pi/b.jpg", source = "bing", subjects = listOf("mountains")),
                    PiPhoto(url = "http://pi/c.jpg", source = "nasa", subjects = listOf("space")),
                    PiPhoto(url = "http://pi/d.jpg", source = "flickr_x", subjects = listOf("city")),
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
        assertEquals(2, info.getValue(PanelSource.Photo("bing")).count)
        assertEquals(0, info.getValue(PanelSource.Photo("nasa")).count)
        assertEquals(1, info.getValue(PanelSource.Photo("flickr_x")).count)
        assertEquals(3, info.getValue(PanelSource.PhotosPlaceholder).count)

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
        val on = PanelSource.videos.toSet() + PanelSource.Photo("bing")
        val city = ItemFacts(PanelSource.APPLE, "CITY")
        assertFalse(MixDecision.belongs(city, on, scenes))
        assertFalse(MixDecision.belongs(ItemFacts(PanelSource.AMAZON, "CITY"), on, scenes))
        assertFalse(
            MixDecision.belongs(
                ItemFacts(PanelSource.Photo("bing"), piPhoto = PiPhoto(subjects = listOf("city", "landmarks"))),
                on,
                scenes,
            ),
        )
        assertTrue(MixDecision.belongs(ItemFacts(PanelSource.Photo("bing"), piPhoto = PiPhoto(subjects = listOf("mountains"))), on, scenes))
        assertTrue(MixDecision.belongs(ItemFacts(PanelSource.APPLE, "COUNTRYSIDE"), on, scenes))
        val info = MixCounts.sourceInfo(catalog, scenes, tod)
        assertEquals(0, info.getValue(PanelSource.AMAZON).count)
        assertEquals(1, info.getValue(PanelSource.Photo("bing")).count)
    }

    @Test
    fun `nothing matches when every chosen source has nothing`() {
        val info = MixCounts.sourceInfo(catalog, setOf(PanelScene.SPACE), tod)
        assertTrue(MixCounts.nothingMatches(setOf(PanelSource.APPLE, PanelSource.AMAZON), info))
        assertTrue(MixCounts.nothingMatches(PanelSource.videos.toSet() + PanelSource.Photo("bing"), info))
        assertFalse(MixCounts.nothingMatches(setOf(PanelSource.APPLE), MixCounts.sourceInfo(catalog, setOf(PanelScene.CITY), tod)))
    }

    @Test
    fun `an unknown count is never nothing`() {
        val unknown = mapOf<PanelSource, SourceInfo>(PanelSource.APPLE to SourceInfo(null))
        assertFalse(MixCounts.nothingMatches(setOf(PanelSource.APPLE), unknown))
    }

    @Test
    fun `an unreachable pi is unavailable and not counted as usable`() {
        val info = MixCounts.sourceInfo(catalog.copy(piReachable = false, piPhotos = emptyList()), setOf(PanelScene.CITY), tod)
        assertFalse(info.getValue(PanelSource.PhotosPlaceholder).available)
        assertTrue(MixCounts.nothingMatches(setOf(PanelSource.PhotosPlaceholder), info))
    }

    @Test
    fun `filter counts are per source that is on, from its own time of day`() {
        val on = PanelSource.videos.toSet() + PanelSource.Photo("bing")
        val c = MixCounts.filterCounts(catalog, on, tod)
        assertEquals(mapOf(PanelSource.APPLE to 1), c.tags.getValue("NATURE").filterKeys { it == PanelSource.APPLE })
        assertEquals(2, c.tags.getValue("CITY")[PanelSource.APPLE])
        assertEquals(1, c.tags.getValue("CITY")[PanelSource.AMAZON])
        assertEquals(1, c.tags.getValue("BEACH")[PanelSource.COMMUNITY])
        // Community adds its two collections
        assertEquals(1, c.tags.getValue("SEA")[PanelSource.COMMUNITY])
        assertEquals(1, c.tags.getValue("FIRE")[PanelSource.AMAZON])
        // Apple has no waterfalls, and doesn't know the tag
        assertNull(c.tags.getValue("WATERFALL")[PanelSource.APPLE])
        val day = tod + (VideoSource.APPLE to setOf("DAY"))
        assertNull(
            MixCounts
                .filterCounts(catalog, on, day)
                .tags
                .getValue("NATURE")[PanelSource.APPLE]
                ?.takeIf { it > 0 },
        )
        assertEquals(2, MixCounts.filterCounts(catalog, on, day).tags.getValue("CITY")[PanelSource.APPLE])
    }

    @Test
    fun `filter counts leave out sources that are off, and sources not loaded`() {
        val c = MixCounts.filterCounts(catalog, setOf(PanelSource.APPLE), tod)
        assertEquals(setOf(PanelSource.APPLE), c.tags.getValue("CITY").keys)
        assertTrue(c.tags.getValue("FIRE").isEmpty())
        val partial =
            MixCounts.filterCounts(
                MixCatalog(videos = mapOf(VideoSource.APPLE to listOf(v("CITY")))),
                PanelSource.videos.toSet(),
                tod,
            )
        assertEquals(setOf(PanelSource.APPLE), partial.tags.getValue("CITY").keys)
    }

    @Test
    fun `filter counts of photos sum the subject over the Pi sources that are on`() {
        val photos =
            catalog.copy(
                piPhotos =
                    listOf(
                        PiPhoto(url = "a", source = "bing", subjects = listOf("coast", "Lakes")),
                        PiPhoto(url = "b", source = "bing", subjects = listOf("coast", "coast")),
                        PiPhoto(url = "c", source = "nasa", subjects = listOf("coast")),
                    ),
            )
        val both = MixCounts.filterCounts(photos, setOf(PanelSource.Photo("bing"), PanelSource.Photo("nasa")), tod)
        assertEquals(3, both.subjects?.get("coast"))
        assertEquals(1, both.subjects?.get("lakes"))
        val bing = MixCounts.filterCounts(photos, setOf(PanelSource.Photo("bing")), tod)
        assertEquals(2, bing.subjects?.get("coast"))
        assertEquals(emptyMap<String, Int>(), MixCounts.filterCounts(photos, PanelSource.videos.toSet(), tod).subjects)
    }

    @Test
    fun `filter counts are unknown until the lists are loaded`() {
        val c = MixCounts.filterCounts(MixCatalog(), PanelSource.videos.toSet(), tod)
        assertTrue(c.tags.getValue("CITY").isEmpty())
        assertNull(c.subjects)
    }

    @Test
    fun `counts stay unknown until the lists are loaded`() {
        val info = MixCounts.sourceInfo(MixCatalog(), setOf(PanelScene.CITY), tod)
        assertNull(info.getValue(PanelSource.APPLE).count)
        assertNull(info.getValue(PanelSource.PhotosPlaceholder).count)
        assertTrue(info.getValue(PanelSource.PhotosPlaceholder).available)
        assertFalse(info.keys.any { it is PanelSource.Photo })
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
        val on = setOf(PanelSource.APPLE, PanelSource.Photo("bing"))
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
    fun `a photo on screen is skipped when its source was switched off`() {
        val nasa = ItemFacts(PanelSource.Photo("nasa"), piPhoto = PiPhoto(source = "nasa"))
        val on = setOf(PanelSource.APPLE, PanelSource.Photo("bing"))
        assertEquals(PlaylistChange.Replace(true), MixDecision.change(10, nasa, on, scenes))
        assertEquals(PlaylistChange.Replace(false), MixDecision.change(10, nasa, on + PanelSource.Photo("nasa"), scenes))
    }

    @Test
    fun `a photo the feed no longer has is kept while any photo source is on`() {
        val unknown = ItemFacts(PanelSource.PhotosPlaceholder)
        assertEquals(PlaylistChange.Replace(false), MixDecision.change(10, unknown, setOf(PanelSource.Photo("bing")), scenes))
        assertEquals(PlaylistChange.Replace(true), MixDecision.change(10, unknown, setOf(PanelSource.APPLE), scenes))
    }

    @Test
    fun `a message is shown when nothing matches`() {
        assertEquals("Nothing matches these scenes", MixCounts.NOTHING_MATCHES)
    }
}
