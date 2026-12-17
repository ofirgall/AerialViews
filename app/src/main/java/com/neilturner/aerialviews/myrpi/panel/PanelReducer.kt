package com.neilturner.aerialviews.myrpi.panel

import android.view.KeyEvent
import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings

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
            is PanelEvent.PhotoSourcesLoaded -> PanelResult(photoSources(state, event))
            is PanelEvent.ShowMessage -> PanelResult(state.copy(message = event.text))
            is PanelEvent.AppearanceLoaded -> PanelResult(state.copy(appearance = event.values))
            is PanelEvent.DefaultSaverChecked -> PanelResult(state.copy(defaultSaverAvailable = event.available))
            is PanelEvent.PlaybackPaused -> PanelResult(state.copy(paused = event.paused))
        }

    private fun photoSources(
        state: PanelState,
        event: PanelEvent.PhotoSourcesLoaded,
    ): PanelState {
        fun swap(sources: Set<PanelSource>) =
            sources.filterNot { it is PanelSource.Photo }.toSet() +
                event.ids.filter { it in event.on }.map { PanelSource.Photo(it) }
        val next = state.copy(photoIds = event.ids, sourcesOn = swap(state.sourcesOn), sourcesAtOpen = swap(state.sourcesAtOpen))
        // The photo row may now be shorter than the column that was selected
        val sel = next.selection
        val col = sel.col.coerceIn(0, next.rowSize(sel.row) - 1)
        return next.copy(selection = sel.copy(col = col))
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
                    page = PanelPage.TOP,
                    appearanceTop = 0,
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
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> back(s)

            KeyEvent.KEYCODE_DPAD_UP -> PanelResult(moveRow(s, -1))

            KeyEvent.KEYCODE_DPAD_DOWN -> PanelResult(moveRow(s, 1))

            KeyEvent.KEYCODE_DPAD_LEFT -> moveCol(s, -1)

            KeyEvent.KEYCODE_DPAD_RIGHT -> moveCol(s, 1)

            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            -> activate(s)

            else -> PanelResult(s)
        }
    }

    /** Back on a page goes to the top line with that page's button selected; on the top line it closes. */
    private fun back(s: PanelState): PanelResult {
        if (s.page == PanelPage.TOP || s.selection.row == PanelLayout.ROW_BUTTONS) return close(s)
        return PanelResult(
            s.copy(page = PanelPage.TOP, selection = PanelSelection(PanelLayout.ROW_BUTTONS, buttonCol(s.page)), message = null),
        )
    }

    private fun buttonCol(page: PanelPage): Int = PanelLayout.buttons.indexOf(PanelLayout.buttonOf(page))

    private fun moveRow(
        s: PanelState,
        delta: Int,
    ): PanelState {
        val row = (s.selection.row + delta).coerceIn(0, PanelLayout.rows(s.page) - 1)
        if (row == s.selection.row) return s.copy(message = null)
        val col =
            when {
                // Into the page: its first item. Back out of it: the button that opened it
                s.selection.row == PanelLayout.ROW_BUTTONS -> 0

                row == PanelLayout.ROW_BUTTONS -> buttonCol(s.page)

                else -> relativeCol(s, row)
            }
        val top = if (s.page == PanelPage.APPEARANCE && row > 0) AppearanceLayout.scrollTop(s.appearanceTop, row - 1) else s.appearanceTop
        return s.copy(selection = PanelSelection(row, col), appearanceTop = top, message = null)
    }

    /** Keep the same relative place: the middle stays the middle, the ends stay the ends. */
    private fun relativeCol(
        s: PanelState,
        row: Int,
    ): Int {
        val from = s.rowSize(s.selection.row)
        val to = s.rowSize(row)
        val col = if (from <= 1) 0 else Math.round(s.selection.col.toFloat() * (to - 1) / (from - 1))
        return col.coerceIn(0, to - 1)
    }

    private fun moveCol(
        s: PanelState,
        delta: Int,
    ): PanelResult {
        if (s.page == PanelPage.APPEARANCE && s.selection.row > 0) return change(s, delta)
        val size = s.rowSize(s.selection.row)
        val col = (s.selection.col + delta).coerceIn(0, size - 1)
        return PanelResult(s.copy(selection = s.selection.copy(col = col), message = null))
    }

    private fun activate(s: PanelState): PanelResult =
        when (val item = s.selectedItem) {
            is PanelItem.Button -> button(s, item.button)
            is PanelItem.Source -> toggleSource(s, item.source)
            is PanelItem.Scene -> toggleScene(s, item.scene)
            is PanelItem.Setting -> activateSetting(s, item.index)
        }

    private fun button(
        s: PanelState,
        button: PanelButton,
    ): PanelResult =
        when (button) {
            PanelButton.PAUSE -> {
                val paused = !s.paused
                PanelResult(s.copy(paused = paused, message = null), listOf(PanelEffect.TogglePause(paused)))
            }

            PanelButton.SOURCE_SETTINGS, PanelButton.APPEARANCE -> {
                PanelResult(s.copy(page = PanelLayout.pageOf(button), selection = PanelSelection(1, 0), appearanceTop = 0, message = null))
            }

            PanelButton.OPEN_DEFAULT -> {
                if (s.defaultSaverAvailable) {
                    val closed = close(s)
                    closed.copy(effects = closed.effects + PanelEffect.OpenDefaultScreensaver)
                } else {
                    PanelResult(s.copy(message = PanelState.MSG_NOT_AVAILABLE))
                }
            }
        }

    /** OK on a stepped row steps right (no wrapping); on a toggle it flips. */
    private fun activateSetting(
        s: PanelState,
        index: Int,
    ): PanelResult =
        when (val setting = AppearanceLayout.rows[index]) {
            is AppearanceSettings.Toggle -> setToggle(s, setting, !s.toggled(setting))
            else -> change(s, 1)
        }

    /** Left and right on the selected setting: a stepped value moves one choice, a toggle is set off or on. */
    private fun change(
        s: PanelState,
        delta: Int,
    ): PanelResult =
        when (val setting = AppearanceLayout.rows[s.selection.row - 1]) {
            is AppearanceSettings.Stepped -> {
                val value = setting.step(s.stepped(setting), delta)
                if (value == s.stepped(setting)) PanelResult(s.copy(message = null)) else save(s, setting.key, value)
            }

            is AppearanceSettings.Toggle -> {
                setToggle(s, setting, delta > 0)
            }

            else -> {
                PanelResult(s)
            }
        }

    private fun setToggle(
        s: PanelState,
        setting: AppearanceSettings.Toggle,
        on: Boolean,
    ): PanelResult = if (on == s.toggled(setting)) PanelResult(s.copy(message = null)) else save(s, setting.key, on.toString())

    private fun save(
        s: PanelState,
        key: String,
        value: String,
    ) = PanelResult(
        s.copy(appearance = s.appearance + (key to value), message = null),
        listOf(PanelEffect.AppearanceChanged(key, value)),
    )

    private fun toggleSource(
        s: PanelState,
        source: PanelSource,
    ): PanelResult {
        if (source == PanelSource.PhotosPlaceholder) {
            val info = s.info(source)
            val message =
                when {
                    !info.available -> PanelState.MSG_NOT_AVAILABLE
                    info.count == null -> PanelState.MSG_LOADING
                    else -> PanelState.MSG_NO_PHOTOS
                }
            return PanelResult(s.copy(message = message))
        }
        if (!s.info(source).available) {
            return PanelResult(s.copy(message = PanelState.MSG_NOT_AVAILABLE))
        }
        if (source in s.sourcesOn) {
            // Switching off must leave one source, video or photo, that is on and can be used
            if (s.sourcesOn.none { it != source && s.info(it).available }) {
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
