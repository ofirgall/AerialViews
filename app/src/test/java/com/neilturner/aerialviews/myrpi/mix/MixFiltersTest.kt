package com.neilturner.aerialviews.myrpi.mix

import com.neilturner.aerialviews.models.enums.SceneType
import com.neilturner.aerialviews.myrpi.description.InfoLook
import com.neilturner.aerialviews.myrpi.mix.MixFilters.ChipState
import com.neilturner.aerialviews.myrpi.mix.MixFilters.Filter
import com.neilturner.aerialviews.myrpi.panel.PanelScene
import com.neilturner.aerialviews.myrpi.panel.PanelSource
import com.neilturner.aerialviews.myrpi.photos.PiPhoto
import com.neilturner.aerialviews.myrpi.photos.PiPhotoScenes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

private class MapStore : MixStore {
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

private val DEFAULT = MixFilters.Choice(MixScenes.defaultScenes)
private val EVERYTHING = MixFilters.Choice(PanelScene.entries.toSet())

private fun photo(vararg subjects: String) = PiPhoto(url = "http://pi/a.jpg", source = "bing", subjects = subjects.toList())

@DisplayName("Info line: the scene part")
internal class SceneLabelTest {
    private val dot = " \u00b7 "

    @Test
    fun `a video shows its chip and its own tag when they differ`() {
        assertEquals("Nature${dot}Countryside", InfoLook.videoSceneText(SceneType.COUNTRYSIDE))
        assertEquals("Nature${dot}Waterfall", InfoLook.videoSceneText(SceneType.WATERFALL))
        assertEquals("Abstract${dot}Patterns", InfoLook.videoSceneText(SceneType.PATTERNS))
        assertEquals("Abstract${dot}Fire", InfoLook.videoSceneText(SceneType.FIRE))
    }

    @Test
    fun `a video whose tag is its chip shows it once`() {
        for ((scene, label) in mapOf(
            SceneType.NATURE to "Nature",
            SceneType.SEA to "Sea",
            SceneType.BEACH to "Beach",
            SceneType.CITY to "City",
            SceneType.SPACE to "Space",
        )) {
            assertEquals(label, InfoLook.videoSceneText(scene))
        }
        assertEquals("", InfoLook.videoSceneText(SceneType.UNKNOWN))
    }

    @Test
    fun `a photo shows its chip and subject`() {
        assertEquals("Nature${dot}Mountains", PiPhotoScenes.sceneLabelOf(photo("mountains")))
        assertEquals("Space${dot}Earth from space", PiPhotoScenes.sceneLabelOf(photo("earth_from_space")))
        assertEquals("Nature${dot}Animals", PiPhotoScenes.sceneLabelOf(photo("Animals")))
    }

    @Test
    fun `a photo whose subject is its chip's name shows it once`() {
        assertEquals("City", PiPhotoScenes.sceneLabelOf(photo("city")))
        assertEquals("Aerial", PiPhotoScenes.sceneLabelOf(photo("aerial")))
        assertEquals("Space", PiPhotoScenes.sceneLabelOf(photo("space")))
    }

    @Test
    fun `coast is named by the first chip in panel order that is on`() {
        assertEquals("Sea${dot}Coast", PiPhotoScenes.sceneLabelOf(photo("coast")))
        assertEquals("Beach${dot}Coast", PiPhotoScenes.sceneLabelOf(photo("coast"), setOf("beach", "city")))
    }

    @Test
    fun `only enabled subjects name a photo, then any when none is enabled`() {
        val p = photo("landmarks", "mountains")
        // Nature comes first in panel order
        assertEquals("Nature${dot}Mountains", PiPhotoScenes.sceneLabelOf(p))
        assertEquals("City${dot}Landmarks", PiPhotoScenes.sceneLabelOf(p, setOf("nature", "city"), setOf("mountains")))
        assertEquals("City${dot}Landmarks", PiPhotoScenes.sceneLabelOf(p, setOf("city")))
        // Nothing enabled: named by what it is
        assertEquals("Nature${dot}Mountains", PiPhotoScenes.sceneLabelOf(p, setOf("space")))
        assertEquals("", PiPhotoScenes.sceneLabelOf(photo("other")))
        assertEquals("", PiPhotoScenes.sceneLabelOf(PiPhoto()))
    }

