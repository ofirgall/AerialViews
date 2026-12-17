package com.neilturner.aerialviews.myrpi.description

import android.net.Uri
import com.neilturner.aerialviews.models.enums.AerialMediaSource
import com.neilturner.aerialviews.models.videos.AerialMedia
import com.neilturner.aerialviews.models.videos.AerialMediaMetadata
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class DescriptionModelTest {
    private fun media(
        source: AerialMediaSource = AerialMediaSource.UNKNOWN,
        title: String = "",
        description: String = "",
        sourceLine: String = "",
        poi: Map<Int, String> = emptyMap(),
    ) = AerialMedia(
        uri = mockk<Uri>(relaxed = true),
        source = source,
        metadata =
            AerialMediaMetadata(
                title = title,
                shortDescription = description,
                sourceLine = sourceLine,
                pointsOfInterest = poi,
            ),
    )

    @Test
    fun `all three parts`() {
        val m = media(AerialMediaSource.PI_PHOTOS, "Miami", "Sunset over the bay", "Bing · © novikat/Getty Images")
        assertEquals(DescriptionText("Miami", "Sunset over the bay", "Bing · © novikat/Getty Images"), DescriptionModel.describe(m))
    }

    @Test
    fun `no title makes the description the title`() {
        val d = DescriptionModel.describe(media(AerialMediaSource.AMAZON, description = "Fisk Train"))
        assertEquals(DescriptionText("Fisk Train", "", "Amazon"), d)
    }

    @Test
    fun `no description shows title and source only`() {
        val d = DescriptionModel.describe(media(AerialMediaSource.PI_PHOTOS, "Miami", "", "Wikimedia Commons"))
        assertEquals(DescriptionText("Miami", "", "Wikimedia Commons"), d)
    }

    @Test
    fun `neither title nor description leaves the source`() {
        assertEquals(DescriptionText("", "", "Community"), DescriptionModel.describe(media(AerialMediaSource.COMM2)))
    }

    @Test
    fun `nothing at all is empty and a file name is never shown`() {
        assertTrue(DescriptionModel.describe(media()).isEmpty)
        assertTrue(DescriptionModel.describe(media(title = "IMG_1234.jpg", description = "clip_4k.mov")).isEmpty)
    }

    @Test
    fun `empty or blank source line falls back to the provider name`() {
        assertEquals("Apple", DescriptionModel.describe(media(AerialMediaSource.APPLE, "x", sourceLine = "  ")).source)
        assertEquals("", DescriptionModel.describe(media(AerialMediaSource.PI_PHOTOS, "x", sourceLine = "")).source)
        assertEquals("Community", DescriptionModel.describe(media(AerialMediaSource.COMM1, "x")).source)
        assertEquals("", DescriptionModel.describe(media(AerialMediaSource.LOCAL, "x")).source)
    }

    @Test
    fun `Apple timed text follows the position`() {
        val m =
            media(
                AerialMediaSource.APPLE,
                description = "Hong Kong",
                poi = mapOf(0 to "The harbour at dawn", 20 to "Victoria Peak", 45 to "Back to the water"),
            )
        assertEquals(DescriptionText("Hong Kong", "The harbour at dawn", "Apple"), DescriptionModel.describe(m, 5))
        assertEquals("Victoria Peak", DescriptionModel.describe(m, 20).description)
        assertEquals("Victoria Peak", DescriptionModel.describe(m, 44).description)
        assertEquals("Back to the water", DescriptionModel.describe(m, 300).description)
        assertEquals("Hong Kong", DescriptionModel.describe(m, 300).title)
    }

    @Test
    fun `before the first timed text there is no description`() {
        val m = media(AerialMediaSource.APPLE, description = "Hong Kong", poi = mapOf(10 to "Victoria Peak"))
        assertEquals("", DescriptionModel.describe(m, 3).description)
        assertEquals("Victoria Peak", DescriptionModel.describe(m, 10).description)
    }

    @Test
    fun `poi key lookup`() {
        val poi = mapOf(0 to "a", 20 to "b")
        assertEquals(0, DescriptionModel.poiKeyAt(poi, 19))
        assertEquals(20, DescriptionModel.poiKeyAt(poi, 20))
        assertEquals(DescriptionModel.NO_POI, DescriptionModel.poiKeyAt(emptyMap(), 5))
        assertEquals(DescriptionModel.NO_POI, DescriptionModel.poiKeyAt(mapOf(9 to "a"), 5))
    }

    @Test
    fun `long NASA text is shortened at a word with an ellipsis`() {
        val long =
            "The International Space Station orbits Earth about every ninety minutes while its crew conducts experiments " +
                "in biology, physics and astronomy, and photographs the planet below through the cupola windows."
        val d = DescriptionModel.describe(media(AerialMediaSource.PI_PHOTOS, "Earth from orbit", long, "NASA"))
        assertTrue(d.description.length <= DescriptionModel.MAX_DESCRIPTION)
        assertTrue(d.description.endsWith("…"))
        // cut at a word boundary: what precedes the ellipsis is a prefix ending in a whole word
        val body = d.description.removeSuffix("…")
        assertTrue(long.startsWith(body))
        assertTrue(long[body.length] == ' ' || long[body.length] == ',')
    }

    @Test
    fun `long title and source are limited too`() {
        val d =
            DescriptionModel.describe(
                media(AerialMediaSource.PI_PHOTOS, "word ".repeat(40).trim(), "", "Bing · " + "credit ".repeat(30)),
            )
        assertTrue(d.title.length <= DescriptionModel.MAX_TITLE && d.title.endsWith("…"))
        assertTrue(d.source.length <= DescriptionModel.MAX_SOURCE && d.source.endsWith("…"))
    }

    @Test
    fun `text that fits is untouched and one long word is cut hard`() {
        assertEquals("short", DescriptionModel.shorten("short", 10))
        assertEquals("abcdefghi…", DescriptionModel.shorten("abcdefghijklmnop", 10))
    }
}
