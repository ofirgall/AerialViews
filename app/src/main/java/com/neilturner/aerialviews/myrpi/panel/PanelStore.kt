package com.neilturner.aerialviews.myrpi.panel

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Holds the [PanelState] and runs [PanelReducer] on it. Main thread only.
 * Effects go to [effectListener] after the state is updated.
 */
class PanelStore(
    initial: PanelState = PanelState(),
    val clock: () -> Long = { android.os.SystemClock.elapsedRealtime() },
) {
    private val flow = MutableStateFlow(initial)
    val state: StateFlow<PanelState> = flow

    var effectListener: ((PanelEffect) -> Unit)? = null

    val isOpen: Boolean get() = flow.value.open

    fun dispatch(event: PanelEvent) {
        val result = PanelReducer.reduce(flow.value, event)
        flow.value = result.state
        result.effects.forEach { effectListener?.invoke(it) }
    }

    /** For a timer in the UI to call now and then; closes the panel after the idle limit. */
    fun tick() = dispatch(PanelEvent.Tick(clock()))
}
