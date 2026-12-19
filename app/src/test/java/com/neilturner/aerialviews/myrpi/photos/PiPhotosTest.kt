package com.neilturner.aerialviews.myrpi.photos

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import kotlin.random.Random

internal class PiPhotosTest {
    private val feedUrl = "http://pi.example:8098/launcher.json"

    private fun fixture(): String = javaClass.getResource("/myrpi/launcher.json")!!.readText()

    private fun photo(
        subjects: List<String>,
        url: String = "http://pi.example:8098/photos/a.jpg",
    ) = PiPhoto(id = "a", url = url, source = "bing", subjects = subjects)

    @Test
    fun `parses the real feed`() {
        val photos = PiPhotoParser.parse(fixture(), feedUrl)
        assertEquals(50, photos.size)
        val first = photos.first { it.id == "bing-b1950ec2788d" }
        assertEquals("Georgia Aquarium in Atlanta", first.title)
        assertEquals(listOf("coast"), first.subjects)
        assertEquals("bing", first.source)
    }

    @Test
    fun `drops addresses on other servers`() {
        val body =
            """{"version":1,"photos":[
            {"id":"1","url":"http://pi.example:8098/p/1.jpg","source":"bing"},
            {"id":"2","url":"http://evil.example:8098/p/2.jpg","source":"bing"},
            {"id":"3","url":"http://pi.example:9999/p/3.jpg","source":"bing"},
            {"id":"4","url":"https://pi.example:8098/p/4.jpg","source":"bing"},
            {"id":"5","url":"not a url","source":"bing"},
            {"id":"6","url":"","source":"bing"}]}"""
        assertEquals(listOf("1"), PiPhotoParser.parse(body, feedUrl).map { it.id })
    }

    @Test
    fun `pi off or network error means no photos`() =
        runBlocking {
            val result = PiPhotoLoader { throw IOException("timeout") }.load(feedUrl)
            assertFalse(result.reachable)
            assertTrue(result.photos.isEmpty())
        }

    @Test
    fun `broken feed means no photos`() =
        runBlocking {
            for (body in listOf("", "<html>", "{\"photos\": [", "[1,2]")) {
                val result = PiPhotoLoader { body }.load(feedUrl)
                assertFalse(result.reachable, body)
                assertTrue(result.photos.isEmpty(), body)
            }
        }

    @Test
    fun `blank address means no photos`() =
        runBlocking {
            assertFalse(PiPhotoLoader { fixture() }.load("").reachable)
        }

    @Test
    fun `reachable feed reports its photo count`() =
        runBlocking {
            val result = PiPhotoLoader { fixture() }.load(feedUrl)
            assertTrue(result.reachable)
            assertEquals(50, result.photos.size)
        }

    @Test
    fun `1000 photos with 30 videos gives 15`() {
        val photos = List(1000) { it }
        assertEquals(15, PiPhotoLimiter.limit(photos, 30, Random(1)).size)
        assertEquals(1000, PiPhotoLimiter.limit(photos, 0).size)
        assertEquals(5, PiPhotoLimiter.limit(List(5) { it }, 30).size)
    }

    @Test
    fun `the info names a photo's scene, also Aerial`() {
        assertEquals("Aerial", PiPhotoScenes.sceneLabelOf(PiPhoto(subjects = listOf("aerial"))))
        assertEquals("Space \u00b7 Earth from space", PiPhotoScenes.sceneLabelOf(PiPhoto(subjects = listOf("earth_from_space"))))
        assertEquals("", PiPhotoScenes.sceneLabelOf(PiPhoto(subjects = listOf("other"))))
    }

    @Test
    fun `subjects map to scenes`() {
        val coast = photo(listOf("coast"))
        assertTrue(PiPhotoScenes.matches(coast, setOf("sea")))
        assertTrue(PiPhotoScenes.matches(coast, setOf("beach")))
        assertFalse(PiPhotoScenes.matches(coast, setOf("nature", "space")))
        assertTrue(PiPhotoScenes.matches(photo(listOf("earth_from_space")), setOf("space")))
        assertTrue(PiPhotoScenes.matches(photo(listOf("landmarks")), setOf("city")))
        assertFalse(PiPhotoScenes.matches(photo(listOf("aerial")), setOf("nature")))
        assertTrue(PiPhotoScenes.matches(photo(listOf("aerial")), setOf("aerial")))
        assertFalse(PiPhotoScenes.matches(photo(listOf("forest")), emptySet()))
    }

    @Test
    fun `any of several subjects is enough`() {
        val p = photo(listOf("coast", "mountains"))
        assertTrue(PiPhotoScenes.matches(p, setOf("nature")))
        assertTrue(PiPhotoScenes.matches(p, setOf("sea")))
        assertFalse(PiPhotoScenes.matches(p, setOf("city")))
    }

    @Test
    fun `other always plays`() {
        assertTrue(PiPhotoScenes.matches(photo(listOf("other")), emptySet()))
        assertTrue(PiPhotoScenes.matches(photo(listOf("other", "coast")), setOf("city")))
    }

    @Test
    fun `filters the real feed`() {
        val photos = PiPhotoParser.parse(fixture(), feedUrl)
        val space = PiPhotoScenes.filter(photos, setOf("space"))
        val expected = photos.count { p -> p.subjects.any { it in setOf("space", "earth_from_space", "other") } }
        assertEquals(expected, space.size)
        assertEquals(50, PiPhotoScenes.filter(photos, PiPhotoScenes.ALL.toSet()).size)
    }

