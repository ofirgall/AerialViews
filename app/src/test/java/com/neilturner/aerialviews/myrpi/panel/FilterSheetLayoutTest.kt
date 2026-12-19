package com.neilturner.aerialviews.myrpi.panel

import com.neilturner.aerialviews.myrpi.mix.FilterCounts
import com.neilturner.aerialviews.myrpi.mix.MixFilters
import com.neilturner.aerialviews.myrpi.mix.MixFilters.Filter
import com.neilturner.aerialviews.myrpi.panel.FilterSheetLayout.Dir
import com.neilturner.aerialviews.myrpi.panel.FilterSheetLayout.Place
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("Filters sheet: layout, moves and texts")
internal class FilterSheetLayoutTest {
    private fun at(
        row: Int,
        col: Int,
        want: Int? = null,
    ) = Place(PanelSelection(row, col), want)

    private fun sizes(chip: PanelScene) = listOf(FilterSheetLayout.videoRow(chip).size) + FilterSheetLayout.photoRows(chip).map { it.size }

    @Test
    fun `each chip has its shape, videos then photos five to a row`() {
        assertEquals(listOf(3, 5, 4), sizes(PanelScene.NATURE))
        assertEquals(listOf(1, 1), sizes(PanelScene.SEA))
        assertEquals(listOf(1, 1), sizes(PanelScene.BEACH))
        assertEquals(listOf(1, 2), sizes(PanelScene.CITY))
        assertEquals(listOf(1, 2), sizes(PanelScene.SPACE))
        // Aerial has no video tags, Abstract no photos
        assertEquals(listOf(0, 1), sizes(PanelScene.AERIAL))
        assertEquals(listOf(2), sizes(PanelScene.ABSTRACT))
        assertEquals(
            listOf("Nature", "Countryside", "Waterfall"),
            FilterSheetLayout.videoRow(PanelScene.NATURE).map { MixFilters.label(it) },
        )
    }

    @Test
    fun `the cards of a chip are all its filters, once`() {
        for (chip in PanelScene.entries) {
            val cards = (1..3).flatMap { FilterSheetLayout.cards(chip, it) }
            assertEquals(MixFilters.filtersOf(chip), cards, chip.name)
        }
        assertTrue(FilterSheetLayout.cards(PanelScene.NATURE, 0).isEmpty())
    }

    @Test
    fun `first card is the first of the first row that has any`() {
        assertEquals(PanelSelection(1, 0), FilterSheetLayout.firstCard(PanelScene.NATURE))
        assertEquals(PanelSelection(2, 0), FilterSheetLayout.firstCard(PanelScene.AERIAL))
        assertEquals(PanelSelection(1, 0), FilterSheetLayout.firstCard(PanelScene.ABSTRACT))
    }

    @Test
    fun `a stale place becomes the first card`() {
        assertEquals(PanelSelection(1, 1), FilterSheetLayout.valid(PanelScene.NATURE, PanelSelection(1, 1)))
        assertEquals(PanelSelection(2, 0), FilterSheetLayout.valid(PanelScene.AERIAL, PanelSelection(3, 2)))
        assertEquals(PanelSelection(0, 0), FilterSheetLayout.valid(PanelScene.AERIAL, PanelSelection(0, 0)))
    }

    @Test
    fun `sideways moves clamp and forget the wanted column`() {
        val c = PanelScene.NATURE
        assertEquals(at(1, 0), FilterSheetLayout.move(c, at(1, 0, 4), Dir.LEFT))
        assertEquals(at(1, 2), FilterSheetLayout.move(c, at(1, 2), Dir.RIGHT))
        assertEquals(at(2, 4), FilterSheetLayout.move(c, at(2, 4), Dir.RIGHT))
        assertEquals(at(3, 3), FilterSheetLayout.move(c, at(3, 3), Dir.RIGHT))
        assertEquals(at(3, 2), FilterSheetLayout.move(c, at(3, 3), Dir.LEFT))
    }

    @Test
    fun `video column v is over photo column 2v, and photo column c under video column round(c over 2)`() {
        val c = PanelScene.NATURE
        assertEquals(listOf(0, 2, 4), (0..2).map { FilterSheetLayout.move(c, at(1, it), Dir.DOWN).sel.col })
        assertEquals(listOf(0, 1, 1, 2, 2), (0..4).map { FilterSheetLayout.move(c, at(2, it), Dir.UP).sel.col })
    }