    @Test
    fun `the sources line keeps the scene as one part, dot and all`() {
        val line = InfoLook.sourceLine("Apple", "Nature${dot}Countryside", 13f, 11f)
        assertEquals(listOf("Apple", dot, "Nature${dot}Countryside"), line.map { it.text })
        assertEquals(listOf(13f, 13f, 11f), line.map { it.sp })
        // An Off scene drops, with the dot
        assertEquals(listOf("Apple"), InfoLook.sourceLine("Apple", "Nature${dot}Countryside", 13f, 0f).map { it.text })
        assertEquals(listOf("Nature${dot}Countryside"), InfoLook.sourceLine("Apple", "Nature${dot}Countryside", 0f, 11f).map { it.text })
    }
}

@DisplayName("Advanced filters: what is under each chip")
internal class FilterRowsTest {
    private fun names(chip: PanelScene) = MixFilters.filtersOf(chip).map { MixFilters.label(it) }

    @Test
    fun `each chip lists its video tags first, then its photo subjects`() {
        assertEquals(
            listOf(
                "Nature",
                "Countryside",
                "Waterfall",
                "Mountains",
                "Lakes",
                "Waterfalls",
                "Forest",
                "Desert",
                "Countryside",
                "Snow",
                "Sky",
                "Animals",
            ),
            names(PanelScene.NATURE),
        )
        assertEquals(listOf("Sea", "Coast"), names(PanelScene.SEA))
        assertEquals(listOf("Beach", "Coast"), names(PanelScene.BEACH))
        assertEquals(listOf("City", "City", "Landmarks"), names(PanelScene.CITY))
        assertEquals(listOf("Space", "Space", "Earth from space"), names(PanelScene.SPACE))
        assertEquals(listOf("Aerial"), names(PanelScene.AERIAL))
        assertEquals(listOf("Patterns", "Fire"), names(PanelScene.ABSTRACT))
        assertTrue(MixFilters.filtersOf(PanelScene.NATURE).first() is Filter.Tag)
    }

    @Test
    fun `a video tag names the sources that know it, community once`() {
        assertEquals(listOf(PanelSource.APPLE, PanelSource.AMAZON, PanelSource.COMMUNITY), MixFilters.sourcesOf(Filter.Tag("NATURE")))
        assertEquals(listOf(PanelSource.APPLE, PanelSource.COMMUNITY), MixFilters.sourcesOf(Filter.Tag("COUNTRYSIDE")))
        assertEquals(listOf(PanelSource.COMMUNITY), MixFilters.sourcesOf(Filter.Tag("WATERFALL")))
        assertEquals(listOf(PanelSource.AMAZON), MixFilters.sourcesOf(Filter.Tag("PATTERNS")))
        assertEquals(listOf(PanelSource.AMAZON), MixFilters.sourcesOf(Filter.Tag("FIRE")))
    }

    @Test
    fun `a photo subject has no video source`() {
        assertEquals(emptyList<PanelSource>(), MixFilters.sourcesOf(Filter.Subject("mountains")))
    }

    @Test
    fun `only coast is shared between chips`() {
        assertEquals(listOf(PanelScene.BEACH), MixFilters.sharedWith(Filter.Subject("coast"), PanelScene.SEA))
        assertEquals(listOf(PanelScene.SEA), MixFilters.sharedWith(Filter.Subject("coast"), PanelScene.BEACH))
        assertEquals(emptyList<PanelScene>(), MixFilters.sharedWith(Filter.Subject("mountains"), PanelScene.NATURE))
        assertEquals(emptyList<PanelScene>(), MixFilters.sharedWith(Filter.Tag("SEA"), PanelScene.SEA))
        for (chip in PanelScene.entries) {
            for (f in MixFilters.filtersOf(chip)) {
                if (f != Filter.Subject("coast")) assertEquals(emptyList<PanelScene>(), MixFilters.sharedWith(f, chip), "$chip $f")
            }
        }
    }

    @Test
    fun `every tag a source knows and every subject is under a chip`() {
        val all = PanelScene.entries.flatMap { MixFilters.filtersOf(it) }
        val tags = all.filterIsInstance<Filter.Tag>().map { it.value }.toSet()
        assertEquals(VideoSource.entries.flatMap { it.knownScenes }.toSet(), tags)
        val subjects = all.filterIsInstance<Filter.Subject>().map { it.key }.toSet()
        assertEquals(PiPhotoScenes.SUBJECTS.toSet(), subjects)
        // Coast is listed under two chips, but it is one filter
        assertEquals(2, all.count { it == Filter.Subject("coast") })
        assertEquals(all.size - 1, MixFilters.all.size)
    }
}

@DisplayName("Advanced filters: switches and chips")
internal class FilterSwitchTest {
    @Test
    fun `defaults have the default chips fully on and the others off`() {
        for (chip in PanelScene.entries) {
            val expect = if (chip in MixScenes.defaultScenes) ChipState.ON else ChipState.OFF
            assertEquals(expect, MixFilters.chipState(DEFAULT, chip), chip.name)
        }
        assertEquals("All on", MixFilters.summary(EVERYTHING))
    }

