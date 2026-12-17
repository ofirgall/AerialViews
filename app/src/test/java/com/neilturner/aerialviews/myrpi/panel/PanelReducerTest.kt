package com.neilturner.aerialviews.myrpi.panel

import android.view.KeyEvent.KEYCODE_BACK
import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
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
        assertEquals(PanelItem.Source(PanelSource.APPLE), s.selection.item)
    }

    @Test
    fun `left and right move within a row and stop at the edges`() {
        var s = opened()
        s = s.press(KEY_L).state
        assertEquals(0, s.selection.col)
        repeat(5) { s = s.press(KEY_R).state }
        assertEquals(PanelSelection(1, 3), s.selection)
        s = s.at(2, 6).press(KEY_R).state
        assertEquals(PanelSelection(2, 6), s.selection)
        s = s.at(0, 0).press(KEY_L).state
        assertEquals(PanelSelection(0, 0), s.selection)
        s = s.at(0, 2).press(KEY_R).state
        assertEquals(PanelSelection(0, 2), s.selection)
    }

    @Test
    fun `up and down move between rows and stop at the top and bottom`() {
        var s = opened()
        s = s.press(KEY_U).state
        assertEquals(0, s.selection.row)
        assertEquals(
            0,
            s
                .press(KEY_U)
                .state.selection.row,
        )
        s =
            s
                .press(KEY_D)
                .state
                .press(KEY_D)
                .state
        assertEquals(2, s.selection.row)
        assertEquals(
            2,
            s
                .press(KEY_D)
                .state.selection.row,
        )
    }

    @Test
    fun `columns keep their relative place when changing rows`() {
        assertEquals(
            PanelSelection(2, 0),
            opened()
                .at(1, 0)
                .press(KEY_D)
                .state.selection,
        )
        assertEquals(
            PanelSelection(2, 6),
            opened()
                .at(1, 3)
                .press(KEY_D)
                .state.selection,
        )
        assertEquals(
            PanelSelection(1, 3),
            opened()
                .at(2, 6)
                .press(KEY_U)
                .state.selection,
        )
        assertEquals(
            PanelSelection(0, 2),
            opened()
                .at(1, 3)
                .press(KEY_U)
                .state.selection,
        )
        assertEquals(
            PanelSelection(1, 3),
            opened()
                .at(0, 2)
                .press(KEY_D)
                .state.selection,
        )
        assertEquals(
            PanelSelection(1, 0),
            opened()
                .at(0, 0)
                .press(KEY_D)
                .state.selection,
        )
    }

    @Test
    fun `OK on description and pause toggles them and emits effects`() {
        var r = opened().at(0, 0).press(KEY_OK)
        assertFalse(r.state.descriptionOn)
        assertEquals(listOf(PanelEffect.ToggleDescription(false)), r.effects)
        r = r.state.at(0, 1).press(KEY_OK)
        assertTrue(r.state.paused)
        assertEquals(listOf(PanelEffect.TogglePause(true)), r.effects)
        r = r.state.press(KEY_OK)
        assertFalse(r.state.paused)
        assertEquals(listOf(PanelEffect.TogglePause(false)), r.effects)
    }

    @Test
    fun `OK on next emits next and the panel stays open`() {
        val r = opened().at(0, 2).press(KEY_OK)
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
        val r = opened().at(2, 3).press(KEY_OK) // City, off by default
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
                sourcesOn = setOf(PanelSource.APPLE, PanelSource.PI_PHOTOS),
                sourceInfo = mapOf(PanelSource.PI_PHOTOS to SourceInfo(available = false)),
            )
        val r = opened(base).press(KEY_OK)
        assertTrue(PanelSource.APPLE in r.state.sourcesOn)
        assertEquals(PanelState.MSG_ONE_SOURCE, r.state.message)
    }

    @Test
    fun `an unavailable source can't be switched`() {
        val base = PanelState(sourceInfo = mapOf(PanelSource.PI_PHOTOS to SourceInfo(available = false)))
        val r = opened(base).at(1, 3).press(KEY_OK)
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
        s = opened().at(2, 3).press(KEY_OK).state
        assertEquals(
            listOf(PanelEffect.Close(changedSources = false, changedScenes = true)),
            s.press(KEY_BACK).effects,
        )
    }

    @Test
    fun `reopening starts again at the first source with the choices kept`() {
        val closed =
            opened()
                .at(2, 3)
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
