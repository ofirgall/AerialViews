package com.neilturner.aerialviews.myrpi.panel

import android.view.KeyEvent
import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.mix.MixFilters
import com.neilturner.aerialviews.myrpi.mix.MixFilters.Filter
import com.neilturner.aerialviews.myrpi.panel.FilterPageLayout.Entry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

private const val KEY_D = KeyEvent.KEYCODE_DPAD_DOWN
private const val KEY_U = KeyEvent.KEYCODE_DPAD_UP
private const val KEY_L = KeyEvent.KEYCODE_DPAD_LEFT
private const val KEY_R = KeyEvent.KEYCODE_DPAD_RIGHT
private const val KEY_OK = KeyEvent.KEYCODE_DPAD_CENTER

@DisplayName("Advanced filters page: layout and scrolling")
internal class FilterPageLayoutTest {
    private val rows = MixFilters.rows
    private val entries = FilterPageLayout.entries(rows)
    private val viewport = 400f

    @Test
    fun `a heading comes before the first row of each chip, and rows keep their order`() {
        assertEquals(PanelScene.entries.size, entries.count { it is Entry.Heading })
        assertEquals(rows.indices.toList(), entries.filterIsInstance<Entry.Item>().map { it.index })
        assertEquals(Entry.Heading(PanelScene.NATURE), entries.first())
        for ((i, e) in entries.withIndex()) {
            if (e is Entry.Heading) {
                val next = entries[i + 1] as Entry.Item
                assertEquals(e.chip, rows[next.index].chip)
            }
        }
    }

    @Test
    fun `the first row shows from the very top, heading included`() {
        assertEquals(0f, FilterPageLayout.top(entries, 0, 0f, viewport))
        assertEquals(0f, FilterPageLayout.top(entries, 0, 900f, viewport))
    }

    @Test
    fun `every row is fully in view wherever the focus goes, down and up`() {
        var top = 0f
        val order = rows.indices + rows.indices.reversed()
        for (focus in order) {
            top = FilterPageLayout.top(entries, focus, top, viewport)
            val at = entries.indexOfFirst { it is Entry.Item && it.index == focus }
            val start = entries.take(at).sumOf { it.heightDp.toDouble() }.toFloat()
            assertTrue(start >= top, "row $focus starts above the window")
            assertTrue(start + FilterPageLayout.ROW_DP <= top + viewport, "row $focus ends below the window")
        }
    }

    @Test
    fun `moving within the window does not scroll`() {
        val top = FilterPageLayout.top(entries, 2, 0f, viewport)
        assertEquals(0f, top)
        assertEquals(0f, FilterPageLayout.top(entries, 3, top, viewport))
    }

    @Test
    fun `the heading stays with the first row of its group, going down and going up`() {
        for (chip in PanelScene.entries.drop(1)) {
            val first = rows.indexOfFirst { it.chip == chip }
            val at = entries.indexOfFirst { it is Entry.Heading && it.chip == chip }
            val headingStart = entries.take(at).sumOf { it.heightDp.toDouble() }.toFloat()
            // Coming from above: the heading is at or after the top edge
            val down = FilterPageLayout.top(entries, first, headingStart + 1000f, viewport)
            assertTrue(down <= headingStart, "$chip heading cut at the top (coming from below)")
            val up = FilterPageLayout.top(entries, first, 0f, viewport)
            assertTrue(
                up <= headingStart && headingStart + FilterPageLayout.HEADING_DP + FilterPageLayout.ROW_DP <= up + viewport,
                "$chip going down",
            )
        }
    }

    @Test
    fun `the last row sits at the bottom edge and no further`() {
        val total = entries.sumOf { it.heightDp.toDouble() }.toFloat()
        assertEquals(total - viewport, FilterPageLayout.top(entries, rows.size - 1, 0f, viewport))
    }

    @Test
    fun `a window taller than the page never scrolls`() {
        for (focus in rows.indices) assertEquals(0f, FilterPageLayout.top(entries, focus, 0f, 10_000f))
    }
}

@DisplayName("Advanced filters page: navigation and switches")
internal class FilterPageReducerTest {
    private val index = AppearanceSettings.categories.indexOfFirst { it.id == "filters" }

    private fun PanelState.press(key: Int) = PanelReducer.reduce(this, PanelEvent.Key(key, 0))

    private fun PanelState.go(vararg keys: Int) = keys.fold(this) { s, k -> s.press(k).state }

    private fun everything() =
        PanelState(
            scenesOn = PanelScene.entries.toSet(),
            sourcesOn = PanelSource.videos.toSet(),
        )

    private fun page(base: PanelState = everything()): PanelState {
        var s = PanelReducer.reduce(base, PanelEvent.Open(0)).state.go(KEY_R, KEY_R, KEY_OK)
        repeat(index) { s = s.go(KEY_D) }
        return s.go(KEY_OK)
    }

    private fun PanelState.onRow(row: Int): PanelState {
        var s = this
        repeat(row) { s = s.go(KEY_D) }
        return s
    }

    @Test
    fun `it is the last category and its rows are the filter rows`() {
        assertEquals(AppearanceSettings.categories.lastIndex, index)
        assertEquals("Advanced filters", AppearanceSettings.categories[index].title)
        val s = page()
        assertEquals(PanelPage.SETTINGS_PAGE, s.page)
        assertEquals(MixFilters.rows, s.categoryRows)
        assertEquals(PanelItem.Setting(MixFilters.rows[0]), s.selectedItem)
    }

