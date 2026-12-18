package com.neilturner.aerialviews.myrpi.embed

import android.app.Service
import android.content.Intent
import android.hardware.display.DisplayManager
import android.os.Binder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.SurfaceControlViewHost
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.neilturner.aerialviews.R
import com.neilturner.aerialviews.myrpi.description.DescriptionModel
import com.neilturner.aerialviews.myrpi.description.Preview
import com.neilturner.aerialviews.myrpi.mix.KotprefMixStore
import com.neilturner.aerialviews.myrpi.mix.MixPrefs
import com.neilturner.aerialviews.myrpi.music.MusicSession
import com.neilturner.aerialviews.myrpi.music.SonosFollower
import com.neilturner.aerialviews.myrpi.panel.PanelKeyRouter
import com.neilturner.aerialviews.myrpi.panel.PanelLayer
import com.neilturner.aerialviews.myrpi.panel.PanelStore
import com.neilturner.aerialviews.ui.screensaver.xml.ScreenController
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Draws the screensaver's playback into another app's window: the launcher binds, hands over a
 * SurfaceView's host token, and gets a SurfacePackage back. Same view tree as DreamActivity
 * (ScreenController, panel, description), in "behind rows" mode.
 *
 * The contract is [EmbedProtocol]; only apps signed with our key may bind ([EmbedProtocol.PERMISSION]).
 *
 * Everything is released (player, decoder, host, lifecycle) when the launcher detaches, unbinds, dies,
 * or its surface goes away; with no client left the service stops so the process can be cached.
 * Release builds don't log through Timber, so lifecycle lines use android.util.Log under [TAG].
 */