    @Test
    fun `switching one tag off makes its chip partly`() {
        val c = MixFilters.withFilter(EVERYTHING, Filter.Tag("COUNTRYSIDE"), false)
        assertEquals(ChipState.PARTLY, MixFilters.chipState(c, PanelScene.NATURE))
        assertEquals(ChipState.ON, MixFilters.chipState(c, PanelScene.CITY))
        assertTrue(PanelScene.NATURE in c.scenes)
        assertEquals(setOf("COUNTRYSIDE"), c.tagsOff)
        assertEquals(emptySet<String>(), c.subjectsOff)
        assertEquals("1 off", MixFilters.summary(c))
    }

    @Test
    fun `switching the last filter of a chip off turns the chip off`() {
        var c = EVERYTHING
        for (f in MixFilters.filtersOf(PanelScene.ABSTRACT)) c = MixFilters.withFilter(c, f, false)
        assertEquals(ChipState.OFF, MixFilters.chipState(c, PanelScene.ABSTRACT))
        assertFalse(PanelScene.ABSTRACT in c.scenes)
        assertEquals("2 off", MixFilters.summary(c))
    }

    @Test
    fun `switching one filter on under an off chip turns the chip partly on and leaves its others off`() {
        val c = MixFilters.withFilter(DEFAULT, Filter.Subject("landmarks"), true)
        assertEquals(ChipState.PARTLY, MixFilters.chipState(c, PanelScene.CITY))
        assertTrue(PanelScene.CITY in c.scenes)
        assertEquals(setOf("CITY"), c.tagsOff)
        assertEquals(setOf("city"), c.subjectsOff)
        assertFalse(MixFilters.on(c, Filter.Tag("CITY")))
        assertTrue(MixFilters.on(c, Filter.Subject("landmarks")))
    }

    @Test
    fun `pressing a chip turns all its filters off when it is on, and on when partly or off`() {
        val partly = MixFilters.withFilter(EVERYTHING, Filter.Tag("WATERFALL"), false)
        assertEquals(ChipState.PARTLY, MixFilters.chipState(partly, PanelScene.NATURE))
        val all = MixFilters.pressChip(partly, PanelScene.NATURE)
        assertEquals(ChipState.ON, MixFilters.chipState(all, PanelScene.NATURE))
        assertEquals(emptySet<String>(), all.tagsOff)
        val none = MixFilters.pressChip(all, PanelScene.NATURE)
        assertEquals(ChipState.OFF, MixFilters.chipState(none, PanelScene.NATURE))
        assertFalse(PanelScene.NATURE in none.scenes)
        assertEquals(ChipState.ON, MixFilters.chipState(MixFilters.pressChip(none, PanelScene.NATURE), PanelScene.NATURE))
    }

    @Test
    fun `coast is one switch under sea and beach`() {
        val c = MixFilters.withFilter(EVERYTHING, Filter.Subject("coast"), false)
        assertEquals(ChipState.PARTLY, MixFilters.chipState(c, PanelScene.SEA))
        assertEquals(ChipState.PARTLY, MixFilters.chipState(c, PanelScene.BEACH))
        assertEquals(setOf("coast"), c.subjectsOff)
        // Pressing Sea off takes Coast with it, so Beach keeps only its tag
        val seaOff = MixFilters.pressChip(EVERYTHING, PanelScene.SEA)
        assertEquals(ChipState.OFF, MixFilters.chipState(seaOff, PanelScene.SEA))
        assertEquals(ChipState.PARTLY, MixFilters.chipState(seaOff, PanelScene.BEACH))
        assertFalse(MixFilters.on(seaOff, Filter.Subject("coast")))
        // Switching it on from Beach's row brings Sea back, partly
        val back = MixFilters.withFilter(seaOff, Filter.Subject("coast"), true)
        assertEquals(ChipState.PARTLY, MixFilters.chipState(back, PanelScene.SEA))
        assertEquals(ChipState.ON, MixFilters.chipState(back, PanelScene.BEACH))
    }

