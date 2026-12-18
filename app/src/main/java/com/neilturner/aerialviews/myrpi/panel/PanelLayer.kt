package com.neilturner.aerialviews.myrpi.panel

import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.neilturner.aerialviews.myrpi.description.DescriptionText
import com.neilturner.aerialviews.myrpi.description.Preview
import com.neilturner.aerialviews.myrpi.music.NowPlaying
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Puts the panel's own Compose layer above the screensaver's views.
 *
 * Nothing but one idle coroutine exists until the first Back: the [ComposeView] is created when the
 * store first reports `open`. After the sheet's exit animation it is set to GONE (not removed), so
 * it costs no measure/layout/draw pass while the screensaver plays, and the next Back shows it at
 * once without building a new composition.
 *
 * While open, [PanelStore.tick] is called once a second so an idle panel closes itself; the timer
 * stops when the panel closes or the lifecycle stops.
 */
class PanelLayer(
    private val store: PanelStore,
    private val keys: PanelKeyRouter,
) {
    private val nowPlaying = MutableStateFlow(DescriptionText.EMPTY)
    private var music: StateFlow<NowPlaying?> = MutableStateFlow(null)
    private var composeView: ComposeView? = null
    private var root: ViewGroup? = null
    private var job: Job? = null

    /** What's on screen: the bar shows all of it, Sources its title. Safe to call from any thread. */
    fun setNowPlaying(text: DescriptionText) {
        nowPlaying.value = text
    }

    /** What a Sonos speaker plays, shown on the bar. Set before the panel first opens. */
    fun setMusic(flow: StateFlow<NowPlaying?>) {
        music = flow
    }

    /** Called on the main thread when the preview mode changes, e.g. to hide or show the description. */
    var onPreviewChanged: ((Preview) -> Unit)? = null

    /**
     * Starts watching the store; [root] is the screensaver's root FrameLayout. Safe to call again
     * (a dream window can attach twice): the previous watcher and view are dropped first.
     */
    fun install(
        owner: LifecycleOwner,
        root: ViewGroup,
    ) {
        uninstall()
        this.root = root
        keys.enabled = true
        job =
            owner.lifecycleScope.launch {
                owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    // Preview changes are reported on their own, so the tick loop below is not restarted by them
                    launch {
                        store.state
                            .map { previewOf(it) }
                            .distinctUntilChanged()
                            .collect { onPreviewChanged?.invoke(it) }
                    }
                    store.state
                        .map { it.open }
                        .distinctUntilChanged()
                        .collectLatest { open ->
                            if (open) {
                                show()
                                while (true) {
                                    delay(TICK_MS)
                                    store.tick()
                                }
                            }
                        }
                }
            }
    }

    fun uninstall() {
        job?.cancel()
        job = null
        composeView?.let { (it.parent as? ViewGroup)?.removeView(it) }
        composeView = null
        root = null
    }

    private fun show() {
        val view = composeView ?: createView() ?: return
        view.visibility = View.VISIBLE
    }

    private fun createView(): ComposeView? {
        val parent = root ?: return null
        val view =
            ComposeView(parent.context).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                // Selection comes from PanelState; the layer must never take or hold focus
                isFocusable = false
                isFocusableInTouchMode = false
                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                layoutParams =
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                setContent {
                    PanelOverlay(
                        state = store.state,
                        nowPlaying = nowPlaying,
                        music = music,
                        onClosed = { visibility = View.GONE },
                    )
                }
            }
        parent.addView(view)
        composeView = view
        return view
    }

    private companion object {
        const val TICK_MS = 1_000L
    }
}