    @Test
    fun `source line for each source`() {
        assertEquals("Bing · © novikat/Getty Images", PiPhotoSourceLine.build("bing", "© novikat/Getty Images", ""))
        assertEquals("Wikimedia Commons · A.Savin · FAL", PiPhotoSourceLine.build("commons", "A.Savin", "FAL"))
        assertEquals(
            "Google Earth View · ©2019 Cnes/Spot Image, Maxar Technologies",
            PiPhotoSourceLine.build("earth_view", "©2019 Cnes/Spot Image, Maxar Technologies", ""),
        )
        assertEquals(
            "NASA · NASA/JPL-Caltech · NASA media guidelines",
            PiPhotoSourceLine.build("nasa", "NASA/JPL-Caltech", "NASA media guidelines"),
        )
        assertEquals("Google Chromecast · Asif Islam", PiPhotoSourceLine.build("chromecast", "Asif Islam", ""))
    }

    @Test
    fun `source line from a parsed photo`() {
        val p = PiPhotoParser.parse(fixture(), feedUrl).first { it.id == "bing-b1950ec2788d" }
        assertEquals("Bing · © novikat/Getty Images", p.sourceLine)
    }

    @Test
    fun `unknown source key is capitalised and empty credit is skipped`() {
        assertEquals("Flickr", PiPhotoSourceLine.build("flickr", "", ""))
        assertEquals("Bing", PiPhotoSourceLine.build("bing", "", ""))
        assertEquals("", PiPhotoSourceLine.build("", "", ""))
    }
}

internal class PiPhotoSourcesTest {
    private fun fixturePhotos(): List<PiPhoto> =
        PiPhotoParser.parse(
            javaClass.getResource("/myrpi/launcher.json")!!.readText(),
            "http://pi.example:8098/launcher.json",
        )

    @Test
    fun `names and unknown ids`() {
        assertEquals("Bing", PiPhotoSources.displayName("bing"))
        assertEquals("Google Chromecast", PiPhotoSources.displayName("chromecast"))
        assertEquals("Wikimedia Commons", PiPhotoSources.displayName("commons"))
        assertEquals("Google Earth View", PiPhotoSources.displayName("earth_view"))
        assertEquals("NASA", PiPhotoSources.displayName("nasa"))
        assertEquals("Flickr", PiPhotoSources.displayName("flickr"))
        assertEquals("Met museum", PiPhotoSources.displayName("met_museum"))
        assertEquals("Other", PiPhotoSources.displayName(PiPhotoSources.idOf("")))
    }

    @Test
    fun `the feed's sources are found and sorted by their card name`() {
        val ids = PiPhotoSources.idsIn(fixturePhotos())
        assertEquals(listOf("bing", "chromecast", "commons", "earth_view", "nasa"), ids)
        // Sorted by the name on the card, not the id: "hubble_site" shows as "Hubble site", after "Earth View"
        val photos = listOf("nasa", "hubble_site", "earth_view", "commons").map { PiPhoto(source = it) }
        assertEquals(listOf("commons", "earth_view", "hubble_site", "nasa"), PiPhotoSources.idsIn(photos))
    }

    @Test
    fun `cards use short names, the source line the full ones`() {
        assertEquals("Chromecast", PiPhotoSources.cardName("chromecast"))
        assertEquals("Commons", PiPhotoSources.cardName("commons"))
        assertEquals("Earth View", PiPhotoSources.cardName("earth_view"))
        assertEquals("NASA", PiPhotoSources.cardName("nasa"))
        assertEquals("Flickr", PiPhotoSources.cardName("flickr"))
        assertEquals("Google Earth View", PiPhotoSources.displayName("earth_view"))
    }

    @Test
    fun `nothing off keeps everything, and an unseen source is on`() {
        val photos = fixturePhotos() + PiPhoto(id = "new", source = "flickr")
        assertEquals(photos.size, PiPhotoSources.filter(photos, emptySet()).size)
        val off = PiPhotoSources.filter(photos, setOf("bing", "nasa"))
        assertEquals(setOf("chromecast", "commons", "earth_view", "flickr"), off.map(PiPhotoSources::idOf).toSet())
        assertEquals(50 - 15 - 5 + 1, off.size)
    }

    @Test
    fun `a source with no id is other`() {
        assertEquals("other", PiPhotoSources.idOf(PiPhoto(source = " ")))
        assertEquals("bing", PiPhotoSources.idOf(PiPhoto(source = " Bing ")))
    }

    @Test
    fun `the limiter picks evenly across the sources`() {
        val photos =
            List(100) { "bing" to it } + List(30) { "nasa" to it } + List(5) { "commons" to it }
        val picked = PiPhotoLimiter.limit(photos, 60, Random(7)) { it.first }
        assertEquals(30, picked.size) // one in three overall
        val perSource = picked.groupBy { it.first }.mapValues { it.value.size }
        assertEquals(5, perSource["commons"]) // all it has
        // The other 25 split evenly: 12 and 13, whichever came first gets the odd one
        assertEquals(25, perSource.getValue("bing") + perSource.getValue("nasa"))
        assertTrue(perSource.getValue("bing") in 12..13 && perSource.getValue("nasa") in 12..13, perSource.toString())
        assertEquals(30, picked.toSet().size)
    }

    @Test
    fun `the limiter splits within one of equal when every source has plenty`() {
        val photos = listOf("a", "b", "c").flatMap { s -> List(50) { s to it } }
        val counts = PiPhotoLimiter.limit(photos, 40, Random(3)) { it.first }.groupBy { it.first }.mapValues { it.value.size }
        assertEquals(20, counts.values.sum())
        assertTrue(counts.values.all { it in 6..7 }, counts.toString())
    }

    @Test
    fun `one source behaves as before`() {
        val photos = List(1000) { "bing" to it }
        assertEquals(15, PiPhotoLimiter.limit(photos, 30, Random(1)) { it.first }.size)
        assertEquals(1000, PiPhotoLimiter.limit(photos, 0) { it.first }.size)
    }
}