    @Test
    fun `the chips always are the chips with a filter on`() {
        var c = DEFAULT
        val steps = MixFilters.all.take(12)
        for (f in steps) {
            c = MixFilters.withFilter(c, f, !MixFilters.on(c, f))
            assertEquals(c, MixFilters.normalize(c))
            for (chip in PanelScene.entries) {
                assertEquals(chip in c.scenes, MixFilters.chipState(c, chip) != ChipState.OFF, "$chip after $f")
            }
        }
    }

    @Test
    fun `the words for the states`() {
        assertEquals(listOf("On", "Partly", "Off"), ChipState.entries.map { it.word })
    }
}

@DisplayName("Advanced filters: what is stored")
internal class FilterStorageTest {
    private val store = MapStore()
    private val prefs = MixPrefs(store)

    @Test
    fun `a tag off is left out of every source that knows it, the others keep theirs`() {
        prefs.saveScenes(setOf(PanelScene.NATURE, PanelScene.ABSTRACT), tagsOff = setOf("COUNTRYSIDE", "FIRE"))
        assertEquals(setOf("NATURE"), store.sets["apple_videos_scene_type"])
        assertEquals(setOf("NATURE", "PATTERNS"), store.sets["amazon_videos_scene_type"])
        assertEquals(setOf("NATURE"), store.sets["comm1_videos_scene_type"])
        assertEquals(setOf("NATURE", "WATERFALL"), store.sets["comm2_videos_scene_type"])
        assertEquals(setOf("nature", "abstract"), store.sets["panel_scenes"])
        assertEquals(setOf("nature", "abstract"), store.sets["pi_photos_scene_type"])
    }

    @Test
    fun `photo subjects off go to their own key`() {
        prefs.saveScenes(MixScenes.defaultScenes, subjectsOff = setOf("lakes", "coast"))
        assertEquals(setOf("lakes", "coast"), store.sets["pi_photos_subjects_off"])
        prefs.saveScenes(MixScenes.defaultScenes)
        assertEquals(emptySet<String>(), store.sets["pi_photos_subjects_off"])
        assertEquals("pi_photos_subjects_off", MixScenes.PI_SUBJECTS_OFF_KEY)
    }

    @Test
    fun `a switch round-trips through the keys`() {
        val c = MixFilters.withFilter(MixFilters.withFilter(EVERYTHING, Filter.Tag("WATERFALL"), false), Filter.Subject("sky"), false)
        prefs.saveScenes(c.scenes, c.tagsOff, c.subjectsOff)
        val state = MixPrefs(store).initialState()
        assertEquals(c, state.filters)
        assertEquals(ChipState.PARTLY, state.chipState(PanelScene.NATURE))
    }

    @Test
    fun `a source that never saved its scenes counts as having all it knows`() {
        val state = prefs.initialState()
        assertEquals(MixScenes.defaultScenes, state.scenesOn)
        assertEquals(emptySet<String>(), state.tagsOff)
        assertEquals(emptySet<String>(), state.subjectsOff)
    }

    @Test
    fun `a tag one source still has is on`() {
        store.sets["apple_videos_scene_type"] = setOf("NATURE")
        store.sets["comm1_videos_scene_type"] = setOf("NATURE", "COUNTRYSIDE")
        store.sets["panel_scenes"] = setOf("nature")
        assertFalse("COUNTRYSIDE" in prefs.initialState().tagsOff)
        store.sets["comm1_videos_scene_type"] = setOf("NATURE")
        assertTrue("COUNTRYSIDE" in prefs.initialState().tagsOff)
    }

    @Test
    fun `unknown subjects in the key are dropped`() {
        store.sets["pi_photos_subjects_off"] = setOf("Earth from space", "volcano", "lakes")
        assertEquals(setOf("earth_from_space", "lakes"), prefs.subjectsOff())
    }

    @Test
    fun `a chip in the stored scenes with nothing on under it comes back off`() {
        store.sets["panel_scenes"] = setOf("abstract")
        store.sets["amazon_videos_scene_type"] = setOf("NATURE")
        val state = prefs.initialState()
        assertFalse(PanelScene.ABSTRACT in state.scenesOn)
    }
}

@DisplayName("Advanced filters: what plays and what is counted")
internal class FilterPlayTest {
    private fun on(vararg s: String) = s.toSet()