    @Test
    fun `the two photo rows keep the column, clamped to the last`() {
        val c = PanelScene.NATURE
        assertEquals(at(3, 1, 1), FilterSheetLayout.move(c, at(2, 1), Dir.DOWN))
        assertEquals(at(3, 3, 4), FilterSheetLayout.move(c, at(2, 4), Dir.DOWN))
        // ...and the remembered column brings it back
        assertEquals(at(2, 4, 4), FilterSheetLayout.move(c, at(3, 3, 4), Dir.UP))
    }

    @Test
    fun `a chip with fewer cards clamps and remembers`() {
        val c = PanelScene.CITY
        // video 0 over photo 0; a 2-card photo row
        assertEquals(at(2, 0, 0), FilterSheetLayout.move(c, at(1, 0), Dir.DOWN))
        assertEquals(at(1, 0, 1), FilterSheetLayout.move(c, at(2, 1), Dir.UP))
        assertEquals(at(2, 1, 1), FilterSheetLayout.move(c, at(1, 0, 1), Dir.DOWN))
    }

    @Test
    fun `up from the first row of cards goes to the tabs, empty rows are skipped`() {
        assertEquals(Place(FilterSheetLayout.tabs), FilterSheetLayout.move(PanelScene.NATURE, at(1, 2), Dir.UP))
        assertEquals(Place(FilterSheetLayout.tabs), FilterSheetLayout.move(PanelScene.AERIAL, at(2, 0), Dir.UP))
        // Down from the last row, or from Abstract's only row, stays put
        assertEquals(at(1, 1), FilterSheetLayout.move(PanelScene.ABSTRACT, at(1, 1), Dir.DOWN))
        assertEquals(at(2, 0), FilterSheetLayout.move(PanelScene.AERIAL, at(2, 0), Dir.DOWN))
    }

    @Test
    fun `down from the tabs goes to the first card`() {
        assertEquals(at(1, 0), FilterSheetLayout.move(PanelScene.NATURE, Place(FilterSheetLayout.tabs), Dir.DOWN))
        assertEquals(at(2, 0), FilterSheetLayout.move(PanelScene.AERIAL, Place(FilterSheetLayout.tabs), Dir.DOWN))
    }

    // --- texts ---

    private val all = PanelSource.videos.toSet()
    private val counts =
        FilterCounts(
            tags =
                mapOf(
                    "NATURE" to mapOf(PanelSource.APPLE to 61, PanelSource.AMAZON to 22, PanelSource.COMMUNITY to 9),
                    "COUNTRYSIDE" to mapOf(PanelSource.APPLE to 14, PanelSource.COMMUNITY to 3),
                    "WATERFALL" to mapOf(PanelSource.COMMUNITY to 2),
                    "PATTERNS" to mapOf(PanelSource.AMAZON to 0),
                ),
            subjects = mapOf("mountains" to 23, "coast" to 17, "snow" to 1),
        )

    @Test
    fun `a tag line has a count for each source that is on and knows the tag`() {
        assertEquals("Apple 14 \u00b7 Community 3", FilterSheetLayout.tagLine(Filter.Tag("COUNTRYSIDE"), all, counts).text)
        assertEquals("Community 2", FilterSheetLayout.tagLine(Filter.Tag("WATERFALL"), all, counts).text)
        // Three sources: Community is shortened to fit the card
        assertEquals("Apple 61 \u00b7 Amazon 22 \u00b7 Co 9", FilterSheetLayout.tagLine(Filter.Tag("NATURE"), all, counts).text)
    }

    @Test
    fun `a source that is off is left out of the line`() {
        val noAmazon = all - PanelSource.AMAZON
        assertEquals("Apple 61 \u00b7 Community 9", FilterSheetLayout.tagLine(Filter.Tag("NATURE"), noAmazon, counts).text)
        assertFalse(FilterSheetLayout.tagLine(Filter.Tag("NATURE"), noAmazon, counts).dim)
    }

    @Test
    fun `a tag whose sources are all off says so, dimly`() {
        val line = FilterSheetLayout.tagLine(Filter.Tag("PATTERNS"), all - PanelSource.AMAZON, counts)
        assertEquals("Amazon is off", line.text)
        assertTrue(line.dim)
        assertEquals(
            "Apple \u00b7 Community are off",
            FilterSheetLayout.tagLine(Filter.Tag("COUNTRYSIDE"), setOf(PanelSource.AMAZON), counts).text,
        )
        // A zero is a count
        assertEquals("Amazon 0", FilterSheetLayout.tagLine(Filter.Tag("PATTERNS"), all, counts).text)
    }