class EmbedService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var session: Session? = null

    /** Lifecycle and saved-state owner on the root, which Compose looks for above its views. */
    private class HostOwner :
        LifecycleOwner,
        SavedStateRegistryOwner {
        val registry = LifecycleRegistry(this)
        private val ssrc = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = ssrc.savedStateRegistry

        fun start() {
            ssrc.performRestore(null)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        fun destroy() {
            registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
    }

    /** Everything one attach created, released together and only once. */
    private inner class Session(
        val hostToken: IBinder,
        displayId: Int,
        width: Int,
        height: Int,
    ) {
        private val owner = HostOwner()
        private var host: SurfaceControlViewHost? = null
        private var controller: ScreenController? = null
        private var panelLayer: PanelLayer? = null
        private var music: SonosFollower? = null
        private var keys: ModeKeys? = null
        private var gate: InfoGate? = null
        private var released = false

        // Where the playback was when the home screen last left, taken once
        private val generation = LastPlayback.generation
        private val resumed = LastPlayback.take(System.currentTimeMillis())
        private val death = IBinder.DeathRecipient { main.post { if (session === this) detach("host died") } }
        private val rootListener =
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit

                override fun onViewDetachedFromWindow(v: View) {
                    main.post { if (session === this@Session) detach("surface gone") }
                }
            }
        private var root: View? = null

        val surfacePackage: SurfaceControlViewHost.SurfacePackage?

        init {
            val display = getSystemService(DisplayManager::class.java).getDisplay(displayId)
            val themed = ContextThemeWrapper(createDisplayContext(display), R.style.DefaultTheme)
            val newHost = SurfaceControlViewHost(themed, display, hostToken)
            host = newHost
            owner.start()
            val store =
                PanelStore(MixPrefs(KotprefMixStore).initialState())
            val router = PanelKeyRouter(store)
            val layer = PanelLayer(store, router)
            val newController = ScreenController(themed, resumed)
            controller = newController
            // The last picture shows at once, until the first item has faded in over it
            val still = LastPlayback.frame(cacheDir)
            still?.let { newController.showStill(it) }
            Log.i(TAG, "start: picture=${still != null} same item=${resumed != null}")
            newController.setEmbeddedOverlaysShown(false)
            panelLayer = layer
            val view = newController.view
            root = view
            view.setViewTreeLifecycleOwner(owner)
            view.setViewTreeSavedStateRegistryOwner(owner)

            // Nothing is shown over the video until the launcher's rows are gone
            val newGate =
                InfoGate(PlaybackMode.BEHIND_ROWS) { newController.descriptionLayer?.setInfoVisible(it) }
            gate = newGate
            newGate.start()
            keys = ModeKeys(PlaybackMode.BEHIND_ROWS, router) { newController.skipItem(it) }

            // Android blocks this service from starting an activity, so the launcher starts the screensaver
            newController.launcherStartsScreensaver = true
            newController.attachPanelStore(store)
            (view as? ViewGroup)?.let { layer.install(owner, it) }
            newController.onMediaLoaded = { layer.setNowPlaying(DescriptionModel.describe(it)) }
            music = MusicSession.start(themed, layer, newController.descriptionLayer)
            layer.onPreviewChanged = { p ->
                newController.descriptionLayer?.setPreview(p)
                newController.holdItem(p is Preview.Live)
            }

            newHost.setView(view, width, height)
            view.addOnAttachStateChangeListener(rootListener)
            surfacePackage = newHost.surfacePackage
            try {
                hostToken.linkToDeath(death, 0)
            } catch (e: Exception) {
                // Already dead: nothing to show it to
                Log.w(TAG, "host token already dead", e)
                main.post { if (session === this) detach("host dead on attach") }
            }
        }

        fun key(
            keyCode: Int,
            action: Int,
            repeatCount: Int,
        ): Int {
            val c = controller
            c?.screensaverStartRequested = false
            val used = keys?.onKey(action == android.view.KeyEvent.ACTION_DOWN, keyCode, repeatCount)?.used ?: false
            val start = c?.screensaverStartRequested ?: false
            if (c != null) c.screensaverStartRequested = false
            return KeyReply.of(used, start)
        }

        fun setRowsHidden(hidden: Boolean) {
            gate?.setRowsHidden(hidden)
            // The clock and other overlays would sit on the launcher's own clock while the rows show
            controller?.setEmbeddedOverlaysShown(hidden)
        }

        /** Stops the player, frees the decoder, and drops every reference. Safe to call twice. */
        fun release() {
            if (released) return
            released = true
            runCatching { hostToken.unlinkToDeath(death, 0) }
            runCatching { root?.removeOnAttachStateChangeListener(rootListener) }
            runCatching { music?.stop() }.onFailure { Log.w(TAG, "music stop failed", it) }
            music = null
            runCatching { panelLayer?.uninstall() }.onFailure { Log.w(TAG, "panel uninstall failed", it) }
            // Kept for coming back: the picture now, and where to carry on (or the point this session never got past)
            runCatching {
                controller?.let {
                    it.keepLastPicture(cacheDir)
                    LastPlayback.save(it.resumePoint() ?: resumed, generation)
                }
            }.onFailure { Log.w(TAG, "keeping the last picture failed", it) }
            runCatching { controller?.stop() }.onFailure { Log.e(TAG, "stop failed", it) }
            runCatching { host?.release() }.onFailure { Log.e(TAG, "host release failed", it) }
            runCatching { owner.destroy() }
            controller = null
            host = null
            panelLayer = null
            keys = null
            gate = null
            root = null
        }
    }

    private fun <T> onMain(block: () -> T): T? {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        var result: T? = null
        val latch = CountDownLatch(1)
        main.post {
            try {
                result = block()
            } catch (e: Throwable) {
                Log.e(TAG, "main-thread call failed", e)
            }
            latch.countDown()
        }
        latch.await(MAIN_WAIT_SECONDS, TimeUnit.SECONDS)
        return result
    }

    private fun attach(
        hostToken: IBinder,
        displayId: Int,
        width: Int,
        height: Int,
    ): SurfaceControlViewHost.SurfacePackage? {
        detach("new attach")
        Log.i(TAG, "attach display=$displayId ${width}x$height")
        return try {
            Session(hostToken, displayId, width, height).also { session = it }.surfacePackage
        } catch (e: Throwable) {
            Log.e(TAG, "attach failed", e)
            null
        }
    }

    private fun detach(reason: String) {
        val current = session ?: return
        Log.i(TAG, "release: $reason")
        session = null
        current.release()
    }

    private val binder =
        object : Binder() {
            override fun onTransact(
                code: Int,
                data: Parcel,
                reply: Parcel?,
                flags: Int,
            ): Boolean {
                when (code) {
                    EmbedProtocol.TX_ATTACH -> {
                        data.enforceInterface(EmbedProtocol.DESCRIPTOR)
                        val token = data.readStrongBinder()
                        val displayId = data.readInt()
                        val w = data.readInt()
                        val h = data.readInt()
                        val pkg = onMain { attach(token, displayId, w, h) }
                        reply?.writeNoException()
                        reply?.writeTypedObject(pkg, 0)
                    }

                    EmbedProtocol.TX_KEY -> {
                        data.enforceInterface(EmbedProtocol.DESCRIPTOR)
                        val keyCode = data.readInt()
                        val action = data.readInt()
                        val repeat = data.readInt()
                        val code = onMain { session?.key(keyCode, action, repeat) } ?: KeyReply.NOT_USED
                        reply?.writeNoException()
                        reply?.writeInt(code)
                    }

                    EmbedProtocol.TX_DETACH -> {
                        data.enforceInterface(EmbedProtocol.DESCRIPTOR)
                        onMain { detach("detach") }
                        reply?.writeNoException()
                    }

                    EmbedProtocol.TX_SET_ROWS_HIDDEN -> {
                        data.enforceInterface(EmbedProtocol.DESCRIPTOR)
                        val hidden = data.readInt() != 0
                        onMain { session?.setRowsHidden(hidden) }
                        reply?.writeNoException()
                    }

                    else -> {
                        return super.onTransact(code, data, reply, flags)
                    }
                }
                return true
            }
        }

    override fun onBind(intent: Intent?): IBinder {
        Log.i(TAG, "bind")
        return binder
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Log.i(TAG, "unbind")
        detach("unbind")
        // Nobody is bound any more: let the process become cached
        stopSelf()
        return false
    }

    override fun onDestroy() {
        detach("service destroyed")
        Log.i(TAG, "destroyed")
        super.onDestroy()
    }

    companion object {
        const val TAG = "AvEmbed"
        private const val MAIN_WAIT_SECONDS = 10L
    }
}
