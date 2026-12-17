package com.neilturner.aerialviews.myrpi.panel

import android.view.KeyEvent.KEYCODE_BACK
import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PanelReducerTest {
    /** Opened with the Source settings page showing and its first card selected, where most tests work. */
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

    private fun PanelState.at(
        row: Int,
        col: Int,
    ) = copy(selection = PanelSelection(row, col))

    @Test
    fun `opening shows the top line alone with Pause selected`() {
        val s = rawOpen()
        assertTrue(s.open)
        assertEquals(PanelPage.TOP, s.page)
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
        assertEquals(PanelSelection(1, 2), s.selection)
        s = s.at(2, 0).press(KEY_L).state
        assertEquals(PanelSelection(2, 0), s.selection)
        repeat(6) { s = s.press(KEY_R).state }
        assertEquals(PanelSelection(2, 4), s.selection)
        s = s.at(3, 6).press(KEY_R).state
        assertEquals(PanelSelection(3, 6), s.selection)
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
        assertEquals(
            PanelLayout.ROW_SCENES,
            s
                .press(KEY_D)
                .state.selection.row,
        )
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
        // Between the top line and the page the column doesn't carry over: down enters the first item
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
            on.state
                .at(0, 0)
                .press(KEY_BACK)
                .effects,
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
        val r = s.at(0, 0).press(KEY_BACK)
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
            s.at(0, 0).press(KEY_BACK).effects,
        )
        s = opened().at(3, 3).press(KEY_OK).state
        assertEquals(
            listOf(PanelEffect.Close(changedSources = false, changedScenes = true)),
            s.at(0, 0).press(KEY_BACK).effects,
        )
    }

    @Test
    fun `reopening starts again on the top line with the choices kept`() {
        val closed =
            opened()
                .at(3, 3)
                .press(KEY_OK)
                .state
                .at(0, 0)
                .press(KEY_BACK)
                .state
        val s = rawOpen(closed, 50)
        assertEquals(PanelLayout.opening, s.selection)
        assertTrue(PanelScene.CITY in s.scenesOn)
    }

    @Test
    fun `stays open at 9_9 seconds and closes at 10 seconds`() {
        val s = opened(now = 1_000)
        assertTrue(PanelReducer.reduce(s, PanelEvent.Tick(10_900)).state.open)
        val r = PanelReducer.reduce(s, PanelEvent.Tick(11_000))
        assertFalse(r.state.open)
        assertEquals(listOf(PanelEffect.Close(false, false)), r.effects)
    }

    @Test
    fun `input resets the idle limit`() {
        var s = opened(now = 0)
        s = s.press(KEY_R, now = 9_000).state
        assertTrue(PanelReducer.reduce(s, PanelEvent.Tick(18_900)).state.open)
        assertFalse(PanelReducer.reduce(s, PanelEvent.Tick(19_000)).state.open)
        // even a key the panel ignores counts
        s = s.press(KEYCODE_VOLUME_UP, now = 15_000).state
        assertTrue(PanelReducer.reduce(s, PanelEvent.Tick(24_900)).state.open)
    }

    @Test
    fun `tick and keys do nothing while closed`() {
        val s = PanelState()
        assertEquals(PanelResult(s), PanelReducer.reduce(s, PanelEvent.Tick(99_999)))
        assertEquals(PanelResult(s), s.press(KEY_OK))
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

    @Test
    fun `the pause button follows the screensaver when a new item starts`() {
        var s = opened().copy(paused = true)
        s = PanelReducer.reduce(s, PanelEvent.PlaybackPaused(false)).state
        assertFalse(s.paused)
        assertTrue(s.open)
    }

    // --- Pages ---

    private fun PanelState.go(vararg keys: Int): PanelState = keys.fold(this) { st, k -> st.press(k).state }

    private val sourceSettings = 1
    private val appearanceButton = 2
    private val openDefault = 3

    @Test
    fun `the top line is Pause, Source settings, Appearance and Open default screensaver`() {
        assertEquals(
            listOf(PanelButton.PAUSE, PanelButton.SOURCE_SETTINGS, PanelButton.APPEARANCE, PanelButton.OPEN_DEFAULT),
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
    fun `up and down do nothing on the top line while no page is open`() {
        val s = rawOpen()
        assertEquals(s.selection, s.go(KEY_D).selection)
        assertEquals(s.selection, s.go(KEY_U).selection)
    }

    @Test
    fun `OK on Source settings opens that page with its first card selected`() {
        val r = rawOpen().go(KEY_R).press(KEY_OK)
        assertEquals(PanelPage.SOURCES, r.state.page)
        assertEquals(PanelSelection(PanelLayout.ROW_VIDEOS, 0), r.state.selection)
        assertTrue(r.effects.isEmpty())
        assertTrue(r.state.open)
    }

    @Test
    fun `OK on Appearance opens that page with its first row selected`() {
        val r = rawOpen().go(KEY_R, KEY_R).press(KEY_OK)
        assertEquals(PanelPage.APPEARANCE, r.state.page)
        assertEquals(PanelSelection(1, 0), r.state.selection)
        assertEquals(PanelItem.Setting(0), r.state.selectedItem)
        assertEquals(0, r.state.appearanceTop)
    }

    @Test
    fun `up from a page's first row goes to its button, and down from the top line goes back in`() {
        val src = rawOpen().go(KEY_R, KEY_OK, KEY_U)
        assertEquals(PanelPage.SOURCES, src.page)
        assertEquals(PanelSelection(0, sourceSettings), src.selection)
        assertEquals(PanelSelection(1, 0), src.go(KEY_D).selection)
        val app = rawOpen().go(KEY_R, KEY_R, KEY_OK, KEY_U)
        assertEquals(PanelPage.APPEARANCE, app.page)
        assertEquals(PanelSelection(0, appearanceButton), app.selection)
        assertEquals(PanelSelection(1, 0), app.go(KEY_D).selection)
    }

    @Test
    fun `back on a page returns to the top line with that page's button selected, then closes`() {
        for ((presses, col) in listOf(1 to sourceSettings, 2 to appearanceButton)) {
            var s = rawOpen()
            repeat(presses) { s = s.go(KEY_R) }
            s = s.go(KEY_OK, KEY_D)
            val back = s.press(KEY_BACK)
            assertTrue(back.state.open)
            assertEquals(PanelPage.TOP, back.state.page)
            assertEquals(PanelSelection(0, col), back.state.selection)
            assertTrue(back.effects.isEmpty())
            val closed = back.state.press(KEY_BACK)
            assertFalse(closed.state.open)
            assertEquals(listOf(PanelEffect.Close(false, false)), closed.effects)
        }
    }

    @Test
    fun `back from the top line closes even when a page is open under it`() {
        val s = rawOpen().go(KEY_R, KEY_OK, KEY_U)
        assertFalse(s.press(KEY_BACK).state.open)
    }

    @Test
    fun `back on the Sources page keeps the choices made there`() {
        val s = rawOpen().go(KEY_R, KEY_OK, KEY_OK, KEY_BACK, KEY_BACK)
        assertFalse(s.open)
        assertFalse(PanelSource.APPLE in s.sourcesOn)
    }

    @Test
    fun `idle close works on every page and keeps the choices`() {
        val sources =
            rawOpen(now = 0)
                .press(KEY_R, 100)
                .state
                .press(KEY_OK, 200)
                .state
                .press(KEY_OK, 300)
                .state
        val r = PanelReducer.reduce(sources, PanelEvent.Tick(10_300))
        assertFalse(r.state.open)
        assertFalse(PanelSource.APPLE in r.state.sourcesOn)
        assertEquals(listOf(PanelEffect.Close(changedSources = true, changedScenes = false)), r.effects)

        val app = rawOpen(now = 0).go(KEY_R, KEY_R, KEY_OK).press(KEY_R, 500).state
        val closed = PanelReducer.reduce(app, PanelEvent.Tick(10_499))
        assertTrue(closed.state.open)
        val done = PanelReducer.reduce(app, PanelEvent.Tick(10_500))
        assertFalse(done.state.open)
        assertEquals("l", done.state.stepped(AppearanceSettings.TITLE_SIZE))

        val top = rawOpen(now = 0)
        assertFalse(PanelReducer.reduce(top, PanelEvent.Tick(10_000)).state.open)
    }

    @Test
    fun `reopening starts on the top line again`() {
        val s = rawOpen().go(KEY_R, KEY_R, KEY_OK, KEY_BACK, KEY_BACK)
        val again = rawOpen(s, 9)
        assertEquals(PanelPage.TOP, again.page)
        assertEquals(PanelLayout.opening, again.selection)
    }

    // --- Open default screensaver ---

    @Test
    fun `OK on Open default screensaver closes the panel and asks to start it`() {
        val r = rawOpen().go(KEY_R, KEY_R, KEY_R).press(KEY_OK)
        assertFalse(r.state.open)
        assertEquals(listOf(PanelEffect.Close(false, false), PanelEffect.OpenDefaultScreensaver), r.effects)
    }

    @Test
    fun `without the permission Open default screensaver says not available and does nothing else`() {
        val base = PanelState(defaultSaverAvailable = false)
        val r = rawOpen(base).go(KEY_R, KEY_R, KEY_R).press(KEY_OK)
        assertTrue(r.state.open)
        assertEquals(PanelState.MSG_NOT_AVAILABLE, r.state.message)
        assertTrue(r.effects.isEmpty())
    }

    // --- Appearance ---

    private fun appearance(base: PanelState = PanelState()) = rawOpen(base).go(KEY_R, KEY_R, KEY_OK)

    private fun PanelState.row(setting: Any) = copy(selection = PanelSelection(1 + AppearanceLayout.rows.indexOf(setting), 0))

    @Test
    fun `right and left step a value and save it`() {
        var r = appearance().row(AppearanceSettings.TITLE_SIZE).press(KEY_R)
        assertEquals("l", r.state.stepped(AppearanceSettings.TITLE_SIZE))
        assertEquals(listOf(PanelEffect.AppearanceChanged("description_title_size", "l")), r.effects)
        r = r.state.press(KEY_L)
        assertEquals("m", r.state.stepped(AppearanceSettings.TITLE_SIZE))
        assertEquals(listOf(PanelEffect.AppearanceChanged("description_title_size", "m")), r.effects)
    }

    @Test
    fun `stepping stops at both ends without an effect`() {
        var s = appearance().row(AppearanceSettings.TITLE_SIZE)
        s = s.press(KEY_R).state // Large, the last choice
        val end = s.press(KEY_R)
        assertEquals("l", end.state.stepped(AppearanceSettings.TITLE_SIZE))
        assertTrue(end.effects.isEmpty())
        s = s.go(KEY_L, KEY_L, KEY_L) // m, s, off
        assertEquals("off", s.stepped(AppearanceSettings.TITLE_SIZE))
        val start = s.press(KEY_L)
        assertEquals("off", start.state.stepped(AppearanceSettings.TITLE_SIZE))
        assertTrue(start.effects.isEmpty())
    }

    @Test
    fun `OK on a stepped row steps right and does not wrap`() {
        var s = appearance().row(AppearanceSettings.FADE_HEIGHT) // medium, then high
        s = s.press(KEY_OK).state
        assertEquals("high", s.stepped(AppearanceSettings.FADE_HEIGHT))
        val end = s.press(KEY_OK)
        assertEquals("high", end.state.stepped(AppearanceSettings.FADE_HEIGHT))
        assertTrue(end.effects.isEmpty())
    }

    @Test
    fun `OK on a toggle flips it and saves`() {
        var r = appearance().row(AppearanceSettings.LOOP_VIDEO).press(KEY_OK)
        assertTrue(r.state.toggled(AppearanceSettings.LOOP_VIDEO))
        assertEquals(listOf(PanelEffect.AppearanceChanged("loop_until_skipped", "true")), r.effects)
        r = r.state.press(KEY_OK)
        assertFalse(r.state.toggled(AppearanceSettings.LOOP_VIDEO))
        assertEquals(listOf(PanelEffect.AppearanceChanged("loop_until_skipped", "false")), r.effects)
    }

    @Test
    fun `timing rows step through their choices to No limit`() {
        var s = appearance().row(AppearanceSettings.VIDEO_LIMIT)
        assertEquals("0", s.stepped(AppearanceSettings.VIDEO_LIMIT))
        s = s.go(KEY_L)
        assertEquals("600", s.stepped(AppearanceSettings.VIDEO_LIMIT))
        s = appearance().row(AppearanceSettings.PHOTO_TIME).go(KEY_L, KEY_L)
        assertEquals("15", s.stepped(AppearanceSettings.PHOTO_TIME))
    }

    @Test
    fun `values loaded from the store show on the page`() {
        val s = PanelReducer.reduce(rawOpen(), PanelEvent.AppearanceLoaded(mapOf("description_title_size" to "s"))).state
        assertEquals("s", s.stepped(AppearanceSettings.TITLE_SIZE))
        assertEquals("m", s.stepped(AppearanceSettings.TEXT_SIZE))
    }

    @Test
    fun `up and down move through every row and stop at the ends`() {
        var s = appearance()
        val rows = AppearanceLayout.rows.size
        repeat(rows + 3) { s = s.go(KEY_D) }
        assertEquals(PanelSelection(rows, 0), s.selection)
        assertEquals(PanelItem.Setting(rows - 1), s.selectedItem)
        repeat(rows - 1) { s = s.go(KEY_U) }
        assertEquals(PanelSelection(1, 0), s.selection)
        assertEquals(PanelSelection(0, appearanceButton), s.go(KEY_U).selection)
    }

    @Test
    fun `the list scrolls so the selected row is always drawn`() {
        var s = appearance()
        val rows = AppearanceLayout.rows.size
        for (i in 0 until rows) {
            val flat = AppearanceLayout.flatIndex(s.selection.row - 1)
            assertTrue(flat in s.appearanceTop until s.appearanceTop + AppearanceLayout.VISIBLE, "row $i at $flat, top ${s.appearanceTop}")
            s = s.go(KEY_D)
        }
        // And back up again
        repeat(rows) {
            s = s.go(KEY_U)
            val flat = AppearanceLayout.flatIndex(maxOf(s.selection.row, 1) - 1)
            assertTrue(flat in s.appearanceTop until s.appearanceTop + AppearanceLayout.VISIBLE)
        }
        assertEquals(0, s.appearanceTop)
    }

    @Test
    fun `scrolling keeps a group's heading with its first row`() {
        // Entries: heading Info, 7 rows, heading Clock, ...: the Clock heading is entry 8, Clock's first row is entry 9
        var s = appearance()
        repeat(7) { s = s.go(KEY_D) } // first Clock row
        assertEquals(9, AppearanceLayout.flatIndex(s.selection.row - 1))
        assertTrue(s.appearanceTop <= 8 || s.appearanceTop + AppearanceLayout.VISIBLE > 9)
        val up = s.go(KEY_U)
        assertTrue(up.appearanceTop <= AppearanceLayout.flatIndex(up.selection.row - 1))
    }

    @Test
    fun `headings come from the groups`() {
        val headings = AppearanceLayout.entries.filterIsInstance<AppearanceLayout.Entry.Heading>().map { it.text }
        assertEquals(listOf("Info", "Clock", "Bottom fade", "Timing"), headings)
        assertEquals(AppearanceSettings.groups.sumOf { it.second.size }, AppearanceLayout.rows.size)
    }
}
