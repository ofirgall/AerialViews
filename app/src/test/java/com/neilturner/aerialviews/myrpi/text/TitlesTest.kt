package com.neilturner.aerialviews.myrpi.text

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

internal class TitlesTest {
    private fun clean(
        title: String?,
        description: String? = "",
    ) = Titles.clean(title, description)

    // ---- Rules ----

    @Test
    fun `plain title and description are kept`() {
        assertEquals(CleanedTitle("Miami", "Florida"), clean("Miami", "Florida"))
    }

    @Test
    fun `no title makes the description the title with an empty second line`() {
        assertEquals(CleanedTitle("Fisk Train", ""), clean("", "Fisk Train"))
        assertEquals(CleanedTitle("Fisk Train", ""), clean(null, "Fisk Train"))
        assertEquals(CleanedTitle("Fisk Train", ""), clean("   ", "Fisk Train"))
    }

    @Test
    fun `title equal to the description is shown once`() {
        assertEquals(CleanedTitle("Antarctica", ""), clean("Antarctica", "Antarctica"))
        assertEquals(CleanedTitle("Antarctica", ""), clean("Antarctica", " antarctica "))
    }

    @Test
    fun `both missing gives empty`() {
        assertEquals(CleanedTitle("", ""), clean(null, null))
        assertEquals(CleanedTitle("", ""), clean("", ""))
    }

    @Test
    fun `a title that is only a file name counts as missing`() {
        assertEquals(CleanedTitle("Big Sur", ""), clean("something.mov", "Big Sur"))
        assertEquals(CleanedTitle("Big Sur", ""), clean("xyz_4k.mp4", "Big Sur"))
        assertEquals(CleanedTitle("Big Sur", ""), clean("IMG_1234.jpg", "Big Sur"))
        assertEquals(CleanedTitle("", ""), clean("IMG_1234.JPG", ""))
    }

    @Test
    fun `file names inside text are removed and separators trimmed`() {
        assertEquals("Sunset over Oia", Titles.cleanText("Sunset over Oia - IMG_1234.jpg"))
        assertEquals("Sunset over Oia", Titles.cleanText("DSC_0042.jpeg: Sunset over Oia"))
        assertEquals("A — B", Titles.cleanText("A — clip_4k.mp4 — B"))
        assertEquals("Fog", Titles.cleanText("Fog (fog_final.mov)"))
    }

    @Test
    fun `ids are removed`() {
        assertEquals("Hurricane Michael", Titles.cleanText("iss065e083929 Hurricane Michael"))
        assertEquals("Hurricane Michael", Titles.cleanText("Hurricane Michael (ISS040-E-12345)"))
        assertEquals("Sunset", Titles.cleanText("Sunset DSCF2631"))
        assertEquals(
            "Isaac Lake during golden hour, moments before a storm",
            Titles.cleanText("Isaac Lake during golden hour, moments before a storm (DSCF2631)"),
        )
        assertEquals("Nebula", Titles.cleanText("Nebula PIA12345"))
        assertEquals("Nebula", Titles.cleanText("video_inspire_florida_00036 Nebula"))
        assertEquals("Nebula", Titles.cleanText("Nebula 5f8dd7a6-37aa-cf2f-8b06-931ea6a4054f"))
        assertEquals("Nebula", Titles.cleanText("Nebula 20240719"))
        assertEquals("ET Afar Ertale", Titles.cleanText("ET Afar asv2018-01 img100 Ertale"))
    }

    @Test
    fun `a title that is only an id counts as missing`() {
        assertEquals(CleanedTitle("Space", ""), clean("iss065e083929", "Space"))
        assertEquals(CleanedTitle("", ""), clean("iss065e083929", ""))
        assertEquals(CleanedTitle("", ""), clean("20240719 1514 2687", ""))
    }

    @Test
    fun `trailing number stamps are removed but years and counters stay`() {
        assertEquals("Breiðamerkurjökull glacier, Iceland", Titles.cleanText("Breiðamerkurjökull glacier, Iceland, 20240719 1514 2687"))
        assertEquals("Kirchspiel, Rödder, Mäusescheune", Titles.cleanText("Kirchspiel, Rödder, Mäusescheune -- 2014 -- 2940-4"))
        assertEquals("Dülmen, Kirchspiel, Börnste", Titles.cleanText("Dülmen, Kirchspiel, Börnste -- 2022 -- 9891"))
        assertEquals("Norderney, Nordsee am Oststrand", Titles.cleanText("Norderney, Nordsee am Oststrand -- 2016 -- 5167 (bw) - 2"))
        assertEquals("Grose Valley, NSW, Australia - April 2013", Titles.cleanText("Grose Valley, NSW, Australia - April 2013"))
        assertEquals("Sea of Clouds 1", Titles.cleanText("Sea of Clouds 1"))
        assertEquals("Apollo 11", Titles.cleanText("Apollo 11"))
    }

