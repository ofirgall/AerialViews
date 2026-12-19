package com.neilturner.aerialviews.myrpi.panel

import android.view.KeyEvent
import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.mix.MixFilters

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
            is PanelEvent.FilterCountsChanged -> PanelResult(state.copy(filterCounts = event.counts))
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

    /** A fresh open lands on Pause; an open soon after a time-out puts the user back where they were. */
    private fun open(
        state: PanelState,
        now: Long,
    ): PanelResult {
        if (state.open) return PanelResult(state)
        val base =
            state.copy(
                open = true,
                message = null,
                lastInputAt = now,
                lastStepAt = null,
                lastMoveAt = null,
                resume = null,
                sourcesAtOpen = state.sourcesOn,
                scenesAtOpen = state.scenesOn,
                tagsOffAtOpen = state.tagsOff,
                subjectsOffAtOpen = state.subjectsOff,
            )
        val back = state.resume
        val opened =
            if (back != null && now - back.at <= PanelState.RESUME_MS) {
                base.copy(
                    page = back.page,
                    selection = back.selection,
                    category = back.category,
                    rowMemory = mapOf(back.category to back.row),
                    filterChip = back.filterChip,
                    filterSel = back.filterSel,
                    filterFromCard = back.filterFromCard,
                    filterWantCol = null,
                    filterMemory = emptyMap(),
                )
            } else {
                base.copy(
                    page = PanelPage.BAR,
                    selection = PanelLayout.opening,
                    category = 0,
                    rowMemory = emptyMap(),
                    filterSel = FilterSheetLayout.tabs,
                    filterWantCol = null,
                    filterMemory = emptyMap(),
                )
            }
        return PanelResult(opened)
    }

    private fun tick(
        state: PanelState,
        now: Long,
    ): PanelResult = if (state.open && now - state.lastInputAt >= state.idleLimitMs) close(state, idleAt = now) else PanelResult(state)

    /**
     * [idleAt] is set when the panel is left alone: from Sources or Settings that keeps a [PanelResume]
     * for a minute. Any other close (Back, Google's screensaver) forgets where the user was.
     */
    private fun close(
        state: PanelState,
        idleAt: Long? = null,
    ): PanelResult {
        val resume =
            if (idleAt != null && state.page != PanelPage.BAR) {
                PanelResume(
                    state.page,
                    state.selection,
                    state.category,
                    state.settingsRow,
                    state.filterChip,
                    state.filterSel,
                    state.filterFromCard,
                    idleAt,
                )
            } else {
                null
            }
        return PanelResult(
            state.copy(open = false, message = null, resume = resume),
            listOf(
                PanelEffect.Close(
                    changedSources = state.sourcesOn != state.sourcesAtOpen,
                    changedScenes = state.filters != state.filtersAtOpen,
                ),
            ),
        )
    }

    private fun key(
        state: PanelState,
        event: PanelEvent.Key,
    ): PanelResult {
        // Any key counts as input, even one the panel ignores
        val s = state.copy(lastInputAt = event.now)
        return when (event.keyCode) {
            // A held Back or OK must not act again and again
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> if (event.repeat) PanelResult(s) else back(s)

            KeyEvent.KEYCODE_DPAD_UP -> PanelResult(vertical(s, -1, event))

            KeyEvent.KEYCODE_DPAD_DOWN -> PanelResult(vertical(s, 1, event))

            KeyEvent.KEYCODE_DPAD_LEFT -> horizontal(s, -1, event)

            KeyEvent.KEYCODE_DPAD_RIGHT -> horizontal(s, 1, event)

            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            -> if (event.repeat) PanelResult(s) else activate(s)

            else -> PanelResult(s)
        }
    }

    /** Back goes up one level at a time: page, list, bar, closed. The bar then has the button that led down selected. */
    private fun back(s: PanelState): PanelResult =
        when (s.page) {
            PanelPage.BAR -> {
                close(s)
            }

            PanelPage.SETTINGS_PAGE -> {
                PanelResult(s.copy(page = PanelPage.SETTINGS_LIST, message = null))
            }

            // Back to the Sources sheet, on the scene chip whose filters were open
            PanelPage.FILTERS -> {
                PanelResult(leaveFilters(s))
            }

            PanelPage.SETTINGS_LIST -> {
                PanelResult(toBar(s, PanelButton.SETTINGS))
            }

            PanelPage.SOURCES -> {
                PanelResult(toBar(s, PanelButton.SOURCES))
            }
        }

    private fun leaveFilters(s: PanelState) =
        s.copy(
            page = PanelPage.SOURCES,
            selection =
                if (s.filterFromCard) {
                    PanelSelection(PanelLayout.ROW_VIDEOS, PanelLayout.COL_FILTERS)
                } else {
                    PanelSelection(PanelLayout.ROW_SCENES, s.filterChip.ordinal)
                },
            filterWantCol = null,
            message = null,
        )

    private fun toBar(
        s: PanelState,
        selected: PanelButton,
    ) = s.copy(page = PanelPage.BAR, selection = PanelSelection(PanelLayout.ROW_BUTTONS, PanelLayout.colOf(selected)), message = null)

    /** Whether a held key may act again: a first press always does, a repeat only after [minMs] since [last]. */
    private fun due(
        event: PanelEvent.Key,
        last: Long?,
        minMs: Long,
    ): Boolean = !event.repeat || last == null || event.now - last >= minMs

    /** Up and Down. In Settings they stop at the first and last row: the bar isn't on screen to go to. */
    private fun vertical(
        s: PanelState,
        delta: Int,
        event: PanelEvent.Key,
    ): PanelState {
        if (!due(event, s.lastMoveAt, PanelState.MOVE_REPEAT_MS)) return s
        val moved =
            when (s.page) {
                PanelPage.SETTINGS_LIST -> {
                    s.copy(category = (s.category + delta).coerceIn(0, AppearanceSettings.categories.size - 1), message = null)
                }

                PanelPage.SETTINGS_PAGE -> {
                    val row = (s.settingsRow + delta).coerceIn(0, s.categoryRows.size - 1)
                    s.copy(rowMemory = s.rowMemory + (s.rowKey to row), message = null)
                }

                PanelPage.FILTERS -> {
                    filterMove(s, if (delta < 0) FilterSheetLayout.Dir.UP else FilterSheetLayout.Dir.DOWN)
                }

                else -> {
                    moveRow(s, delta)
                }
            }
        return if (samePlace(s, moved)) moved else moved.copy(lastMoveAt = event.now)
    }

    private fun samePlace(
        a: PanelState,
        b: PanelState,
    ) = a.selection == b.selection &&
        a.category == b.category &&
        a.settingsRow == b.settingsRow &&
        a.page == b.page &&
        a.filterChip == b.filterChip &&
        a.filterSel == b.filterSel

    /** A move on the Filters sheet. On the tabs Up leaves for Sources and Down enters the scene's remembered card; in the cards see [FilterSheetLayout.move]. */
    private fun filterMove(
        s: PanelState,
        dir: FilterSheetLayout.Dir,
    ): PanelState {
        val chip = s.filterChip
        if (s.filterSel.row == FilterSheetLayout.ROW_TABS) {
            return when (dir) {
                FilterSheetLayout.Dir.UP -> {
                    leaveFilters(s)
                }

                FilterSheetLayout.Dir.DOWN -> {
                    val sel = s.filterMemory[chip]?.let { FilterSheetLayout.valid(chip, it) } ?: FilterSheetLayout.firstCard(chip)
                    if (sel == null ||
                        sel.row == FilterSheetLayout.ROW_TABS
                    ) {
                        s.copy(message = null)
                    } else {
                        s.copy(filterSel = sel, filterWantCol = null, message = null)
                    }
                }

                else -> {
                    s
                }
            }
        }
        val to = FilterSheetLayout.move(chip, FilterSheetLayout.Place(s.filterSel, s.filterWantCol), dir)
        // Every card the focus lands on is remembered, so coming back down from the tabs finds it
        val memory = if (to.sel.row == FilterSheetLayout.ROW_TABS) s.filterMemory else s.filterMemory + (chip to to.sel)
        return s.copy(filterSel = to.sel, filterWantCol = to.wantCol, filterMemory = memory, message = null)
    }

    private fun moveRow(
        s: PanelState,
        delta: Int,
    ): PanelState {
        // Down from a scene chip opens that scene's filters, on its tab
        if (s.selection.row == PanelLayout.ROW_SCENES && delta > 0) {
            val chip = PanelLayout.scenes[s.selection.col]
            return s.copy(
                page = PanelPage.FILTERS,
                filterChip = chip,
                filterSel = FilterSheetLayout.tabs,
                filterWantCol = null,
                filterFromCard = false,
                message = null,
            )
        }
        val row = (s.selection.row + delta).coerceIn(0, PanelLayout.rows(s.page) - 1)
        if (row == s.selection.row) return s.copy(message = null)
        val col =
            when {
                // Into the sheet: its first item. Back up to the bar: the Sources button that opened it
                s.selection.row == PanelLayout.ROW_BUTTONS -> 0

                row == PanelLayout.ROW_BUTTONS -> PanelLayout.colOf(PanelButton.SOURCES)

                else -> relativeCol(s, row)
            }
        return s.copy(selection = PanelSelection(row, col), message = null)
    }

    /** Keep the same relative place: the middle stays the middle, the ends stay the ends. */
    private fun relativeCol(
        s: PanelState,
        row: Int,
    ): Int {
        // The Advanced filters button isn't a card: Down from it lands on the last photo card, and no move lands on it
        if (s.selection.row == PanelLayout.ROW_VIDEOS && s.selection.col == PanelLayout.COL_FILTERS) return s.rowSize(row) - 1

        fun span(r: Int) = if (r == PanelLayout.ROW_VIDEOS) PanelLayout.videoSources.size else s.rowSize(r)
        val from = span(s.selection.row)
        val to = span(row)
        val col = if (from <= 1) 0 else Math.round(s.selection.col.toFloat() * (to - 1) / (from - 1))
        return col.coerceIn(0, to - 1)
    }

    /** Left and Right: a slider steps, a choice or switch moves one way, anywhere else the selection moves along its row. */
    private fun horizontal(
        s: PanelState,
        delta: Int,
        event: PanelEvent.Key,
    ): PanelResult {
        when (s.page) {
            PanelPage.SETTINGS_LIST -> {
                return PanelResult(s)
            }

            PanelPage.FILTERS -> {
                return filterSideways(s, delta, event)
            }

            PanelPage.SETTINGS_PAGE -> {
                return when (val setting = s.categoryRows[s.settingsRow]) {
                    is AppearanceSettings.Stepped -> {
                        val slider = setting.control == AppearanceSettings.Control.SLIDER
                        if (!slider && event.repeat) return PanelResult(s)
                        // A first press steps at once and starts a hold; a repeat waits out a gap that shrinks with the hold
                        val start = if (event.repeat) s.holdStartAt ?: event.now else event.now
                        val gap = if (slider) PanelState.stepGapMs(event.now - start) else PanelState.STEP_REPEAT_MS
                        if (!due(event, s.lastStepAt, gap)) return PanelResult(s.copy(holdStartAt = start))
                        val held = s.copy(holdStartAt = start)
                        val stops = if (slider && event.repeat) PanelState.stopsPerStep(event.now - start) else 1
                        val value = setting.step(held.stepped(setting), delta * stops)
                        if (value ==
                            held.stepped(setting)
                        ) {
                            PanelResult(held.copy(message = null))
                        } else {
                            save(held, setting.key, value, event.now)
                        }
                    }

                    is AppearanceSettings.Toggle -> {
                        if (event.repeat) PanelResult(s) else setToggle(s, setting, delta > 0, event.now)
                    }

                    else -> {
                        PanelResult(s)
                    }
                }
            }

            else -> {
                if (!due(event, s.lastMoveAt, PanelState.MOVE_REPEAT_MS)) return PanelResult(s)
                val size = s.rowSize(s.selection.row)
                val col = (s.selection.col + delta).coerceIn(0, size - 1)
                val moved = s.copy(selection = s.selection.copy(col = col), message = null)
                return PanelResult(if (col == s.selection.col) moved else moved.copy(lastMoveAt = event.now))
            }
        }
    }

    /** Left and Right on the tabs change the scene (stopping at the ends); in a card row they move along it. */
    private fun filterSideways(
        s: PanelState,
        delta: Int,
        event: PanelEvent.Key,
    ): PanelResult {
        if (!due(event, s.lastMoveAt, PanelState.MOVE_REPEAT_MS)) return PanelResult(s)
        val moved =
            if (s.filterSel.row == FilterSheetLayout.ROW_TABS) {
                val chip = PanelLayout.scenes[(s.filterChip.ordinal + delta).coerceIn(0, PanelLayout.scenes.size - 1)]
                s.copy(filterChip = chip, message = null)
            } else {
                val dir = if (delta < 0) FilterSheetLayout.Dir.LEFT else FilterSheetLayout.Dir.RIGHT
                filterMove(s, dir)
            }
        return PanelResult(if (samePlace(s, moved)) moved else moved.copy(lastMoveAt = event.now))
    }

    private fun activate(s: PanelState): PanelResult =
        when (val item = s.selectedItem) {
            is PanelItem.Button -> {
                button(s, item.button)
            }

            is PanelItem.Source -> {
                toggleSource(s, item.source)
            }

            is PanelItem.Scene -> {
                toggleScene(s, item.scene)
            }

            // Opens on the last tab used this session (Nature at first), focus on the tabs
            PanelItem.AdvancedFilters -> {
                PanelResult(
                    s.copy(
                        page = PanelPage.FILTERS,
                        filterSel = FilterSheetLayout.tabs,
                        filterWantCol = null,
                        filterFromCard = true,
                        message = null,
                    ),
                )
            }

            is PanelItem.Filter -> {
                setFilter(s, item.filter, !MixFilters.on(s.filters, item.filter))
            }

            is PanelItem.Category -> {
                PanelResult(s.copy(page = PanelPage.SETTINGS_PAGE, message = null))
            }

            is PanelItem.Setting -> {
                activateSetting(s, item.setting)
            }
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

            PanelButton.SOURCES -> {
                PanelResult(s.copy(page = PanelPage.SOURCES, selection = PanelSelection(PanelLayout.ROW_VIDEOS, 0), message = null))
            }

            // The bar's selection stays on Settings, so Back from the list finds it there
            PanelButton.SETTINGS -> {
                PanelResult(s.copy(page = PanelPage.SETTINGS_LIST, message = null))
            }

            PanelButton.GOOGLE_SCREENSAVER -> {
                if (s.defaultSaverAvailable) {
                    val closed = close(s)
                    closed.copy(effects = closed.effects + PanelEffect.OpenDefaultScreensaver)
                } else {
                    PanelResult(s.copy(message = PanelState.MSG_NOT_AVAILABLE))
                }
            }
        }

    /** OK moves a choice to its next option, wrapping, and flips a switch. On a slider it does nothing: Left and Right are its keys. */
    private fun activateSetting(
        s: PanelState,
        setting: Any,
    ): PanelResult =
        when (setting) {
            is AppearanceSettings.Toggle -> {
                setToggle(s, setting, !s.toggled(setting), s.lastInputAt)
            }

            is AppearanceSettings.Stepped -> {
                if (setting.control == AppearanceSettings.Control.CHOICE) {
                    save(s, setting.key, setting.cycle(s.stepped(setting)), s.lastInputAt)
                } else {
                    PanelResult(s.copy(message = null))
                }
            }

            is AppearanceSettings.Action -> {
                PanelResult(s.copy(message = null), listOf(PanelEffect.NextItem))
            }

            else -> {
                PanelResult(s)
            }
        }

    private fun setToggle(
        s: PanelState,
        setting: AppearanceSettings.Toggle,
        on: Boolean,
        now: Long,
    ): PanelResult = if (on == s.toggled(setting)) PanelResult(s.copy(message = null)) else save(s, setting.key, on.toString(), now)

    private fun save(
        s: PanelState,
        key: String,
        value: String,
        now: Long,
    ) = PanelResult(
        s.copy(appearance = s.appearance + (key to value), lastStepAt = now, message = null),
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

    /** A chip is a group switch: all on turns its filters off, partly or off turns them all on. */
    private fun toggleScene(
        s: PanelState,
        scene: PanelScene,
    ): PanelResult = choose(s, MixFilters.pressChip(s.filters, scene))

    private fun setFilter(
        s: PanelState,
        filter: MixFilters.Filter,
        on: Boolean,
    ): PanelResult =
        if (on ==
            MixFilters.on(s.filters, filter)
        ) {
            PanelResult(s.copy(message = null))
        } else {
            choose(s, MixFilters.withFilter(s.filters, filter, on))
        }

    private fun choose(
        s: PanelState,
        choice: MixFilters.Choice,
    ) = PanelResult(
        s.copy(scenesOn = choice.scenes, tagsOff = choice.tagsOff, subjectsOff = choice.subjectsOff, message = null),
        listOf(PanelEffect.ScenesChanged(choice.scenes, choice.tagsOff, choice.subjectsOff)),
    )
}
