package com.neilturner.aerialviews.myrpi.panel

import android.view.KeyEvent.KEYCODE_BACK
import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.description.Preview
import com.neilturner.aerialviews.myrpi.mix.MixFilters
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PanelReducerTest {
    /** Opened with the Sources sheet showing and its first card selected, where most tests work. */
    private fun opened(
        base: PanelState = PanelState(),
        now: Long = 0,
    ) = rawOpen(base, now).copy(page = PanelPage.SOURCES, selection = PanelSelection(PanelLayout.ROW_VIDEOS, 0))

    private fun rawOpen(
        base: PanelState = PanelState(),
        now: Long = 0,
    ) = PanelReducer.reduce(base, PanelEvent.Open(now)).state

    private fun PanelState.press(
        key: Int,
        now: Long = 0,
    ) = PanelReducer.reduce(this, PanelEvent.Key(key, now))

    /** Back until the panel is closed; the result of the last press. */
    private fun PanelState.backOut(): PanelResult {
        var r = PanelResult(this)
        while (r.state.open) r = r.state.press(KEY_BACK)
        return r
    }

    private fun PanelState.at(
        row: Int,
        col: Int,
    ) = copy(selection = PanelSelection(row, col))

    @Test
    fun `opening shows the bar alone with Pause selected`() {
        val s = rawOpen()
        assertTrue(s.open)
        assertEquals(PanelPage.BAR, s.page)
        assertEquals(PanelSurface.BAR, s.surface)
        assertEquals(PanelItem.Button(PanelButton.PAUSE), s.selectedItem)
    }

    private val ids = listOf("bing", "chromecast", "commons", "earth_view", "nasa")
    private val photo = ids.map { PanelSource.Photo(it) }
    private val infoAll = photo.associateWith { SourceInfo(10) } + PanelSource.videos.associateWith { SourceInfo(10) }

    /** Feed loaded: five photo cards, all on, all three videos on. */
    private fun withPhotos(
        on: Set<PanelSource> = PanelSource.videos.toSet() + photo,
        info: Map<PanelSource, SourceInfo> = infoAll,
    ) = PanelState(sourcesOn = on, photoIds = ids, sourceInfo = info)

    @Test
    fun `left and right move within a row and stop at the edges`() {
        var s = opened(withPhotos())
        s = s.press(KEY_L).state
        assertEquals(0, s.selection.col)
        repeat(5) { s = s.press(KEY_R).state }
        assertEquals(PanelSelection(1, 3), s.selection)
        s = s.at(2, 0).press(KEY_L).state
        assertEquals(PanelSelection(2, 0), s.selection)
        repeat(6) { s = s.press(KEY_R).state }
        assertEquals(PanelSelection(2, 4), s.selection)
        s = s.at(3, 6).press(KEY_R).state
        assertEquals(PanelSelection(3, 6), s.selection)
        // The video row ends with the Advanced filters button, one column after Community
        s = s.at(1, 2).press(KEY_R).state
        assertEquals(PanelSelection(1, 3), s.selection)
        s = s.press(KEY_R).state
        assertEquals(PanelSelection(1, 3), s.selection)
        s = s.at(0, 0).press(KEY_L).state
        assertEquals(PanelSelection(0, 0), s.selection)
        s = s.at(0, 3).press(KEY_R).state
        assertEquals(PanelSelection(0, 3), s.selection)
    }

    @Test
    fun `up and down go through the buttons, videos, photos and scenes and stop at the ends`() {
        var s = opened(withPhotos())
        assertEquals(PanelLayout.ROW_VIDEOS, s.selection.row)
        s = s.press(KEY_U).state
        assertEquals(PanelLayout.ROW_BUTTONS, s.selection.row)
        assertEquals(
            PanelLayout.ROW_BUTTONS,
            s
                .press(KEY_U)
                .state.selection.row,
        )
        repeat(3) { s = s.press(KEY_D).state }
        assertEquals(PanelLayout.ROW_SCENES, s.selection.row)
        // Down from the scene chips opens Filters rather than stopping
        assertEquals(PanelPage.FILTERS, s.press(KEY_D).state.page)
        assertEquals(
            PanelLayout.ROW_PHOTOS,
            s
                .press(KEY_U)
                .state.selection.row,
        )
    }

    @Test
    fun `columns keep their relative place when changing rows`() {
        val base = withPhotos()
        // Videos (3) to photos (5)
        assertEquals(
            PanelSelection(2, 0),
            opened(base)
                .at(1, 0)
                .press(KEY_D)
                .state.selection,
        )
        assertEquals(
            PanelSelection(2, 2),
            opened(base)
                .at(1, 1)
                .press(KEY_D)
                .state.selection,
        )
        assertEquals(
            PanelSelection(2, 4),
            opened(base)
                .at(1, 2)
                .press(KEY_D)
                .state.selection,
        )
        // Photos (5) back to videos (3)
        assertEquals(
            PanelSelection(1, 1),
            opened(base)
                .at(2, 2)
                .press(KEY_U)
                .state.selection,
        )
        assertEquals(
            PanelSelection(1, 2),
            opened(base)
                .at(2, 4)
                .press(KEY_U)
                .state.selection,
        )
        // Photos (5) to scenes (7)
        assertEquals(
            PanelSelection(3, 6),
            opened(base)
                .at(2, 4)
                .press(KEY_D)
                .state.selection,
        )
        assertEquals(
            PanelSelection(3, 0),
            opened(base)
                .at(2, 0)
                .press(KEY_D)
                .state.selection,
        )
        assertEquals(
            PanelSelection(2, 4),
            opened(base)
                .at(3, 6)
                .press(KEY_U)
                .state.selection,
        )
        // Between the bar and the sheet the column doesn't carry over: down enters the first item
        assertEquals(
            PanelSelection(1, 0),
            opened(base)
                .at(0, 3)
                .press(KEY_D)
                .state.selection,
        )
    }

    @Test
    fun `before the feed is loaded the photo row has one Photos card`() {
        val s = opened().at(1, 1)
        assertEquals(listOf(PanelSource.PhotosPlaceholder), s.photoCards)
        val down = s.press(KEY_D).state
        assertEquals(PanelSelection(2, 0), down.selection)
        assertEquals(PanelItem.Source(PanelSource.PhotosPlaceholder), down.selectedItem)
        assertEquals(PanelSelection(2, 0), down.press(KEY_R).state.selection)
    }

    @Test
    fun `the feed loading swaps in one card per source and keeps the videos`() {
        val loaded =
            PanelReducer
                .reduce(opened().at(2, 0), PanelEvent.PhotoSourcesLoaded(ids, setOf("bing", "nasa")))
                .state
        assertEquals(photo, loaded.photoCards)
        assertEquals(PanelSource.videos.toSet() + PanelSource.Photo("bing") + PanelSource.Photo("nasa"), loaded.sourcesOn)
        assertEquals(PanelItem.Source(PanelSource.Photo("bing")), loaded.selectedItem)
        // Nothing changed for the panel's close
        assertEquals(loaded.sourcesOn, loaded.sourcesAtOpen)
        // Photos going away again (Pi unreachable): placeholder, and a selection past the end moves back
        val gone = PanelReducer.reduce(loaded.at(2, 4), PanelEvent.PhotoSourcesLoaded(emptyList(), emptySet())).state
        assertEquals(listOf(PanelSource.PhotosPlaceholder), gone.photoCards)
        assertEquals(PanelSelection(2, 0), gone.selection)
        assertEquals(PanelSource.videos.toSet(), gone.sourcesOn)
    }

    @Test
    fun `OK on a photo card toggles that source and saves`() {
        val s = opened(withPhotos()).at(2, 4) // NASA
        val off = s.press(KEY_OK)
        assertFalse(PanelSource.Photo("nasa") in off.state.sourcesOn)
        assertTrue(PanelSource.Photo("bing") in off.state.sourcesOn)
        assertEquals(listOf(PanelEffect.SourcesChanged(off.state.sourcesOn)), off.effects)
        val on = off.state.press(KEY_OK)
        assertTrue(PanelSource.Photo("nasa") in on.state.sourcesOn)
        assertEquals(
            listOf(PanelEffect.Close(changedSources = false, changedScenes = false)),
            on.state.backOut().effects,
        )
    }

    @Test
    fun `the last source counts videos and photos together`() {
        // Videos all off, one photo source on: it is the last one
        val onlyPhoto = withPhotos(on = setOf(PanelSource.Photo("bing")))
        val r = opened(onlyPhoto).at(2, 0).press(KEY_OK)
        assertEquals(setOf<PanelSource>(PanelSource.Photo("bing")), r.state.sourcesOn)
        assertEquals(PanelState.MSG_ONE_SOURCE, r.state.message)
        assertTrue(r.effects.isEmpty())
        // One video and one photo on: either can go
        val both = withPhotos(on = setOf(PanelSource.APPLE, PanelSource.Photo("bing")))
        assertEquals(
            setOf<PanelSource>(PanelSource.Photo("bing")),
            opened(both)
                .at(1, 0)
                .press(KEY_OK)
                .state.sourcesOn,
        )
        assertEquals(
            setOf<PanelSource>(PanelSource.APPLE),
            opened(both)
                .at(2, 0)
                .press(KEY_OK)
                .state.sourcesOn,
        )
        // The only video on, no photo source on: it stays
        val video = withPhotos(on = setOf(PanelSource.AMAZON))
        assertEquals(
            PanelState.MSG_ONE_SOURCE,
            opened(video)
                .at(1, 1)
                .press(KEY_OK)
                .state.message,
        )
        // Another photo source can be switched on after, and then the video can go
        val next = opened(video).at(2, 1).press(KEY_OK).state
        assertEquals(setOf(PanelSource.AMAZON, PanelSource.Photo("chromecast")), next.sourcesOn)
        assertFalse(
            PanelSource.AMAZON in
                next
                    .at(1, 1)
                    .press(KEY_OK)
                    .state.sourcesOn,
        )
    }

    @Test
    fun `the placeholder says loading, no photos or not available and changes nothing`() {
        val loading = opened().at(2, 0).press(KEY_OK)
        assertEquals(PanelState.MSG_LOADING, loading.state.message)
        assertTrue(loading.effects.isEmpty())
        val unreachable = PanelState(sourceInfo = mapOf(PanelSource.PhotosPlaceholder to SourceInfo(available = false)))
        assertEquals(
            PanelState.MSG_NOT_AVAILABLE,
            opened(unreachable)
                .at(2, 0)
                .press(KEY_OK)
                .state.message,
        )
        val empty = PanelState(sourceInfo = mapOf(PanelSource.PhotosPlaceholder to SourceInfo(count = 0)))
        assertEquals(
            PanelState.MSG_NO_PHOTOS,
            opened(empty)
                .at(2, 0)
                .press(KEY_OK)
                .state.message,
        )
    }

    @Test
    fun `OK on a source toggles it and saves`() {
        val r = opened().press(KEY_OK)
        assertFalse(PanelSource.APPLE in r.state.sourcesOn)
        assertEquals(listOf(PanelEffect.SourcesChanged(r.state.sourcesOn)), r.effects)
        val back = r.state.press(KEY_OK)
        assertTrue(PanelSource.APPLE in back.state.sourcesOn)
    }

    @Test
    fun `OK on a scene toggles it and saves`() {
        val r = opened().at(3, 3).press(KEY_OK) // City, off by default
        assertTrue(PanelScene.CITY in r.state.scenesOn)
        assertEquals(listOf(PanelEffect.ScenesChanged(r.state.scenesOn)), r.effects)
        assertFalse(
            PanelScene.CITY in
                r.state
                    .press(KEY_OK)
                    .state.scenesOn,
        )
    }

    @Test
    fun `the last source stays on with a message`() {
        val s = opened(PanelState(sourcesOn = setOf(PanelSource.AMAZON))).at(1, 1)
        val r = s.press(KEY_OK)
        assertEquals(setOf(PanelSource.AMAZON), r.state.sourcesOn)
        assertEquals("One source is needed", r.state.message)
        assertTrue(r.effects.isEmpty())
        // moving clears the message
        assertEquals(
            null,
            r.state
                .press(KEY_R)
                .state.message,
        )
    }

    @Test
    fun `a source that is on but not available doesn't count as the last one`() {
        val base =
            PanelState(
                photoIds = listOf("bing"),
                sourcesOn = setOf(PanelSource.APPLE, PanelSource.Photo("bing")),
                sourceInfo = mapOf(PanelSource.Photo("bing") to SourceInfo(available = false)),
            )
        val r = opened(base).press(KEY_OK)
        assertTrue(PanelSource.APPLE in r.state.sourcesOn)
        assertEquals(PanelState.MSG_ONE_SOURCE, r.state.message)
    }

    @Test
    fun `an unavailable source can't be switched`() {
        val base = PanelState(photoIds = listOf("bing"), sourceInfo = mapOf(PanelSource.Photo("bing") to SourceInfo(available = false)))
        val r = opened(base).at(2, 0).press(KEY_OK)
        assertEquals(base.sourcesOn, r.state.sourcesOn)
        assertEquals(PanelState.MSG_NOT_AVAILABLE, r.state.message)
        assertTrue(r.effects.isEmpty())
    }

    @Test
    fun `info and messages from outside are kept`() {
        var s = opened()
        s = PanelReducer.reduce(s, PanelEvent.SourceInfoChanged(mapOf(PanelSource.APPLE to SourceInfo(139)))).state
        s = PanelReducer.reduce(s, PanelEvent.SourceInfoChanged(mapOf(PanelSource.AMAZON to SourceInfo(112)))).state
        assertEquals(139, s.info(PanelSource.APPLE).count)
        assertEquals(112, s.info(PanelSource.AMAZON).count)
        s = PanelReducer.reduce(s, PanelEvent.ShowMessage("Nothing matches")).state
        assertEquals("Nothing matches", s.message)
    }

    @Test
    fun `back closes and reports what changed`() {
        var s = opened().press(KEY_OK).state // Apple off
        val r = s.backOut()
        assertFalse(r.state.open)
        assertEquals(listOf(PanelEffect.Close(changedSources = true, changedScenes = false)), r.effects)
        // Turned off and on again: nothing changed
        s =
            opened()
                .press(KEY_OK)
                .state
                .press(KEY_OK)
                .state
        assertEquals(
            listOf(PanelEffect.Close(changedSources = false, changedScenes = false)),
            s.backOut().effects,
        )
        s = opened().at(3, 3).press(KEY_OK).state
        assertEquals(
            listOf(PanelEffect.Close(changedSources = false, changedScenes = true)),
            s.backOut().effects,
        )
    }

    @Test
    fun `reopening starts again on the bar with the choices kept`() {
        val closed =
            opened()
                .at(3, 3)
                .press(KEY_OK)
                .state
                .backOut()
                .state
        val s = rawOpen(closed, 50)
        assertEquals(PanelLayout.opening, s.selection)
        assertTrue(PanelScene.CITY in s.scenesOn)
    }

    @Test
    fun `tick and keys do nothing while closed`() {
        val s = PanelState()
        assertEquals(PanelResult(s), PanelReducer.reduce(s, PanelEvent.Tick(99_999)))
        assertEquals(PanelResult(s), s.press(KEY_OK))
    }

    @Test
    fun `the pause button follows the screensaver when a new item starts`() {
        var s = opened().copy(paused = true)
        s = PanelReducer.reduce(s, PanelEvent.PlaybackPaused(false)).state
        assertFalse(s.paused)
        assertTrue(s.open)
    }

    private companion object {
        const val KEY_U = KEYCODE_DPAD_UP
        const val KEY_D = KEYCODE_DPAD_DOWN
        const val KEY_L = KEYCODE_DPAD_LEFT
        const val KEY_R = KEYCODE_DPAD_RIGHT
        const val KEY_OK = KEYCODE_DPAD_CENTER
        const val KEY_BACK = KEYCODE_BACK
        const val KEYCODE_VOLUME_UP = 24
    }

    private fun PanelState.go(vararg keys: Int): PanelState = keys.fold(this) { st, k -> st.press(k).state }

    private fun PanelState.tick(now: Long) = PanelReducer.reduce(this, PanelEvent.Tick(now)).state

    // --- The bar ---

    @Test
    fun `the bar is Pause, Sources, Settings and Google screensaver`() {
        assertEquals(
            listOf(PanelButton.PAUSE, PanelButton.SOURCES, PanelButton.SETTINGS, PanelButton.GOOGLE_SCREENSAVER),
            PanelLayout.buttons,
        )
    }

    @Test
    fun `left and right walk the four buttons and stop at the ends`() {
        var s = rawOpen()
        s = s.go(KEY_L)
        assertEquals(0, s.selection.col)
        s = s.go(KEY_R, KEY_R, KEY_R, KEY_R, KEY_R)
        assertEquals(PanelSelection(0, 3), s.selection)
        s = s.go(KEY_L, KEY_L, KEY_L, KEY_L)
        assertEquals(PanelSelection(0, 0), s.selection)
    }

    @Test
    fun `up and down do nothing on the bar`() {
        val s = rawOpen()
        assertEquals(s.selection, s.go(KEY_D).selection)
        assertEquals(s.selection, s.go(KEY_U).selection)
    }

    @Test
    fun `OK on Pause toggles it`() {
        val r = rawOpen().press(KEY_OK)
        assertTrue(r.state.paused)
        assertEquals(listOf(PanelEffect.TogglePause(true)), r.effects)
        assertEquals(listOf(PanelEffect.TogglePause(false)), r.state.press(KEY_OK).effects)
    }

    @Test
    fun `OK on Sources opens the sheet with its first card selected`() {
        val r = rawOpen().go(KEY_R).press(KEY_OK)
        assertEquals(PanelPage.SOURCES, r.state.page)
        assertEquals(PanelSurface.BAR, r.state.surface)
        assertEquals(PanelSelection(PanelLayout.ROW_VIDEOS, 0), r.state.selection)
        assertTrue(r.effects.isEmpty())
    }

    @Test
    fun `OK on Settings opens the category list on the side`() {
        val r = rawOpen().go(KEY_R, KEY_R).press(KEY_OK)
        assertEquals(PanelPage.SETTINGS_LIST, r.state.page)
        assertEquals(PanelSurface.SIDE, r.state.surface)
        assertEquals(PanelItem.Category(0), r.state.selectedItem)
        assertTrue(r.effects.isEmpty())
    }

    @Test
    fun `up from the Sources sheet's first row goes to its bar button, and down goes back in`() {
        val src = rawOpen().go(KEY_R, KEY_OK, KEY_U)
        assertEquals(PanelPage.SOURCES, src.page)
        assertEquals(PanelSelection(0, 1), src.selection)
        assertEquals(PanelSelection(1, 0), src.go(KEY_D).selection)
    }

    @Test
    fun `OK on Google screensaver closes the panel and asks to start it`() {
        val r = rawOpen().go(KEY_R, KEY_R, KEY_R).press(KEY_OK)
        assertFalse(r.state.open)
        assertEquals(listOf(PanelEffect.Close(false, false), PanelEffect.OpenDefaultScreensaver), r.effects)
    }

    @Test
    fun `without the permission Google screensaver says not available and does nothing else`() {
        val r = rawOpen(PanelState(defaultSaverAvailable = false)).go(KEY_R, KEY_R, KEY_R).press(KEY_OK)
        assertTrue(r.state.open)
        assertEquals(PanelState.MSG_NOT_AVAILABLE, r.state.message)
        assertTrue(r.effects.isEmpty())
    }

    // --- Back, one level at a time ---

    @Test
    fun `back from Sources goes to the bar with Sources selected, then closes`() {
        val bar = rawOpen().go(KEY_R, KEY_OK, KEY_D).press(KEY_BACK)
        assertTrue(bar.state.open)
        assertEquals(PanelPage.BAR, bar.state.page)
        assertEquals(PanelSelection(0, 1), bar.state.selection)
        assertTrue(bar.effects.isEmpty())
        val closed = bar.state.press(KEY_BACK)
        assertFalse(closed.state.open)
        assertEquals(listOf(PanelEffect.Close(false, false)), closed.effects)
    }

    @Test
    fun `back from a category page goes to the list with that category selected, then the bar with Settings selected, then closes`() {
        val page = settingsPage(3) // Bottom fade
        assertEquals(PanelPage.SETTINGS_PAGE, page.page)
        val list = page.press(KEY_BACK)
        assertEquals(PanelPage.SETTINGS_LIST, list.state.page)
        assertEquals(PanelItem.Category(3), list.state.selectedItem)
        val bar = list.state.press(KEY_BACK)
        assertEquals(PanelPage.BAR, bar.state.page)
        assertEquals(PanelSurface.BAR, bar.state.surface)
        assertEquals(PanelSelection(0, 2), bar.state.selection)
        assertTrue(bar.effects.isEmpty())
        val closed = bar.state.press(KEY_BACK)
        assertFalse(closed.state.open)
        assertEquals(listOf(PanelEffect.Close(false, false)), closed.effects)
    }

    @Test
    fun `back keeps the choices made in Sources`() {
        val s = rawOpen().go(KEY_R, KEY_OK, KEY_OK, KEY_BACK, KEY_BACK)
        assertFalse(s.open)
        assertFalse(PanelSource.APPLE in s.sourcesOn)
    }

    // --- Settings: the list and the pages ---

    /** Settings open on the category list. */
    private fun settingsList(base: PanelState = PanelState()) = rawOpen(base).go(KEY_R, KEY_R, KEY_OK)

    /** Settings open on category [index]'s page, first row selected. */
    private fun settingsPage(
        index: Int,
        base: PanelState = PanelState(),
    ): PanelState {
        var s = settingsList(base)
        repeat(index) { s = s.go(KEY_D) }
        return s.go(KEY_OK)
    }

    private fun categoryOf(setting: Any) = AppearanceSettings.categories.indexOfFirst { setting in it.settings }

    /** Settings open on the page of [setting], with that row selected. */
    private fun onRow(
        setting: Any,
        base: PanelState = PanelState(),
    ): PanelState {
        var s = settingsPage(categoryOf(setting), base)
        repeat(s.categoryRows.indexOf(setting)) { s = s.go(KEY_D) }
        assertEquals(PanelItem.Setting(setting), s.selectedItem)
        return s
    }

    @Test
    fun `the list has six categories, no Advanced filters, and Up and Down stop at its ends`() {
        assertEquals(
            listOf("Info", "Clock", "Music", "Bottom fade", "Timing", "Transition"),
            AppearanceSettings.categories.map { it.title },
        )
        var s = settingsList()
        // Up from the first category does not go to the bar: it isn't on screen
        assertEquals(PanelItem.Category(0), s.go(KEY_U).selectedItem)
        assertEquals(PanelPage.SETTINGS_LIST, s.go(KEY_U).page)
        repeat(8) { s = s.go(KEY_D) }
        assertEquals(PanelItem.Category(5), s.selectedItem)
        s = s.go(KEY_U)
        assertEquals(PanelItem.Category(4), s.selectedItem)
    }

    @Test
    fun `OK on Transition opens its rows, and Right on Fade out saves the next 50 ms stop`() {
        val s = settingsPage(5)
        assertEquals(PanelPage.SETTINGS_PAGE, s.page)
        assertEquals(5, s.category)
        assertEquals(
            listOf("Style", "Fade out", "Fade in", "Black pause", "Curve"),
            s.categoryRows.filterIsInstance<AppearanceSettings.Stepped>().map { it.label },
        )
        assertEquals(AppearanceSettings.TRY_IT, s.categoryRows.last())
        val r = onRow(AppearanceSettings.FADE_OUT).press(KEY_R, 1_000)
        assertEquals(listOf(PanelEffect.AppearanceChanged("media_fade_out_duration", "350")), r.effects)
    }

    @Test
    fun `OK on Style switches to crossfade and dims the fade out and the black pause`() {
        val r = onRow(AppearanceSettings.TRANSITION_STYLE).press(KEY_OK, 1_000)
        assertEquals(listOf(PanelEffect.AppearanceChanged("transition_style", "crossfade")), r.effects)
        assertTrue(r.state.dimmed(AppearanceSettings.FADE_OUT))
        assertTrue(r.state.dimmed(AppearanceSettings.BLACK_PAUSE))
        assertFalse(r.state.dimmed(AppearanceSettings.FADE_IN))
        assertFalse(PanelState().dimmed(AppearanceSettings.FADE_OUT))
    }

    @Test
    fun `OK on Try it asks for the next item and changes nothing else`() {
        val s = onRow(AppearanceSettings.TRY_IT)
        val r = s.press(KEY_OK, 1_000)
        assertEquals(listOf(PanelEffect.NextItem), r.effects)
        assertEquals(s.copy(lastInputAt = 1_000), r.state)
        assertTrue(r.state.open)
        assertEquals(PanelItem.Setting(AppearanceSettings.TRY_IT), r.state.selectedItem)
    }

    @Test
    fun `a held OK on Try it asks once, Left and Right do nothing`() {
        val s = onRow(AppearanceSettings.TRY_IT)
        assertTrue(PanelReducer.reduce(s, PanelEvent.Key(KEYCODE_DPAD_CENTER, 1_000, repeat = true)).effects.isEmpty())
        assertTrue(s.press(KEY_L, 1_000).effects.isEmpty())
        assertTrue(s.press(KEY_R, 1_000).effects.isEmpty())
        assertEquals(s.selectedItem, s.press(KEY_R, 1_000).state.selectedItem)
    }

    @Test
    fun `Try it is focused and left like the other rows, and Back goes up`() {
        val s = onRow(AppearanceSettings.TRY_IT)
        assertEquals(PanelItem.Setting(AppearanceSettings.TRY_IT), s.go(KEY_D).selectedItem)
        assertEquals(PanelItem.Setting(AppearanceSettings.TRY_IT), s.go(KEY_U).go(KEY_D).selectedItem)
        assertEquals(PanelPage.SETTINGS_LIST, s.go(KEY_BACK).page)
        assertFalse(PanelReducer.reduce(s, PanelEvent.Tick(s.lastInputAt + PanelState.PAGE_IDLE_MS + 1)).state.open)
    }

    @Test
    fun `left and right do nothing on the list`() {
        val s = settingsList()
        assertEquals(s, s.go(KEY_L, KEY_R))
    }

    @Test
    fun `OK on a category opens its page on the first row`() {
        for ((i, category) in AppearanceSettings.categories.withIndex()) {
            val s = settingsPage(i)
            assertEquals(PanelPage.SETTINGS_PAGE, s.page)
            assertEquals(i, s.category)
            assertEquals(0, s.settingsRow)
            assertEquals(PanelItem.Setting(category.settings.first()), s.selectedItem)
        }
    }

    @Test
    fun `up and down on a page stop at the first and last row`() {
        for ((i, category) in AppearanceSettings.categories.withIndex()) {
            var s = settingsPage(i)
            assertEquals(0, s.go(KEY_U).settingsRow)
            assertEquals(PanelPage.SETTINGS_PAGE, s.go(KEY_U).page)
            repeat(category.settings.size + 2) { s = s.go(KEY_D) }
            assertEquals(category.settings.size - 1, s.settingsRow)
            assertEquals(PanelItem.Setting(category.settings.last()), s.selectedItem)
        }
    }

    @Test
    fun `each category remembers its row while the panel stays open`() {
        var s = settingsPage(0).go(KEY_D, KEY_D, KEY_D) // Info, row 3
        s = s.go(KEY_BACK, KEY_D, KEY_OK, KEY_D) // Clock, row 1
        assertEquals(1, s.settingsRow)
        s = s.go(KEY_BACK, KEY_U, KEY_OK)
        assertEquals(0, s.category)
        assertEquals(3, s.settingsRow)
        s = s.go(KEY_BACK, KEY_D, KEY_OK)
        assertEquals(1, s.settingsRow)
    }

    @Test
    fun `a fresh open forgets the remembered rows and the category`() {
        val s = settingsPage(1).go(KEY_D, KEY_D, KEY_BACK, KEY_BACK, KEY_BACK, KEY_BACK)
        assertFalse(s.open)
        val again = rawOpen(s, 5).go(KEY_R, KEY_R, KEY_OK)
        assertEquals(0, again.category)
        assertEquals(PanelItem.Category(0), again.selectedItem)
        assertEquals(0, settingsPage(1, s).settingsRow)
    }

    @Test
    fun `every page has at most seven rows`() {
        for (c in AppearanceSettings.categories) assertTrue(c.settings.size <= 7, c.id)
    }

    // --- Settings: changing values ---

    @Test
    fun `right and left step a slider one stop and save it`() {
        var r = onRow(AppearanceSettings.TITLE_SIZE).press(KEY_R)
        assertEquals("34.5", r.state.stepped(AppearanceSettings.TITLE_SIZE))
        assertEquals(listOf(PanelEffect.AppearanceChanged("description_title_size", "34.5")), r.effects)
        r = r.state.press(KEY_L)
        assertEquals("34", r.state.stepped(AppearanceSettings.TITLE_SIZE))
        assertEquals(listOf(PanelEffect.AppearanceChanged("description_title_size", "34")), r.effects)
    }

    @Test
    fun `right means more on opacity and the timing sliders`() {
        var s = onRow(AppearanceSettings.INFO_OPACITY, PanelState(appearance = mapOf("description_opacity" to "70")))
        assertEquals("75", s.go(KEY_R).stepped(AppearanceSettings.INFO_OPACITY))
        assertEquals("65", s.go(KEY_L).stepped(AppearanceSettings.INFO_OPACITY))
        s = onRow(AppearanceSettings.PHOTO_TIME)
        assertEquals("35", s.go(KEY_R).stepped(AppearanceSettings.PHOTO_TIME))
    }

    @Test
    fun `a slider at either end does nothing and the panel stays open`() {
        var s = onRow(AppearanceSettings.TITLE_SIZE, PanelState(appearance = mapOf("description_title_size" to "59.5")))
        s = s.go(KEY_R) // 60, the last stop
        val end = s.press(KEY_R)
        assertEquals("60", end.state.stepped(AppearanceSettings.TITLE_SIZE))
        assertTrue(end.effects.isEmpty())
        assertTrue(end.state.open)
        s = onRow(AppearanceSettings.TITLE_SIZE, PanelState(appearance = mapOf("description_title_size" to "16.5")))
        s = s.go(KEY_L, KEY_L) // 16, off
        assertEquals("off", s.stepped(AppearanceSettings.TITLE_SIZE))
        val start = s.press(KEY_L)
        assertEquals("off", start.state.stepped(AppearanceSettings.TITLE_SIZE))
        assertTrue(start.effects.isEmpty())
        assertTrue(start.state.open)
        assertEquals(PanelPage.SETTINGS_PAGE, start.state.page)
    }

    @Test
    fun `the video limit steps to No limit at its last stop`() {
        var s = onRow(AppearanceSettings.VIDEO_LIMIT, PanelState(appearance = mapOf("playback_max_video_length" to "600")))
        s = s.go(KEY_R)
        assertEquals("0", s.stepped(AppearanceSettings.VIDEO_LIMIT))
        assertTrue(s.press(KEY_R).effects.isEmpty())
        assertEquals("600", s.go(KEY_L).stepped(AppearanceSettings.VIDEO_LIMIT))
    }

    @Test
    fun `OK on a slider does nothing`() {
        val r = onRow(AppearanceSettings.TITLE_SIZE).press(KEY_OK)
        assertEquals("34", r.state.stepped(AppearanceSettings.TITLE_SIZE))
        assertTrue(r.effects.isEmpty())
    }

    @Test
    fun `OK on a choice goes to the next option and wraps`() {
        var r = onRow(AppearanceSettings.CLOCK_CORNER).press(KEY_OK) // top_right to bottom_right
        assertEquals("bottom_right", r.state.stepped(AppearanceSettings.CLOCK_CORNER))
        assertEquals(listOf(PanelEffect.AppearanceChanged("clock_overlay_corner", "bottom_right")), r.effects)
        r = r.state.press(KEY_OK)
        assertEquals("top_left", r.state.stepped(AppearanceSettings.CLOCK_CORNER))
        r = r.state.press(KEY_OK)
        assertEquals("top_right", r.state.stepped(AppearanceSettings.CLOCK_CORNER))
    }

    @Test
    fun `left and right on a choice step without wrapping`() {
        var s = onRow(AppearanceSettings.CLOCK_FORMAT)
        val atStart = s.press(KEY_L)
        assertEquals("HOUR_12", atStart.state.stepped(AppearanceSettings.CLOCK_FORMAT))
        assertTrue(atStart.effects.isEmpty())
        s = s.go(KEY_R)
        assertEquals("HOUR_24", s.stepped(AppearanceSettings.CLOCK_FORMAT))
        val atEnd = s.press(KEY_R)
        assertEquals("HOUR_24", atEnd.state.stepped(AppearanceSettings.CLOCK_FORMAT))
        assertTrue(atEnd.effects.isEmpty())
    }

    @Test
    fun `OK on the switch flips it and saves`() {
        var r = onRow(AppearanceSettings.LOOP_VIDEO).press(KEY_OK)
        assertTrue(r.state.toggled(AppearanceSettings.LOOP_VIDEO))
        assertEquals(listOf(PanelEffect.AppearanceChanged("loop_until_skipped", "true")), r.effects)
        r = r.state.press(KEY_OK)
        assertFalse(r.state.toggled(AppearanceSettings.LOOP_VIDEO))
        assertEquals(listOf(PanelEffect.AppearanceChanged("loop_until_skipped", "false")), r.effects)
    }

    @Test
    fun `values loaded from the store show on the page`() {
        val s = PanelReducer.reduce(rawOpen(), PanelEvent.AppearanceLoaded(mapOf("description_title_size" to "27"))).state
        assertEquals("27", s.stepped(AppearanceSettings.TITLE_SIZE))
        assertEquals("18", s.stepped(AppearanceSettings.TEXT_SIZE))
    }

    // --- Held keys ---

    private fun PanelState.held(
        key: Int,
        now: Long,
    ) = PanelReducer.reduce(this, PanelEvent.Key(key, now, repeat = true))

    @Test
    fun `a held Left or Right steps a slider about every 200 ms at first`() {
        var s = onRow(AppearanceSettings.PHOTO_TIME, PanelState(appearance = mapOf("slideshow_speed" to "10")))
        s = s.press(KEY_R, now = 1_000).state // the first press steps at once
        assertEquals("15", s.stepped(AppearanceSettings.PHOTO_TIME))
        var r = s.held(KEY_R, 1_050)
        assertEquals("15", r.state.stepped(AppearanceSettings.PHOTO_TIME))
        assertTrue(r.effects.isEmpty())
        r = r.state.held(KEY_R, 1_189)
        assertEquals("15", r.state.stepped(AppearanceSettings.PHOTO_TIME))
        r = r.state.held(KEY_R, 1_200)
        assertEquals("20", r.state.stepped(AppearanceSettings.PHOTO_TIME))
        // The 200 ms count from the step that happened, not from the ignored repeats
        r = r.state.held(KEY_R, 1_300)
        assertEquals("20", r.state.stepped(AppearanceSettings.PHOTO_TIME))
        r = r.state.held(KEY_R, 1_400)
        assertEquals("25", r.state.stepped(AppearanceSettings.PHOTO_TIME))
    }

    /** Presses Right at [start] and holds it, giving every repeat in [times]; returns the times at which a step happened. */
    private fun holdSteps(
        start: Long,
        times: List<Long>,
        base: PanelState = PanelState(appearance = mapOf("slideshow_speed" to "5")),
    ): List<Long> {
        var s = onRow(AppearanceSettings.PHOTO_TIME, base).press(KEY_R, now = start).state
        val steps = mutableListOf(start)
        for (t in times) {
            val before = s.stepped(AppearanceSettings.PHOTO_TIME)
            s = s.held(KEY_R, t).state
            if (s.stepped(AppearanceSettings.PHOTO_TIME) != before) steps += t
        }
        return steps
    }

    @Test
    fun `the gap and the stops at each point of a hold`() {
        assertEquals(190L, PanelState.stepGapMs(0))
        assertEquals(190L, PanelState.stepGapMs(999))
        assertEquals(90L, PanelState.stepGapMs(1_000))
        assertEquals(90L, PanelState.stepGapMs(1_999))
        assertEquals(0L, PanelState.stepGapMs(2_000))
        assertEquals(1, PanelState.stopsPerStep(3_499))
        assertEquals(2, PanelState.stopsPerStep(3_500))
    }

    @Test
    fun `repeats a hair early still step in each part of a hold`() {
        var s = onRow(AppearanceSettings.PHOTO_TIME, PanelState(appearance = mapOf("slideshow_speed" to "5"))).press(KEY_R, now = 0).state
        s = s.held(KEY_R, 150).state // inside the first gap
        assertEquals("10", s.stepped(AppearanceSettings.PHOTO_TIME))
        s = s.held(KEY_R, 195).state // 5 ms early for 200: still steps
        assertEquals("15", s.stepped(AppearanceSettings.PHOTO_TIME))
        s = s.held(KEY_R, 1_000).state
        s = s.held(KEY_R, 1_095).state // 95 ms later, in the 100 ms part
        assertEquals("25", s.stepped(AppearanceSettings.PHOTO_TIME))
        s = s.held(KEY_R, 2_000).state
        s = s.held(KEY_R, 2_030).state // every repeat from 2 s
        assertEquals("35", s.stepped(AppearanceSettings.PHOTO_TIME))
        s = s.held(KEY_R, 3_500).state // two stops a repeat from 3.5 s
        assertEquals("45", s.stepped(AppearanceSettings.PHOTO_TIME))
    }

    @Test
    fun `holding crosses the 90-stop title slider in about 5 seconds`() {
        var s =
            onRow(AppearanceSettings.TITLE_SIZE, PanelState(appearance = mapOf("description_title_size" to "off")))
                .press(KEY_R, now = 0)
                .state
        // Like the remote: the first repeat after 500 ms, then about every 50 ms, a little early or late
        var t = 500L
        var n = 0
        while (s.stepped(AppearanceSettings.TITLE_SIZE) != "60" && t < 10_000) {
            s = s.held(KEY_R, t).state
            t += if (n++ % 2 == 0) 48 else 52
        }
        assertEquals("60", s.stepped(AppearanceSettings.TITLE_SIZE))
        assertTrue(t <= 5_500, "took $t ms")
    }

    @Test
    fun `a fresh press steps at once and restarts the acceleration`() {
        var s = onRow(AppearanceSettings.PHOTO_TIME, PanelState(appearance = mapOf("slideshow_speed" to "5"))).press(KEY_R, now = 0).state
        for (t in 100L..3_000L step 100) s = s.held(KEY_R, t).state // well into the 50 ms tier
        val before = s.stepped(AppearanceSettings.PHOTO_TIME)
        s = s.press(KEY_R, now = 3_010).state // released and pressed again: steps at once
        assertEquals(before.toInt() + 5, s.stepped(AppearanceSettings.PHOTO_TIME).toInt())
        val after = s.stepped(AppearanceSettings.PHOTO_TIME).toInt()
        s = s.held(KEY_R, 3_060).state // 50 ms later: back to a 200 ms gap
        assertEquals(after, s.stepped(AppearanceSettings.PHOTO_TIME).toInt())
        s = s.held(KEY_R, 3_210).state
        assertEquals(after + 5, s.stepped(AppearanceSettings.PHOTO_TIME).toInt())
    }

    @Test
    fun `a press at the end of a slider still starts a hold`() {
        var s = onRow(AppearanceSettings.PHOTO_TIME, PanelState(appearance = mapOf("slideshow_speed" to "300"))).press(KEY_R, now = 0).state
        assertEquals(0L, s.holdStartAt)
        s = s.press(KEY_L, now = 5_000).state
        assertEquals("295", s.stepped(AppearanceSettings.PHOTO_TIME))
        assertEquals(5_000L, s.holdStartAt)
    }

    @Test
    fun `up and down keep their own repeat rate`() {
        var s = onRow(AppearanceSettings.TITLE_SIZE)
        s = s.press(KEY_D, now = 0).state
        val row = s.settingsRow
        s = s.held(KEY_D, 60).state
        assertEquals(row, s.settingsRow)
    }

    @Test
    fun `a held key reaching the end of a slider stops there`() {
        var s =
            onRow(AppearanceSettings.TITLE_SIZE, PanelState(appearance = mapOf("description_title_size" to "58.5")))
                .press(KEY_R, now = 0)
                .state
        repeat(10) { s = s.held(KEY_R, 200L * (it + 1)).state }
        assertEquals("60", s.stepped(AppearanceSettings.TITLE_SIZE))
        assertTrue(s.open)
    }

    @Test
    fun `a new press after a repeat is not throttled`() {
        var s = onRow(AppearanceSettings.PHOTO_TIME, PanelState(appearance = mapOf("slideshow_speed" to "10")))
        s = s.press(KEY_R, now = 1_000).state
        s = s.press(KEY_R, now = 1_050).state // a separate press, not a repeat
        assertEquals("20", s.stepped(AppearanceSettings.PHOTO_TIME))
    }

    @Test
    fun `a held Up or Down moves at most every 120 ms`() {
        var s = settingsPage(0).press(KEY_D, now = 1_000).state
        assertEquals(1, s.settingsRow)
        s = s.held(KEY_D, 1_100).state
        assertEquals(1, s.settingsRow)
        s = s.held(KEY_D, 1_120).state
        assertEquals(2, s.settingsRow)
        s = s.held(KEY_D, 1_200).state
        assertEquals(2, s.settingsRow)
        s = s.held(KEY_D, 1_240).state
        assertEquals(3, s.settingsRow)
    }

    @Test
    fun `a held Up or Down is throttled on the list and the Sources sheet too`() {
        var s = settingsList().press(KEY_D, now = 1_000).state
        s = s.held(KEY_D, 1_050).state
        assertEquals(1, s.category)
        s = s.held(KEY_D, 1_120).state
        assertEquals(2, s.category)

        var src = rawOpen().go(KEY_R, KEY_OK).press(KEY_D, now = 2_000).state
        assertEquals(2, src.selection.row)
        src = src.held(KEY_D, 2_050).state
        assertEquals(2, src.selection.row)
        src = src.held(KEY_D, 2_120).state
        assertEquals(3, src.selection.row)
    }

    @Test
    fun `repeats of OK and Back do nothing`() {
        val toggle = onRow(AppearanceSettings.LOOP_VIDEO)
        assertFalse(toggle.held(KEY_OK, 5_000).state.toggled(AppearanceSettings.LOOP_VIDEO))
        assertTrue(toggle.held(KEY_OK, 5_000).effects.isEmpty())
        val choice = onRow(AppearanceSettings.CLOCK_CORNER)
        assertEquals("top_right", choice.held(KEY_OK, 5_000).state.stepped(AppearanceSettings.CLOCK_CORNER))
        val back = choice.held(KEY_BACK, 5_000)
        assertEquals(PanelPage.SETTINGS_PAGE, back.state.page)
        assertTrue(back.effects.isEmpty())
        assertTrue(rawOpen().held(KEY_BACK, 5_000).state.open)
    }

    @Test
    fun `repeats of Left and Right on a choice or a switch are ignored`() {
        val choice = onRow(AppearanceSettings.CLOCK_FORMAT)
        val r = choice.held(KEY_R, 9_000)
        assertEquals("HOUR_12", r.state.stepped(AppearanceSettings.CLOCK_FORMAT))
        assertTrue(r.effects.isEmpty())
        val toggle = onRow(AppearanceSettings.LOOP_VIDEO)
        assertFalse(toggle.held(KEY_R, 9_000).state.toggled(AppearanceSettings.LOOP_VIDEO))
    }

    @Test
    fun `a held Left or Right walks the bar's buttons no faster than a held Up or Down`() {
        var s = rawOpen().press(KEY_R, now = 0).state
        s = s.held(KEY_R, 60).state
        assertEquals(1, s.selection.col)
        s = s.held(KEY_R, 120).state
        assertEquals(2, s.selection.col)
    }

    // --- Idle limits and resuming ---

    @Test
    fun `the bar closes after 10 seconds, not before`() {
        val s = rawOpen(now = 1_000)
        assertEquals(10_000L, s.idleLimitMs)
        assertTrue(s.tick(10_999).open)
        val r = PanelReducer.reduce(s, PanelEvent.Tick(11_000))
        assertFalse(r.state.open)
        assertEquals(listOf(PanelEffect.Close(false, false)), r.effects)
    }

    @Test
    fun `Sources and Settings close after 60 seconds, not before`() {
        val sources = rawOpen(now = 0).go(KEY_R, KEY_OK)
        assertEquals(60_000L, sources.idleLimitMs)
        for (s in listOf(sources, settingsList(), settingsPage(1))) {
            assertEquals(60_000L, s.idleLimitMs)
            assertTrue(s.tick(59_999).open)
            assertFalse(s.tick(60_000).open)
        }
    }

    @Test
    fun `input resets the idle limit, even a key the panel ignores`() {
        var s = settingsPage(0)
        s = s.press(KEY_D, 50_000).state
        assertTrue(s.tick(109_999).open)
        assertFalse(s.tick(110_000).open)
        s = s.press(KEYCODE_VOLUME_UP, now = 100_000).state
        assertTrue(s.tick(159_999).open)
    }

    @Test
    fun `going back to the bar brings the short limit back`() {
        val s = settingsList().press(KEY_BACK, now = 30_000).state
        assertEquals(PanelPage.BAR, s.page)
        assertTrue(s.tick(39_999).open)
        assertFalse(s.tick(40_000).open)
    }

    @Test
    fun `an idle close keeps the choices made in Sources`() {
        val s = rawOpen(now = 0).go(KEY_R, KEY_OK).press(KEY_OK, 100).state
        val r = PanelReducer.reduce(s, PanelEvent.Tick(60_100))
        assertFalse(r.state.open)
        assertFalse(PanelSource.APPLE in r.state.sourcesOn)
        assertEquals(listOf(PanelEffect.Close(changedSources = true, changedScenes = false)), r.effects)
    }

    @Test
    fun `opening within a minute of an idle close returns to the same page, category and row`() {
        var s = settingsPage(1).go(KEY_D, KEY_D) // Clock, row 2
        s = s.press(KEY_R, now = 0).state
        val closed = s.tick(60_000)
        assertFalse(closed.open)
        val again = rawOpen(closed, now = 60_000 + 59_999)
        assertEquals(PanelPage.SETTINGS_PAGE, again.page)
        assertEquals(1, again.category)
        assertEquals(2, again.settingsRow)
        assertEquals(PanelItem.Setting(AppearanceSettings.CLOCK_FORMAT), again.selectedItem)
        assertEquals(PanelSurface.SIDE, again.surface)
        // and it is a live session: the idle clock runs from the opening
        assertTrue(again.tick(60_000 + 59_999 + 59_999).open)
        // going back goes through the list to the bar as usual
        assertEquals(PanelItem.Category(1), again.go(KEY_BACK).selectedItem)
    }

    @Test
    fun `opening within a minute restores the category list and the Sources sheet`() {
        val list = settingsList().go(KEY_D)
        val listAgain = rawOpen(list.tick(60_000), now = 70_000)
        assertEquals(PanelPage.SETTINGS_LIST, listAgain.page)
        assertEquals(PanelItem.Category(1), listAgain.selectedItem)

        val sources = rawOpen().go(KEY_R, KEY_OK, KEY_D, KEY_R)
        val sourcesAgain = rawOpen(sources.tick(60_000), now = 61_000)
        assertEquals(PanelPage.SOURCES, sourcesAgain.page)
        assertEquals(sources.selection, sourcesAgain.selection)
    }

    @Test
    fun `opening a minute or more after an idle close lands on Pause`() {
        val closed = settingsPage(1).go(KEY_D).tick(60_000)
        val late = rawOpen(closed, now = 120_001)
        assertEquals(PanelPage.BAR, late.page)
        assertEquals(PanelLayout.opening, late.selection)
        assertEquals(PanelItem.Button(PanelButton.PAUSE), late.selectedItem)
        assertEquals(0, late.category)
        assertEquals(0, late.settingsRow)
    }

    @Test
    fun `opening after a close by Back lands on Pause`() {
        val closed = settingsPage(1).go(KEY_D, KEY_BACK, KEY_BACK, KEY_BACK, KEY_BACK)
        assertFalse(closed.open)
        assertEquals(null, closed.resume)
        val again = rawOpen(closed, now = 5)
        assertEquals(PanelPage.BAR, again.page)
        assertEquals(PanelLayout.opening, again.selection)
    }

    @Test
    fun `an idle close on the bar is not resumed`() {
        val closed = rawOpen(now = 0).go(KEY_R).tick(10_000)
        assertFalse(closed.open)
        val again = rawOpen(closed, now = 11_000)
        assertEquals(PanelLayout.opening, again.selection)
    }

    @Test
    fun `a snapshot is used once`() {
        val closed = settingsPage(1).tick(60_000)
        val first = rawOpen(closed, now = 61_000)
        assertEquals(PanelPage.SETTINGS_PAGE, first.page)
        val second = rawOpen(first.go(KEY_BACK, KEY_BACK, KEY_BACK, KEY_BACK), now = 62_000)
        assertEquals(PanelPage.BAR, second.page)
    }

    // --- Filters: the sheet of tabs and cards under the scene chips ---

    /** The Sources sheet with the focus on [scene]'s chip. */
    private fun onChip(
        scene: PanelScene,
        base: PanelState = PanelState(),
    ) = opened(base).at(PanelLayout.ROW_SCENES, scene.ordinal)

    /** Filters open on [scene]'s tab. */
    private fun tab(
        scene: PanelScene,
        base: PanelState = PanelState(),
    ) = onChip(scene, base).go(KEY_D)

    private fun PanelState.card(
        row: Int,
        col: Int,
    ) = copy(filterSel = PanelSelection(row, col))

    private fun PanelState.item() = (selectedItem as PanelItem.Filter).filter

    @Test
    fun `Down on a scene chip opens its filters on its tab, from every chip`() {
        for (scene in PanelScene.entries) {
            val s = tab(scene)
            assertEquals(PanelPage.FILTERS, s.page, scene.name)
            assertEquals(scene, s.filterChip)
            assertEquals(PanelSelection(0, 0), s.filterSel)
            assertEquals(PanelItem.Scene(scene), s.selectedItem)
            // The same bottom sheet, not the side panel
            assertEquals(PanelSurface.BAR, s.surface)
        }
    }

    private val card = PanelSelection(PanelLayout.ROW_VIDEOS, PanelLayout.COL_FILTERS)

    @Test
    fun `Right from Community reaches the Advanced filters card, Left goes back`() {
        val s = opened().go(KEY_R, KEY_R, KEY_R)
        assertEquals(card, s.selection)
        assertEquals(PanelItem.AdvancedFilters, s.selectedItem)
        assertEquals(PanelSelection(1, 2), s.go(KEY_L).selection)
    }

    @Test
    fun `Up from the card goes to the bar's Sources button, Down to the last photo card`() {
        val s = withPhotos().let { opened(it).at(card.row, card.col) }
        assertEquals(PanelSelection(0, PanelLayout.colOf(PanelButton.SOURCES)), s.go(KEY_U).selection)
        assertEquals(PanelSelection(2, 4), s.go(KEY_D).selection)
        // and no move lands on the card from the photo row
        assertEquals(PanelSelection(1, 2), opened(withPhotos()).at(2, 4).go(KEY_U).selection)
    }

    @Test
    fun `OK on the card opens Filters on the tabs, on Nature at first and then the last tab used`() {
        val s = opened().at(card.row, card.col).go(KEY_OK)
        assertEquals(PanelPage.FILTERS, s.page)
        assertEquals(PanelScene.NATURE, s.filterChip)
        assertEquals(PanelSelection(0, 0), s.filterSel)
        val back = s.go(KEY_R, KEY_R, KEY_U)
        assertEquals(PanelPage.SOURCES, back.page)
        assertEquals(card, back.selection)
        // Opened again from the card: the last tab used
        val again = back.go(KEY_OK)
        assertEquals(PanelScene.BEACH, again.filterChip)
        assertEquals(PanelSelection(0, 0), again.filterSel)
    }

    @Test
    fun `from the card Back and Up return to the card, from a chip to the chip`() {
        val viaCard = opened().at(card.row, card.col).go(KEY_OK)
        assertEquals(card, viaCard.go(KEY_BACK).selection)
        assertEquals(card, viaCard.go(KEY_U).selection)
        // From a card inside Filters, Back goes to the card too
        assertEquals(card, viaCard.go(KEY_D, KEY_D, KEY_BACK).selection)
        // Entered by Down from a chip: back to that chip, even after using the card before
        val viaChip = viaCard.go(KEY_BACK).at(PanelLayout.ROW_SCENES, 4).go(KEY_D)
        assertEquals(PanelScene.SPACE, viaChip.filterChip)
        assertEquals(PanelSelection(PanelLayout.ROW_SCENES, 4), viaChip.go(KEY_BACK).selection)
        assertEquals(PanelSelection(PanelLayout.ROW_SCENES, 4), viaChip.go(KEY_U).selection)
    }

    @Test
    fun `an idle close in Filters opened from the card resumes with Back going to the card`() {
        val closed = opened().at(card.row, card.col).go(KEY_OK).tick(60_000)
        val again = rawOpen(closed, now = 61_000)
        assertEquals(PanelPage.FILTERS, again.page)
        assertEquals(card, again.go(KEY_BACK).selection)
    }

    @Test
    fun `Up on the tabs and Back from anywhere return to the same chip on Sources`() {
        val home = PanelSelection(PanelLayout.ROW_SCENES, PanelScene.CITY.ordinal)
        val up = tab(PanelScene.CITY).go(KEY_U)
        assertEquals(PanelPage.SOURCES, up.page)
        assertEquals(home, up.selection)
        assertEquals(home, tab(PanelScene.CITY).go(KEY_BACK).selection)
        // From a card, Back also goes straight to the chip
        val deep = tab(PanelScene.NATURE).go(KEY_D, KEY_D, KEY_R, KEY_D)
        assertTrue(deep.filterSel.row > 0)
        val back = deep.go(KEY_BACK)
        assertEquals(PanelPage.SOURCES, back.page)
        assertEquals(PanelSelection(PanelLayout.ROW_SCENES, PanelScene.NATURE.ordinal), back.selection)
        // then the bar, then closed
        assertEquals(PanelPage.BAR, back.go(KEY_BACK).page)
        assertFalse(
            back
                .go(KEY_BACK)
                .press(KEY_BACK)
                .state.open,
        )
        // and Sources then Down again opens the same scene
        assertEquals(PanelScene.NATURE, back.go(KEY_D).filterChip)
    }

    @Test
    fun `Left and Right on the tabs swap the scene and stop at the ends`() {
        var s = tab(PanelScene.NATURE)
        s = s.go(KEY_L)
        assertEquals(PanelScene.NATURE, s.filterChip)
        s = s.go(KEY_R)
        assertEquals(PanelScene.SEA, s.filterChip)
        assertEquals(PanelSelection(0, 0), s.filterSel)
        repeat(9) { s = s.go(KEY_R) }
        assertEquals(PanelScene.ABSTRACT, s.filterChip)
        assertEquals(PanelPage.FILTERS, s.page)
        // Back lands on the chip last shown
        assertEquals(PanelScene.ABSTRACT.ordinal, s.go(KEY_BACK).selection.col)
    }

    @Test
    fun `OK on a tab is the chip's group switch`() {
        val off = tab(PanelScene.NATURE).press(KEY_OK)
        assertEquals(MixFilters.ChipState.OFF, off.state.chipState(PanelScene.NATURE))
        assertEquals(listOf(PanelEffect.ScenesChanged(off.state.scenesOn, off.state.tagsOff, off.state.subjectsOff)), off.effects)
        val on = off.state.press(KEY_OK)
        assertEquals(MixFilters.ChipState.ON, on.state.chipState(PanelScene.NATURE))
        assertEquals(PanelPage.FILTERS, on.state.page)
        // The same press works on an off chip reached by the tabs
        assertEquals(MixFilters.ChipState.ON, tab(PanelScene.CITY).go(KEY_OK).chipState(PanelScene.CITY))
    }

    @Test
    fun `Down from a tab goes to the first card of the first row that has any`() {
        assertEquals(PanelSelection(1, 0), tab(PanelScene.NATURE).go(KEY_D).filterSel)
        assertEquals(MixFilters.Filter.Tag("NATURE"), tab(PanelScene.NATURE).go(KEY_D).item())
        // Aerial has no video tags: its first card is the first photo
        assertEquals(PanelSelection(2, 0), tab(PanelScene.AERIAL).go(KEY_D).filterSel)
        assertEquals(MixFilters.Filter.Subject("aerial"), tab(PanelScene.AERIAL).go(KEY_D).item())
        // Abstract has no photos
        assertEquals(PanelSelection(1, 0), tab(PanelScene.ABSTRACT).go(KEY_D).filterSel)
        assertEquals(MixFilters.Filter.Tag("PATTERNS"), tab(PanelScene.ABSTRACT).go(KEY_D).item())
    }

    @Test
    fun `OK on a card switches that filter and the chip follows`() {
        val s = tab(PanelScene.NATURE).go(KEY_D, KEY_R)
        assertEquals(MixFilters.Filter.Tag("COUNTRYSIDE"), s.item())
        val r = s.press(KEY_OK)
        assertEquals(setOf("COUNTRYSIDE"), r.state.tagsOff)
        assertEquals(MixFilters.ChipState.PARTLY, r.state.chipState(PanelScene.NATURE))
        assertEquals(1, r.effects.size)
        assertEquals(PanelPage.FILTERS, r.state.page)
        assertEquals(s.filterSel, r.state.filterSel)
        // OK again switches it back on
        assertEquals(
            emptySet<String>(),
            r.state
                .press(KEY_OK)
                .state.tagsOff,
        )
        // The last filter of a chip off turns the chip off
        val withAbstract = PanelState(scenesOn = PanelState().scenesOn + PanelScene.ABSTRACT)
        var abstract = tab(PanelScene.ABSTRACT, withAbstract).go(KEY_D, KEY_OK, KEY_R, KEY_OK)
        assertEquals(MixFilters.ChipState.OFF, abstract.chipState(PanelScene.ABSTRACT))
        abstract = abstract.go(KEY_U, KEY_U)
        assertEquals(PanelPage.SOURCES, abstract.page)
    }

    @Test
    fun `Left and Right in a card row stop at its ends`() {
        var s = tab(PanelScene.NATURE).go(KEY_D)
        s = s.go(KEY_L)
        assertEquals(PanelSelection(1, 0), s.filterSel)
        repeat(5) { s = s.go(KEY_R) }
        assertEquals(PanelSelection(1, 2), s.filterSel)
        // Second photo row has four cards
        s = s.card(3, 0)
        repeat(6) { s = s.go(KEY_R) }
        assertEquals(PanelSelection(3, 3), s.filterSel)
    }

    @Test
    fun `Up and Down snap between videos and photos by column`() {
        val nature = tab(PanelScene.NATURE)
        for ((v, p) in listOf(0 to 0, 1 to 2, 2 to 4)) {
            assertEquals(PanelSelection(2, p), nature.card(1, v).go(KEY_D).filterSel, "video $v")
        }
        for ((p, v) in listOf(0 to 0, 1 to 1, 2 to 1, 3 to 2, 4 to 2)) {
            assertEquals(PanelSelection(1, v), nature.card(2, p).go(KEY_U).filterSel, "photo $p")
        }
        // Row 1 to row 2 keeps the column, clamped to the last
        assertEquals(PanelSelection(3, 2), nature.card(2, 2).go(KEY_D).filterSel)
        assertEquals(PanelSelection(3, 3), nature.card(2, 4).go(KEY_D).filterSel)
        // Down from the last row stays
        assertEquals(PanelSelection(3, 3), nature.card(3, 3).go(KEY_D).filterSel)
    }

    @Test
    fun `Down then Up returns home, even when the column was clamped or snapped`() {
        val nature = tab(PanelScene.NATURE)
        for (v in 0..2) assertEquals(PanelSelection(1, v), nature.card(1, v).go(KEY_D, KEY_U).filterSel, "video $v")
        for (p in 0..4) {
            assertEquals(PanelSelection(2, p), nature.card(2, p).go(KEY_D, KEY_U).filterSel, "photo $p down")
            assertEquals(PanelSelection(2, p), nature.card(2, p).go(KEY_U, KEY_D).filterSel, "photo $p up")
        }
        // photo 4 down to row 2 (col 3), up again: col 4
        assertEquals(PanelSelection(2, 4), nature.card(2, 4).go(KEY_D, KEY_U).filterSel)
        // photo 3 up to video 2, down again: photo 3
        assertEquals(PanelSelection(2, 3), nature.card(2, 3).go(KEY_U, KEY_D).filterSel)
        // A sideways move forgets the old column: video 1 is over photo 2
        assertEquals(PanelSelection(2, 2), nature.card(2, 3).go(KEY_U, KEY_L, KEY_D).filterSel)
    }

    @Test
    fun `Up from the first card row goes to the tabs and empty rows are skipped`() {
        assertEquals(PanelSelection(0, 0), tab(PanelScene.NATURE).go(KEY_D, KEY_U).filterSel)
        // Aerial: Up from the photo row skips the empty video row
        assertEquals(PanelSelection(0, 0), tab(PanelScene.AERIAL).go(KEY_D, KEY_U).filterSel)
        assertEquals(PanelPage.FILTERS, tab(PanelScene.AERIAL).go(KEY_D, KEY_U).page)
        // Abstract: Down from the video row has nowhere to go
        assertEquals(PanelSelection(1, 1), tab(PanelScene.ABSTRACT).go(KEY_D, KEY_R, KEY_D).filterSel)
    }

    @Test
    fun `Coast is one switch drawn under Sea and Beach`() {
        val sea = tab(PanelScene.SEA).go(KEY_D, KEY_D)
        assertEquals(MixFilters.Filter.Subject("coast"), sea.item())
        val off = sea.go(KEY_OK)
        assertEquals(setOf("coast"), off.subjectsOff)
        assertEquals(MixFilters.ChipState.PARTLY, off.chipState(PanelScene.SEA))
        // Beach's tab shows the same: its check turns to a dash at once
        assertEquals(MixFilters.ChipState.PARTLY, off.chipState(PanelScene.BEACH))
        val beach = off.go(KEY_U, KEY_U, KEY_R).card(0, 0).go(KEY_D, KEY_D)
        assertEquals(PanelScene.BEACH, beach.filterChip)
        assertEquals(MixFilters.Filter.Subject("coast"), beach.item())
        assertFalse(MixFilters.on(beach.filters, beach.item()))
        // Switching it on from Beach brings it back under Sea
        val back = beach.go(KEY_OK)
        assertEquals(MixFilters.ChipState.ON, back.chipState(PanelScene.SEA))
        assertEquals(MixFilters.ChipState.ON, back.chipState(PanelScene.BEACH))
    }

    @Test
    fun `each scene remembers its card for the session`() {
        var s = tab(PanelScene.NATURE).go(KEY_D, KEY_D, KEY_R, KEY_R)
        assertEquals(PanelSelection(2, 2), s.filterSel)
        s = s.go(KEY_U, KEY_U) // video row, then the tabs
        assertEquals(PanelSelection(0, 0), s.filterSel)
        s = s.go(KEY_R, KEY_D) // Sea: first card
        assertEquals(PanelSelection(1, 0), s.filterSel)
        s = s.go(KEY_U, KEY_L, KEY_D) // Nature again: the remembered card
        assertEquals(PanelScene.NATURE, s.filterChip)
        assertEquals(PanelSelection(1, 1), s.filterSel)
        // It survives Back to Sources and in again
        s = s.go(KEY_BACK, KEY_D, KEY_D)
        assertEquals(PanelSelection(1, 1), s.filterSel)
        // and is forgotten by a fresh open
        val closed = s.go(KEY_BACK, KEY_BACK, KEY_BACK)
        assertFalse(closed.open)
        val fresh = rawOpen(closed, now = 500_000).copy(page = PanelPage.SOURCES).at(PanelLayout.ROW_SCENES, 0).go(KEY_D, KEY_D)
        assertEquals(PanelSelection(1, 0), fresh.filterSel)
    }

    @Test
    fun `an idle close inside Filters resumes on the same scene and card`() {
        val s = tab(PanelScene.SEA).go(KEY_D, KEY_D)
        val closed = s.tick(60_000)
        assertFalse(closed.open)
        assertEquals(PanelScene.SEA, closed.resume?.filterChip)
        assertEquals(PanelSelection(2, 0), closed.resume?.filterSel)
        val again = rawOpen(closed, now = 61_000)
        assertEquals(PanelPage.FILTERS, again.page)
        assertEquals(PanelScene.SEA, again.filterChip)
        assertEquals(PanelSelection(2, 0), again.filterSel)
        assertEquals(MixFilters.Filter.Subject("coast"), again.item())
        // Filters has the long idle limit
        assertTrue(s.open)
        assertTrue(s.tick(59_000).open)
    }

    @Test
    fun `closing from Filters reports changed scenes like Sources does`() {
        val s = tab(PanelScene.CITY).go(KEY_OK)
        val close = s.backOut()
        assertEquals(PanelEffect.Close(changedSources = false, changedScenes = true), close.effects.single())
    }

    @Test
    fun `the counts event replaces the filter counts`() {
        val counts =
            com.neilturner.aerialviews.myrpi.mix
                .FilterCounts(subjects = mapOf("coast" to 17))
        val s = PanelReducer.reduce(PanelState(), PanelEvent.FilterCountsChanged(counts)).state
        assertEquals(counts, s.filterCounts)
    }

    // --- The surface and the preview ---

    @Test
    fun `the surface is the side panel only inside Settings`() {
        assertEquals(PanelSurface.BAR, rawOpen().surface)
        assertEquals(PanelSurface.BAR, rawOpen().go(KEY_R, KEY_OK).surface)
        assertEquals(PanelSurface.SIDE, settingsList().surface)
        assertEquals(PanelSurface.SIDE, settingsPage(0).surface)
    }

    @Test
    fun `the preview is None closed, Hidden on the bar and Sources, Live in Settings`() {
        assertEquals(Preview.None, previewOf(PanelState()))
        assertEquals(Preview.Hidden, previewOf(rawOpen()))
        assertEquals(Preview.Hidden, previewOf(rawOpen().go(KEY_R, KEY_OK)))
        assertEquals(Preview.Live(Preview.SIDE_PANEL_DP, samples = false), previewOf(settingsList()))
    }

    @Test
    fun `sample text shows only on the Info page, and a sample track only on the Music page`() {
        assertEquals(Preview.Live(Preview.SIDE_PANEL_DP, samples = true), previewOf(settingsPage(0)))
        for (i in listOf(
            1,
            3,
            4,
            5,
        )) {
            assertEquals(Preview.Live(Preview.SIDE_PANEL_DP, samples = false), previewOf(settingsPage(i)), "category $i")
        }
        assertEquals(Preview.Live(Preview.SIDE_PANEL_DP, samples = false, music = true), previewOf(settingsPage(2)))
        // Back to the list: the samples go
        assertEquals(Preview.Live(Preview.SIDE_PANEL_DP, samples = false), previewOf(settingsPage(0).go(KEY_BACK)))
    }

    @Test
    fun `the preview goes back to None when the panel closes`() {
        assertEquals(Preview.None, previewOf(settingsPage(0).tick(60_000)))
    }
}