    @Test
    fun `unknown counts show names only`() {
        assertEquals("Apple \u00b7 Amazon \u00b7 Co", FilterSheetLayout.tagLine(Filter.Tag("NATURE"), all, FilterCounts()).text)
        assertEquals(
            "Apple 14 \u00b7 Community",
            FilterSheetLayout
                .tagLine(
                    Filter.Tag("COUNTRYSIDE"),
                    all,
                    FilterCounts(
                        tags =
                            mapOf("COUNTRYSIDE" to mapOf(PanelSource.APPLE to 14)),
                    ),
                ).text,
        )
    }

    @Test
    fun `a subject line counts photos`() {
        val chip = PanelScene.NATURE
        assertEquals("23 photos", FilterSheetLayout.subjectLine(Filter.Subject("mountains"), chip, counts, true).text)
        assertEquals("1 photo", FilterSheetLayout.subjectLine(Filter.Subject("snow"), chip, counts, true).text)
        assertEquals("0 photos", FilterSheetLayout.subjectLine(Filter.Subject("lakes"), chip, counts, true).text)
        assertEquals("Loading", FilterSheetLayout.subjectLine(Filter.Subject("lakes"), chip, FilterCounts(), true).text)
    }

    @Test
    fun `coast says which chip it is also under and carries the link`() {
        val sea = FilterSheetLayout.subjectLine(Filter.Subject("coast"), PanelScene.SEA, counts, true)
        assertEquals("17 \u00b7 also Beach", sea.text)
        assertTrue(sea.link)
        val beach = FilterSheetLayout.subjectLine(Filter.Subject("coast"), PanelScene.BEACH, counts, true)
        assertEquals("17 \u00b7 also Sea", beach.text)
        assertFalse(FilterSheetLayout.subjectLine(Filter.Subject("mountains"), PanelScene.NATURE, counts, true).link)
    }

    @Test
    fun `an unreachable Pi says Not available`() {
        val line = FilterSheetLayout.subjectLine(Filter.Subject("mountains"), PanelScene.NATURE, counts, false)
        assertEquals("Not available", line.text)
        assertTrue(line.dim)
        assertEquals("Not available", FilterSheetLayout.subjectLine(Filter.Subject("coast"), PanelScene.SEA, counts, false).text)
    }

    @Test
    fun `the empty rows say why`() {
        assertEquals("No video tags: Aerial is photos only", FilterSheetLayout.emptyVideos(PanelScene.AERIAL))
        assertEquals("No photos in Abstract", FilterSheetLayout.emptyPhotos(PanelScene.ABSTRACT))
    }

    @Test
    fun `the top line says how many of the scene's filters are on, and what each source has`() {
        val everything = MixFilters.Choice(PanelScene.entries.toSet())
        assertEquals("Nature \u00b7 12 of 12 on", FilterSheetLayout.summary(PanelScene.NATURE, everything))
        val partly =
            MixFilters.Choice(
                PanelScene.entries.toSet(),
                tagsOff = setOf("WATERFALL"),
                subjectsOff = setOf("sky", "snow", "animals"),
            )
        assertEquals("Nature \u00b7 8 of 12 on", FilterSheetLayout.summary(PanelScene.NATURE, partly))
        assertEquals(
            "Nature \u00b7 9 of 12 on",
            FilterSheetLayout.summary(
                PanelScene.NATURE,
                MixFilters.Choice(PanelScene.entries.toSet(), setOf("WATERFALL"), setOf("sky", "animals")),
            ),
        )
        assertEquals("Abstract \u00b7 0 of 2 on", FilterSheetLayout.summary(PanelScene.ABSTRACT, MixFilters.Choice(emptySet())))
        val info =
            mapOf(
                PanelSource.APPLE to SourceInfo(98),
                PanelSource.AMAZON to SourceInfo(40),
                PanelSource.COMMUNITY to SourceInfo(12),
                PanelSource.PhotosPlaceholder to SourceInfo(50),
            )
        assertEquals("Apple 98 \u00b7 Amazon 40 \u00b7 Community 12 \u00b7 Photos 50", FilterSheetLayout.totals(info))
        assertEquals(
            "Apple 98",
            FilterSheetLayout.totals(mapOf(PanelSource.APPLE to SourceInfo(98), PanelSource.AMAZON to SourceInfo(null))),
        )
        assertEquals(
            "Apple 98",
            FilterSheetLayout.totals(
                info + (PanelSource.PhotosPlaceholder to SourceInfo(50, available = false)) - PanelSource.AMAZON - PanelSource.COMMUNITY,
            ),
        )
        assertNull(FilterSheetLayout.filterAt(PanelScene.AERIAL, PanelSelection(1, 0)))
    }
}