    @Test
    fun `a photo plays if any of its known subjects is on`() {
        val p = photo("mountains", "lakes")
        assertTrue(PiPhotoScenes.matches(p, on("nature"), on("mountains")))
        assertFalse(PiPhotoScenes.matches(p, on("nature"), on("mountains", "lakes")))
        assertFalse(PiPhotoScenes.matches(p, on("sea"), emptySet()))
    }

    @Test
    fun `a photo with no known subject, or other, still plays`() {
        assertTrue(PiPhotoScenes.matches(photo("origami"), on("nature"), on("mountains")))
        assertTrue(PiPhotoScenes.matches(photo(), emptySet(), on("mountains")))
        assertTrue(PiPhotoScenes.matches(photo("other", "lakes"), on("city"), on("lakes")))
    }

    @Test
    fun `coast off hides it under sea and beach alike`() {
        assertFalse(PiPhotoScenes.matches(photo("coast"), on("sea", "beach"), on("coast")))
        assertTrue(PiPhotoScenes.matches(photo("coast"), on("sea"), emptySet()))
    }

    @Test
    fun `the filter keeps only photos that play`() {
        val photos = listOf(photo("lakes"), photo("forest"), photo("city"))
        assertEquals(listOf(photos[1], photos[2]), PiPhotoScenes.filter(photos, on("nature", "city"), on("lakes")))
    }

    private val catalog =
        MixCatalog(
            videos =
                mapOf(
                    VideoSource.APPLE to listOf("CITY", "COUNTRYSIDE", "COUNTRYSIDE", "NATURE").map { CatalogVideo(it, "DAY") },
                    VideoSource.AMAZON to listOf("FIRE", "PATTERNS", "NATURE").map { CatalogVideo(it, "DAY") },
                    VideoSource.COMM1 to listOf(CatalogVideo("COUNTRYSIDE", "DAY")),
                    VideoSource.COMM2 to listOf(CatalogVideo("WATERFALL", "DAY"), CatalogVideo("NATURE", "DAY")),
                ),
            piPhotos = listOf(photo("lakes"), photo("forest"), photo("forest"), photo("city")),
            piReachable = true,
        )
    private val tod = VideoSource.entries.associateWith { setOf("DAY") }
    private val scenes = setOf(PanelScene.NATURE, PanelScene.ABSTRACT)

    @Test
    fun `counts follow the fine filters`() {
        val all = MixCounts.sourceInfo(catalog, scenes, tod)
        assertEquals(3, all.getValue(PanelSource.APPLE).count)
        assertEquals(3, all.getValue(PanelSource.AMAZON).count)
        assertEquals(3, all.getValue(PanelSource.COMMUNITY).count)
        assertEquals(3, all.getValue(PanelSource.PhotosPlaceholder).count)

        val some = MixCounts.sourceInfo(catalog, scenes, tod, tagsOff = on("COUNTRYSIDE", "FIRE"), subjectsOff = on("forest"))
        assertEquals(1, some.getValue(PanelSource.APPLE).count)
        assertEquals(2, some.getValue(PanelSource.AMAZON).count)
        assertEquals(2, some.getValue(PanelSource.COMMUNITY).count)
        assertEquals(1, some.getValue(PanelSource.PhotosPlaceholder).count)
        assertEquals(1, some.getValue(PanelSource.Photo("bing")).count)
    }

    @Test
    fun `the item on screen is judged by its own tag and subjects`() {
        val sources = PanelSource.videos.toSet() + PanelSource.Photo("bing")
        val countryside = ItemFacts(PanelSource.APPLE, "COUNTRYSIDE")
        assertTrue(MixDecision.belongs(countryside, sources, scenes))
        assertFalse(MixDecision.belongs(countryside, sources, scenes, tagsOff = on("COUNTRYSIDE")))
        assertTrue(MixDecision.belongs(ItemFacts(PanelSource.APPLE, "NATURE"), sources, scenes, tagsOff = on("COUNTRYSIDE")))
        val lake = ItemFacts(PanelSource.Photo("bing"), piPhoto = photo("lakes"))
        assertFalse(MixDecision.belongs(lake, sources, scenes, subjectsOff = on("lakes")))
        assertEquals(PlaylistChange.Replace(true), MixDecision.change(5, lake, sources, scenes, subjectsOff = on("lakes")))
        assertEquals(PlaylistChange.Replace(false), MixDecision.change(5, lake, sources, scenes))
    }
}