    @Test
    fun `dates at the start of NASA titles are removed`() {
        assertEquals("Hurricane Michael", Titles.cleanText("2021-05-03: Hurricane Michael"))
        assertEquals("Hurricane Michael", Titles.cleanText("2021-05-03 - Hurricane Michael"))
        assertEquals("Hurricane Michael", Titles.cleanText("May 3, 2021 — Hurricane Michael"))
        assertEquals("Hurricane Michael", Titles.cleanText("Oct. 10, 2018: Hurricane Michael"))
        assertEquals("Hurricane Michael", Titles.cleanText("3 May 2021 - Hurricane Michael"))
        assertEquals("Hurricane Michael", Titles.cleanText("05/03/2021 Hurricane Michael"))
        assertEquals("Hurricane Michael", Titles.cleanText("May 2021: Hurricane Michael"))
    }

    @Test
    fun `id followed by a date in brackets and dashes leaves just the text`() {
        assertEquals(
            "This long exposure photograph, taken from the International Space Station",
            Titles.cleanText("iss065e083929 (June 1, 2021) --- This long exposure photograph, taken from the International Space Station"),
        )
    }

    @Test
    fun `dates elsewhere in the text are kept`() {
        assertEquals("Photographed on May 3, 2021 from orbit", Titles.cleanText("Photographed on May 3, 2021 from orbit"))
        assertEquals("Hurricane Michael on Oct. 10", Titles.cleanText("Hurricane Michael on Oct. 10"))
    }

    @Test
    fun `whitespace is collapsed`() {
        assertEquals("A kelp forest off Anacapa Island", Titles.cleanText("  A   kelp\tforest\n off   Anacapa Island  "))
    }

    @Test
    fun `text without letters counts as missing`() {
        assertEquals("", Titles.cleanText("1234"))
        assertEquals("", Titles.cleanText("--- ... ---"))
        assertEquals("Тест", Titles.cleanText("Тест"))
        assertEquals("Айсберг в районе ЗФИ", Titles.cleanText("Айсберг в районе ЗФИ"))
    }

    @Test
    fun `cleaning is idempotent`() {
        val once = Titles.cleanText("iss065e083929 (June 1, 2021) --- A kelp forest - IMG_1234.jpg")
        assertEquals(once, Titles.cleanText(once))
    }

    // ---- Real data ----

    private val extension = Regex("\\.(mov|mp4|m4v|mkv|avi|webm|jpe?g|png|gif|webp|heic|tiff?)\\b", RegexOption.IGNORE_CASE)
    private val idLike =
        listOf(
            Regex("[A-Za-z]{2,6}\\d{2,4}-?[A-Za-z]-?\\d{4,}"),
            Regex("\\b[A-Za-z]{1,6}\\d{4,}\\b"),
            Regex("\\d{6,}"),
            Regex("_"),
            Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-"),
        )

    private fun assertClean(
        shown: CleanedTitle,
        what: String,
        hadText: Boolean,
    ) {
        listOf(shown.title, shown.subtitle).forEach { line ->
            assertFalse(extension.containsMatchIn(line), "File extension in '$line' ($what)")
            idLike.forEach { assertFalse(it.containsMatchIn(line), "ID-like token ${it.pattern} in '$line' ($what)") }
            assertEquals(line.trim().replace(Regex("\\s+"), " "), line, "Whitespace in '$line' ($what)")
        }
        if (hadText) assertTrue(shown.title.isNotBlank(), "Blank title ($what)")
        if (shown.title.isBlank()) assertEquals("", shown.subtitle, "Subtitle without title ($what)")
    }

    private fun bundled(name: String): List<JsonObject> {
        val file = listOf("src/main/res/raw/$name.json", "app/src/main/res/raw/$name.json").map(::File).first { it.exists() }
        return Json
            .parseToJsonElement(file.readText())
            .jsonObject["assets"]!!
            .jsonArray
            .map { it.jsonObject }
    }

    private fun JsonObject.str(key: String) = this[key]?.jsonPrimitive?.content.orEmpty()

    @Test
    fun `all bundled videos clean up`() {
        val counts = mutableMapOf<String, Int>()
        listOf("tvos26" to "Apple", "fireos8" to "Amazon", "comm1" to "Community 1", "comm2" to "Community 2").forEach { (file, name) ->
            val assets = bundled(file)
            counts[name] = assets.size
            assets.forEach {
                val title = it.str("title")
                val description = it.str("accessibilityLabel")
                val shown = Titles.clean(title, description)
                assertClean(shown, "$name: '$title' / '$description'", hadText = title.isNotBlank() || description.isNotBlank())
            }
        }
        println("Bundled videos: $counts total=${counts.values.sum()}")
        assertEquals(139, counts["Apple"])
        assertEquals(112, counts["Amazon"])
        assertEquals(38, counts["Community 1"]!! + counts["Community 2"]!!)
    }

    @Test
    fun `the pi photo feed cleans up`() {
        val text = javaClass.getResourceAsStream("/myrpi/launcher-sanitized.json")!!.bufferedReader().readText()
        val photos: JsonArray = Json.parseToJsonElement(text).jsonObject["photos"]!!.jsonArray
        assertTrue(photos.size >= 40)
        photos.map { it.jsonObject }.forEach {
            val title = it.str("title")
            val shown = Titles.clean(title, "")
            assertClean(shown, "${it.str("source")}: '$title'", hadText = title.isNotBlank())
            println("PHOTO ${it.str("source")}: '$title' -> '${shown.title}'")
        }
    }
}
