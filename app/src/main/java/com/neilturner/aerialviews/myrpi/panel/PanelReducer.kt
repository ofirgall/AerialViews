package com.neilturner.aerialviews.myrpi.panel

import android.view.KeyEvent
import com.neilturner.aerialviews.myrpi.description.InfoPart

/** The whole behaviour of the panel: a pure function of state and event. */
object PanelReducer {
    fun reduce(
        state: PanelState,
        event: PanelEvent,
    ): PanelResult =
        when (event) {
            is PanelEvent.Open -> open(state, event.now)
            is PanelEvent.Key -> if (state.open) key(state, event) else PanelResult(state)
            is PanelEvent.Tick -> tick(state, event.now)
            is PanelEvent.SourceInfoChanged -> PanelResult(state.copy(sourceInfo = state.sourceInfo + event.info))
            is PanelEvent.ShowMessage -> PanelResult(state.copy(message = event.text))
            is PanelEvent.PlaybackPaused -> PanelResult(state.copy(paused = event.paused))
        }

    private fun open(
        state: PanelState,
        now: Long,
    ): PanelResult =
        if (state.open) {
            PanelResult(state)
        } else {
            PanelResult(
                state.copy(
                    open = true,
                    selection = PanelLayout.opening,
                    message = null,
                    lastInputAt = now,
                    sourcesAtOpen = state.sourcesOn,
                    scenesAtOpen = state.scenesOn,
                ),
            )
        }

    private fun tick(
        state: PanelState,
        now: Long,
    ): PanelResult = if (state.open && now - state.lastInputAt >= PanelState.IDLE_LIMIT_MS) close(state) else PanelResult(state)

    private fun close(state: PanelState): PanelResult =
        PanelResult(
            state.copy(open = false, message = null),
            listOf(
                PanelEffect.Close(
                    changedSources = state.sourcesOn != state.sourcesAtOpen,
                    changedScenes = state.scenesOn != state.scenesAtOpen,
                ),
            ),
        )

    private fun key(
        state: PanelState,
        event: PanelEvent.Key,
    ): PanelResult {
        // Any key counts as input, even one the panel ignores
        val s = state.copy(lastInputAt = event.now)
        return when (event.keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> close(s)

            KeyEvent.KEYCODE_DPAD_UP -> PanelResult(moveRow(s, -1))

            KeyEvent.KEYCODE_DPAD_DOWN -> PanelResult(moveRow(s, 1))

            KeyEvent.KEYCODE_DPAD_LEFT -> PanelResult(moveCol(s, -1))

            KeyEvent.KEYCODE_DPAD_RIGHT -> PanelResult(moveCol(s, 1))

            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            -> activate(s)

            else -> PanelResult(s)
        }
    }

    private fun moveRow(
        s: PanelState,
        delta: Int,
    ): PanelState {
        val row = (s.selection.row + delta).coerceIn(0, PanelLayout.rowSizes.lastIndex)
        if (row == s.selection.row) return s.copy(message = null)
        // Keep the same relative place: the middle stays the middle, the ends stay the ends
        val from = PanelLayout.rowSizes[s.selection.row]
        val to = PanelLayout.rowSizes[row]
        val col =
            if (from <= 1) {
                0
            } else {
                Math.round(s.selection.col.toFloat() * (to - 1) / (from - 1))
            }
        return s.copy(selection = PanelSelection(row, col.coerceIn(0, to - 1)), message = null)
    }

    private fun moveCol(
        s: PanelState,
        delta: Int,
    ): PanelState {
        val size = PanelLayout.rowSizes[s.selection.row]
        val col = (s.selection.col + delta).coerceIn(0, size - 1)
        return s.copy(selection = s.selection.copy(col = col), message = null)
    }

    private fun activate(s: PanelState): PanelResult =
        when (val item = s.selection.item) {
            is PanelItem.Button -> button(s, item.button)
            is PanelItem.Source -> toggleSource(s, item.source)
            is PanelItem.Scene -> toggleScene(s, item.scene)
        }

    private fun button(
        s: PanelState,
        button: PanelButton,
    ): PanelResult =
        when (button) {
            PanelButton.TITLE -> {
                toggleInfo(s, InfoPart.TITLE)
            }

            PanelButton.DESCRIPTION -> {
                toggleInfo(s, InfoPart.DESCRIPTION)
            }

            PanelButton.SOURCE -> {
                toggleInfo(s, InfoPart.SOURCE)
            }

            PanelButton.PAUSE -> {
                val paused = !s.paused
                PanelResult(s.copy(paused = paused, message = null), listOf(PanelEffect.TogglePause(paused)))
            }

            PanelButton.NEXT -> {
                PanelResult(s.copy(message = null), listOf(PanelEffect.Next))
            }
        }

    private fun toggleInfo(
        s: PanelState,
        part: InfoPart,
    ): PanelResult {
        val on = !s.infoOn(part)
        val next =
            when (part) {
                InfoPart.TITLE -> s.copy(titleOn = on, message = null)
                InfoPart.DESCRIPTION -> s.copy(descriptionOn = on, message = null)
                InfoPart.SOURCE -> s.copy(sourceOn = on, message = null)
            }
        return PanelResult(next, listOf(PanelEffect.ToggleInfo(part, on)))
    }

    private fun toggleSource(
        s: PanelState,
        source: PanelSource,
    ): PanelResult {
        val usable = { p: PanelSource -> p in s.sourcesOn && s.info(p).available }
        if (!s.info(source).available) {
            return PanelResult(s.copy(message = PanelState.MSG_NOT_AVAILABLE))
        }
        if (source in s.sourcesOn) {
            // Switching off must leave one source that is on and can be used
            if (PanelSource.entries.none { it != source && usable(it) }) {
                return PanelResult(s.copy(message = PanelState.MSG_ONE_SOURCE))
            }
            return changeSources(s, s.sourcesOn - source)
        }
        return changeSources(s, s.sourcesOn + source)
    }

    private fun changeSources(
        s: PanelState,
        sources: Set<PanelSource>,
    ) = PanelResult(s.copy(sourcesOn = sources, message = null), listOf(PanelEffect.SourcesChanged(sources)))

    private fun toggleScene(
        s: PanelState,
        scene: PanelScene,
    ): PanelResult {
        val scenes = if (scene in s.scenesOn) s.scenesOn - scene else s.scenesOn + scene
        return PanelResult(s.copy(scenesOn = scenes, message = null), listOf(PanelEffect.ScenesChanged(scenes)))
    }
}