    @Test
    fun `Up and Down move one row at a time through all of them and stop at the ends`() {
        var s = page()
        assertEquals(0, s.go(KEY_U).settingsRow)
        for (i in 1 until MixFilters.rows.size) {
            s = s.go(KEY_D)
            assertEquals(i, s.settingsRow)
        }
        assertEquals(MixFilters.rows.lastIndex, s.go(KEY_D).settingsRow)
        assertEquals(MixFilters.rows.lastIndex - 1, s.go(KEY_U).settingsRow)
    }

    @Test
    fun `OK flips the focused switch and saves the choice`() {
        val countryside = MixFilters.rows.indexOfFirst { it.filter == Filter.Tag("COUNTRYSIDE") }
        val r = page().onRow(countryside).press(KEY_OK)
        assertEquals(setOf("COUNTRYSIDE"), r.state.tagsOff)
        assertEquals(listOf(PanelEffect.ScenesChanged(PanelScene.entries.toSet(), setOf("COUNTRYSIDE"), emptySet())), r.effects)
        assertEquals(MixFilters.ChipState.PARTLY, r.state.chipState(PanelScene.NATURE))
        val back = r.state.press(KEY_OK)
        assertEquals(emptySet<String>(), back.state.tagsOff)
        assertEquals(MixFilters.ChipState.ON, back.state.chipState(PanelScene.NATURE))
    }

    @Test
    fun `a photo subject switch writes the subject`() {
        val lakes = MixFilters.rows.indexOfFirst { it.filter == Filter.Subject("lakes") }
        val s = page().onRow(lakes).press(KEY_OK).state
        assertEquals(setOf("lakes"), s.subjectsOff)
        assertEquals(emptySet<String>(), s.tagsOff)
    }

    @Test
    fun `Right switches on and Left off, as on any switch`() {
        val fire = MixFilters.rows.indexOfFirst { it.filter == Filter.Tag("FIRE") }
        var s = page().onRow(fire)
        assertTrue(s.press(KEY_R).effects.isEmpty())
        s = s.go(KEY_L)
        assertEquals(setOf("FIRE"), s.tagsOff)
        assertTrue(s.press(KEY_L).effects.isEmpty())
        assertEquals(emptySet<String>(), s.go(KEY_R).tagsOff)
    }

    @Test
    fun `coast's two rows are one switch`() {
        val rows =
            MixFilters.rows
                .withIndex()
                .filter { it.value.filter == Filter.Subject("coast") }
                .map { it.index }
        assertEquals(2, rows.size)
        val s = page().onRow(rows[0]).press(KEY_OK).state
        assertFalse(MixFilters.on(s.filters, Filter.Subject("coast")))
        assertEquals(setOf("coast"), s.subjectsOff)
        val other = s.onRow(0).copy(rowMemory = mapOf(index to rows[1]))
        assertEquals(setOf<String>(), other.press(KEY_OK).state.subjectsOff)
    }

    @Test
    fun `pressing a chip on the sources sheet is the group switch`() {
        val partly = page().onRow(MixFilters.rows.indexOfFirst { it.filter == Filter.Tag("WATERFALL") }).press(KEY_OK).state
        val sheet = partly.copy(page = PanelPage.SOURCES, selection = PanelSelection(PanelLayout.ROW_SCENES, 0))
        assertEquals(PanelItem.Scene(PanelScene.NATURE), sheet.selectedItem)
        val all = sheet.press(KEY_OK)
        assertEquals(emptySet<String>(), all.state.tagsOff)
        assertEquals(MixFilters.ChipState.ON, all.state.chipState(PanelScene.NATURE))
        val none = all.state.press(KEY_OK)
        assertEquals(MixFilters.ChipState.OFF, none.state.chipState(PanelScene.NATURE))
        assertFalse(PanelScene.NATURE in none.state.scenesOn)
        assertEquals(listOf(PanelEffect.ScenesChanged(none.state.scenesOn, none.state.tagsOff, none.state.subjectsOff)), none.effects)
    }

    @Test
    fun `closing after a fine change says the scenes changed, and not after none`() {
        val fire = MixFilters.rows.indexOfFirst { it.filter == Filter.Tag("FIRE") }
        var s = page().onRow(fire).press(KEY_OK).state
        var r = PanelResult(s)
        while (r.state.open) r = r.state.press(KeyEvent.KEYCODE_BACK)
        assertEquals(listOf(PanelEffect.Close(changedSources = false, changedScenes = true)), r.effects)
        s = page().onRow(fire).go(KEY_OK, KEY_OK)
        r = PanelResult(s)
        while (r.state.open) r = r.state.press(KeyEvent.KEYCODE_BACK)
        assertEquals(listOf(PanelEffect.Close(changedSources = false, changedScenes = false)), r.effects)
    }

    @Test
    fun `the list says All on, or how many are off`() {
        val category = AppearanceSettings.categories[index]
        assertEquals("All on", everything().summary(category))
        val s = everything().copy(tagsOff = setOf("FIRE", "PATTERNS"), subjectsOff = setOf("coast"), scenesOn = PanelScene.entries.toSet())
        assertEquals("3 off", s.summary(category))
        // The other categories still say what they did
        assertEquals(
            AppearanceSettings.summary(AppearanceSettings.categories[0], s::stepped, s::toggled),
            s.summary(AppearanceSettings.categories[0]),
        )
    }

    @Test
    fun `the hint on a filter row says what the page is for`() {
        val s = page()
        assertEquals("Switch single tags and photo subjects; the line under each says which sources it affects", SettingsHints.of(s))
        assertEquals(SettingsHints.FILTERS, SettingsHints.of(s.go(KEY_D, KEY_D)))
    }
}
