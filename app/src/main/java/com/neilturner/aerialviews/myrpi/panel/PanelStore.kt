package com.neilturner.aerialviews.myrpi.panel

import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.appearance.AppearanceStore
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

    private val listeners = java.util.concurrent.CopyOnWriteArrayList<(PanelEffect) -> Unit>()

    /** More than one listener may need the effects (the drawing, the mix). Returns a function that removes it. */
    fun addEffectListener(listener: (PanelEffect) -> Unit): () -> Unit {
        listeners.add(listener)
        return { listeners.remove(listener) }
    }

    val isOpen: Boolean get() = flow.value.open

    private var appearanceStore: AppearanceStore? = null
    private var defaultScreensaver: DefaultScreensaver? = null

    /**
     * Connects what the panel saves and checks: Appearance changes are written to [appearance] before
     * the effect reaches any listener, and both are read again each time the panel opens.
     */
    fun bind(
        appearance: AppearanceStore?,
        screensaver: DefaultScreensaver?,
    ) {
        appearanceStore = appearance
        defaultScreensaver = screensaver
        refresh()
    }

    private fun refresh() {
        appearanceStore?.let { store ->
            val values =
                AppearanceSettings.stepped.associate { it.key to store.get(it) } +
                    AppearanceSettings.toggles.associate { it.key to store.get(it).toString() }
            dispatch(PanelEvent.AppearanceLoaded(values))
        }
        defaultScreensaver?.let { dispatch(PanelEvent.DefaultSaverChecked(it.available())) }
    }

    private fun save(effect: PanelEffect.AppearanceChanged) {
        val store = appearanceStore ?: return
        AppearanceSettings.stepped.firstOrNull { it.key == effect.key }?.let { store.set(it, effect.value) }
        AppearanceSettings.toggles.firstOrNull { it.key == effect.key }?.let { store.set(it, effect.value == "true") }
    }

    fun dispatch(event: PanelEvent) {
        if (event is PanelEvent.Open && !isOpen) refresh()
        val result = PanelReducer.reduce(flow.value, event)
        flow.value = result.state
        result.effects.forEach { effect ->
            if (effect is PanelEffect.AppearanceChanged) save(effect)
            effectListener?.invoke(effect)
            listeners.forEach { it(effect) }
        }
    }

    /** For a timer in the UI to call now and then; closes the panel after the idle limit. */
    fun tick() = dispatch(PanelEvent.Tick(clock()))
}
