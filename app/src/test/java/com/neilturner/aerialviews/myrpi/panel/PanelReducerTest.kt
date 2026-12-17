package com.neilturner.aerialviews.myrpi.panel

import android.view.KeyEvent.KEYCODE_BACK
import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
import com.neilturner.aerialviews.myrpi.description.InfoPart
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PanelReducerTest {
    private fun opened(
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
    fun `opening selects the first source card`() {
        val s = opened()
        assertTrue(s.open)
        assertEquals(PanelItem.Source(PanelSource.APPLE), s.selectedItem)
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
        s = s.at(0, 4).press(KEY_R).state
        assertEquals(PanelSelection(0, 4), s.selection)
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
        // Buttons (5) and videos (3)
        assertEquals(
            PanelSelection(0, 4),
            opened(base)
                .at(1, 2)
                .press(KEY_U)
                .state.selection,
        )
        assertEquals(
            PanelSelection(1, 1),
            opened(base)
                .at(0, 1)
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
            on.state.press(KEY_BACK).effects,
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
    fun `the top line has the three info buttons, then pause and next`() {
        assertEquals(
            listOf(PanelButton.TITLE, PanelButton.DESCRIPTION, PanelButton.SOURCE, PanelButton.PAUSE, PanelButton.NEXT),
            PanelLayout.buttons,
        )
        assertEquals(5, PanelLayout.rowSize(PanelLayout.ROW_BUTTONS, 1))
    }

    @Test
    fun `right and left walk across all five buttons`() {
        var s = opened().at(0, 0)
        val seen = mutableListOf<PanelButton>()
        repeat(4) {
            s = s.press(KEY_R).state
            seen += (s.selectedItem as PanelItem.Button).button
        }
        assertEquals(listOf(PanelButton.DESCRIPTION, PanelButton.SOURCE, PanelButton.PAUSE, PanelButton.NEXT), seen)
        assertEquals(PanelSelection(0, 4), s.press(KEY_R).state.selection)
        repeat(4) { s = s.press(KEY_L).state }
        assertEquals(PanelSelection(0, 0), s.selection)
        assertEquals(PanelSelection(0, 0), s.press(KEY_L).state.selection)
    }

    @Test
    fun `OK on title toggles only the title and emits its effect`() {
        var r = opened().at(0, 0).press(KEY_OK)
        assertFalse(r.state.titleOn)
        assertTrue(r.state.descriptionOn && r.state.sourceOn)
        assertEquals(listOf(PanelEffect.ToggleInfo(InfoPart.TITLE, false)), r.effects)
        r = r.state.press(KEY_OK)
        assertTrue(r.state.titleOn)
        assertEquals(listOf(PanelEffect.ToggleInfo(InfoPart.TITLE, true)), r.effects)
    }

    @Test
    fun `OK on description toggles only the description and emits its effect`() {
        var r = opened().at(0, 1).press(KEY_OK)
        assertFalse(r.state.descriptionOn)
        assertTrue(r.state.titleOn && r.state.sourceOn)
        assertEquals(listOf(PanelEffect.ToggleInfo(InfoPart.DESCRIPTION, false)), r.effects)
        r = r.state.press(KEY_OK)
        assertTrue(r.state.descriptionOn)
        assertEquals(listOf(PanelEffect.ToggleInfo(InfoPart.DESCRIPTION, true)), r.effects)
    }

    @Test
    fun `OK on source toggles only the source and emits its effect`() {
        var r = opened().at(0, 2).press(KEY_OK)
        assertFalse(r.state.sourceOn)
        assertTrue(r.state.titleOn && r.state.descriptionOn)
        assertEquals(listOf(PanelEffect.ToggleInfo(InfoPart.SOURCE, false)), r.effects)
        r = r.state.press(KEY_OK)
        assertTrue(r.state.sourceOn)
        assertEquals(listOf(PanelEffect.ToggleInfo(InfoPart.SOURCE, true)), r.effects)
    }

    @Test
    fun `all three can be switched off`() {
        var s = opened().at(0, 0)
        repeat(3) {
            s =
                s
                    .press(KEY_OK)
                    .state
                    .press(KEY_R)
                    .state
        }
        assertFalse(s.titleOn || s.descriptionOn || s.sourceOn)
    }

    @Test
    fun `OK on pause and next works from their new places`() {
        var r = opened().at(0, 3).press(KEY_OK)
        assertTrue(r.state.paused)
        assertEquals(listOf(PanelEffect.TogglePause(true)), r.effects)
        r = r.state.press(KEY_OK)
        assertFalse(r.state.paused)
        assertEquals(listOf(PanelEffect.TogglePause(false)), r.effects)
        assertEquals(listOf(PanelEffect.Next), opened().at(0, 4).press(KEY_OK).effects)
    }

    @Test
    fun `OK on next emits next and the panel stays open`() {
        val r = opened().at(0, 4).press(KEY_OK)
        assertEquals(listOf(PanelEffect.Next), r.effects)
        assertTrue(r.state.open)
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
        val r = s.press(KEY_BACK)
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
            s.press(KEY_BACK).effects,
        )
        s = opened().at(3, 3).press(KEY_OK).state
        assertEquals(
            listOf(PanelEffect.Close(changedSources = false, changedScenes = true)),
            s.press(KEY_BACK).effects,
        )
    }

    @Test
    fun `reopening starts again at the first source with the choices kept`() {
        val closed =
            opened()
                .at(3, 3)
                .press(KEY_OK)
                .state
                .press(KEY_BACK)
                .state
        val s = opened(closed, 50)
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
}
