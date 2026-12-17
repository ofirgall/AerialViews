package com.neilturner.aerialviews.ui.screensaver.xml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.isVisible
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neilturner.aerialviews.R
import com.neilturner.aerialviews.data.PlaylistCacheRepository
import com.neilturner.aerialviews.databinding.AerialActivityBinding
import com.neilturner.aerialviews.databinding.ImageViewBinding
import com.neilturner.aerialviews.databinding.OverlayViewBinding
import com.neilturner.aerialviews.databinding.VideoViewBinding
import com.neilturner.aerialviews.models.LoadingStatus
import com.neilturner.aerialviews.models.MediaFetchResult
import com.neilturner.aerialviews.models.MediaPlaylist
import com.neilturner.aerialviews.models.OverlayIds
import com.neilturner.aerialviews.models.enums.AerialMediaType
import com.neilturner.aerialviews.models.enums.DateType
import com.neilturner.aerialviews.models.enums.LocationType
import com.neilturner.aerialviews.models.enums.MetadataType
import com.neilturner.aerialviews.models.enums.OverlayType
import com.neilturner.aerialviews.models.enums.ProgressBarLocation
import com.neilturner.aerialviews.models.music.MusicPlaylist
import com.neilturner.aerialviews.models.prefs.GeneralPrefs
import com.neilturner.aerialviews.models.prefs.SonosPrefs
import com.neilturner.aerialviews.models.videos.AerialMedia
import com.neilturner.aerialviews.myrpi.ahead.AheadPlayback
import com.neilturner.aerialviews.myrpi.ahead.ItemHold
import com.neilturner.aerialviews.myrpi.appearance.SharedPrefsAppearanceStore
import com.neilturner.aerialviews.myrpi.description.DescriptionLayer
import com.neilturner.aerialviews.myrpi.embed.LastPlayback
import com.neilturner.aerialviews.myrpi.embed.PictureCopy
import com.neilturner.aerialviews.myrpi.mix.MixController
import com.neilturner.aerialviews.myrpi.mix.MixHost
import com.neilturner.aerialviews.myrpi.panel.DefaultScreensaver
import com.neilturner.aerialviews.myrpi.panel.PanelEffect
import com.neilturner.aerialviews.myrpi.panel.PanelEvent
import com.neilturner.aerialviews.myrpi.panel.PanelStore
import com.neilturner.aerialviews.myrpi.transition.ChangeMethod
import com.neilturner.aerialviews.myrpi.transition.MediaKind
import com.neilturner.aerialviews.myrpi.transition.Transition
import com.neilturner.aerialviews.myrpi.transition.TransitionPlan
import com.neilturner.aerialviews.myrpi.transition.TransitionSettings
import com.neilturner.aerialviews.myrpi.transition.TransitionStyle
import com.neilturner.aerialviews.myrpi.transition.interpolator
import com.neilturner.aerialviews.services.KtorServer
import com.neilturner.aerialviews.services.MediaService
import com.neilturner.aerialviews.services.MusicPlayer
import com.neilturner.aerialviews.services.NowPlayingService
import com.neilturner.aerialviews.services.sonos.SonosService
import com.neilturner.aerialviews.services.weather.WeatherService
import com.neilturner.aerialviews.ui.controls.ProgressBar
import com.neilturner.aerialviews.ui.controls.ProgressBarEvent
import com.neilturner.aerialviews.ui.controls.ProgressState
import com.neilturner.aerialviews.ui.core.ExtractedVideoMetadata
import com.neilturner.aerialviews.ui.core.ImagePlayerView
import com.neilturner.aerialviews.ui.core.ImagePlayerView.OnImagePlayerEventListener
import com.neilturner.aerialviews.ui.core.MetadataResolver
import com.neilturner.aerialviews.ui.core.PlaybackCallbacks
import com.neilturner.aerialviews.ui.core.ScheduledBlackoutWindow
import com.neilturner.aerialviews.ui.core.VideoPlayerView
import com.neilturner.aerialviews.ui.core.VideoPlayerView.OnVideoPlayerEventListener
import com.neilturner.aerialviews.ui.core.applyVideoMetadataToMedia
import com.neilturner.aerialviews.ui.core.formatVideoMetadataForLog
import com.neilturner.aerialviews.ui.helpers.ColourHelper
import com.neilturner.aerialviews.ui.helpers.FontHelper
import com.neilturner.aerialviews.ui.helpers.GradientHelper
import com.neilturner.aerialviews.ui.helpers.NotificationHelper
import com.neilturner.aerialviews.ui.helpers.OverlayOpacityHelper
import com.neilturner.aerialviews.ui.helpers.PermissionHelper
import com.neilturner.aerialviews.ui.helpers.RefreshRateHelper
import com.neilturner.aerialviews.ui.helpers.SlotHelper
import com.neilturner.aerialviews.ui.helpers.WindowHelper
import com.neilturner.aerialviews.ui.overlays.EnabledOverlays
import com.neilturner.aerialviews.ui.overlays.MODE_ALWAYS_VISIBLE
import com.neilturner.aerialviews.ui.overlays.OverlayVisibilityTarget
import com.neilturner.aerialviews.ui.overlays.compose.LoadingIndicator
import com.neilturner.aerialviews.ui.overlays.compose.ProgressBarOverlay
import com.neilturner.aerialviews.ui.overlays.compose.ScreensaverOverlays
import com.neilturner.aerialviews.ui.overlays.compose.overlayCorners
import com.neilturner.aerialviews.ui.overlays.compose.shouldFadeRow
import com.neilturner.aerialviews.ui.overlays.hiddenOverlayTarget
import com.neilturner.aerialviews.ui.overlays.overlayVisibilityPlan
import com.neilturner.aerialviews.ui.overlays.state.MessageOverlayState
import com.neilturner.aerialviews.ui.overlays.state.OverlayEventBridge
import com.neilturner.aerialviews.ui.overlays.state.OverlayStateStore
import com.neilturner.aerialviews.ui.overlays.state.OverlayUiState
import com.neilturner.aerialviews.ui.overlays.visibleOverlayTarget
import com.neilturner.aerialviews.ui.overlays.xml.MessageOverlay
import com.neilturner.aerialviews.ui.overlays.xml.MetadataOverlay
import com.neilturner.aerialviews.ui.overlays.xml.NowPlayingOverlay
import com.neilturner.aerialviews.ui.overlays.xml.OverlayHelper
import com.neilturner.aerialviews.ui.overlays.xml.WeatherForecastOverlay
import com.neilturner.aerialviews.ui.overlays.xml.WeatherNowOverlay
import com.neilturner.aerialviews.ui.theme.AerialTheme
import com.neilturner.aerialviews.updates.UpdateController
import com.neilturner.aerialviews.updates.UpdateFeature
import com.neilturner.aerialviews.utils.DreamTiming
import com.neilturner.aerialviews.utils.FirebaseHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import me.kosert.flowbus.GlobalBus
import timber.log.Timber
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

enum class BlackOutSource {
    NONE,
    USER,
    SLEEP_TIMER,
    SCHEDULED,
}

class ScreenController(
    val context: Context,
    // myrpi: where the home screen's playback was when it last left off (see LastPlayback)
    private val resume: LastPlayback.Resume? = null,
) : OnVideoPlayerEventListener,
    OnImagePlayerEventListener {
    private val mainScope = CoroutineScope(Dispatchers.Main)
    private lateinit var playlist: MediaPlaylist
    private var overlayHelper: OverlayHelper
    private val resources by lazy { context.resources }
    private var isStopped = false

    private var nowPlayingService: NowPlayingService? = null
    private var sonosService: SonosService? = null
    private var weatherService: WeatherService? = null
    private var musicPlayer: MusicPlayer? = null
    private val overlayStateStore = OverlayStateStore()
    private val overlayEventBridge = OverlayEventBridge(overlayStateStore)
    private val metadataResolver = MetadataResolver()

    private val shouldAlternateOverlays = GeneralPrefs.alternateTextPosition
    private val overlayVisibilityMode = GeneralPrefs.overlayVisibility
    private val overlayVisibilityDelay = GeneralPrefs.overlayVisibilityDelay.toLong()
    private val overlayRevealTimeout = GeneralPrefs.overlayRevealTimeout.toLong()
    private val overlayFadeOut: Long = GeneralPrefs.overlayFadeOutDuration.toLong()
    private val overlayFadeIn: Long = GeneralPrefs.overlayFadeInDuration.toLong()

    // myrpi: the Transition settings are read at each change of item, so a change counts from the next one
    private val transitionStore = SharedPrefsAppearanceStore(context)

    private fun transitionSettings() = TransitionSettings.read(transitionStore)

    // A crossfade in progress: the item that left stays seen, in the hidden player, until the new one has faded in
    private var crossfading = false
    private var crossfadePlan: TransitionPlan? = null
    private var crossfadeOutVideo: VideoViewBinding? = null
    private var crossfadeOutImage: ImageViewBinding? = null
    private var crossfadeFadedView: View? = null

    // video -> video: a copy of the leaving frame covers the change, and is what fades (see startStillCrossfade)
    private var crossfadeStill = false
    private var stillLayer: FrameLayout? = null
    private var stillPicture: ImageView? = null
    private var stillBitmap: Bitmap? = null
    private var stillCopyBusy = false
    private var stillRequest = 0
    private var stillTimeout: Runnable? = null
    private var infoJob: Job? = null
    private var blackHold: Runnable? = null
    private val overlayVisibleAlpha = OverlayOpacityHelper.visibleAlpha(context)
    private val progressBarLocation = GeneralPrefs.progressBarLocation ?: ProgressBarLocation.DISABLED
    private val progressBarOpacity = GeneralPrefs.progressBarOpacity.toFloat() / 100

    // Which engine draws the overlays, and the state the Compose layer observes
    private val useComposeOverlays = GeneralPrefs.useComposeScreensaver
    private val enabledOverlays = EnabledOverlays.types(context)
    private val slotPrefs = SlotHelper.slotPrefs(context)
    private val fadeCorners = GeneralPrefs.overlayFadeCornersSelection
    private val composeAlternate = MutableStateFlow(false)
    private val composeFadeAlpha = MutableStateFlow(overlayVisibleAlpha)
    private val composeFadeAnimate = MutableStateFlow(false)
    private val composeLoadingText = MutableStateFlow("")
    private val composeLoadingSpinner = MutableStateFlow(true)
    private val backgroundVideosColour = ColourHelper.colourFromString(GeneralPrefs.backgroundVideos)

    private var canShowOverlays = false
    private var alternate = false
    private var previousItem = false
    private var explicitSkip = false
    private var canSkip = false

    // myrpi: the fade to black is running, when a press is dropped; firstShown: something has been on screen
    private var dipOut = false
    private var firstShown = false
    private var isPaused = false
        set(value) {
            field = value
            // myrpi: the panel's Pause button shows the real state, also after Next or a new item
            panelStore?.dispatch(PanelEvent.PlaybackPaused(value))
            ahead.onPausedChanged(value)
        }
    private var loopUntilSkipped = GeneralPrefs.loopUntilSkipped
    private var pauseStartTime: Long = 0
    private var sleepTimerJob: Job? = null
    private var overlayHideJob: Job? = null
    private var overlaySettleJob: Job? = null
    private val metadataJobs = mutableMapOf<OverlayType, Job>()
    private var currentMedia: AerialMedia? = null

    /** The description view (my-rpi); the panel switches it and hides it while open. */
    var descriptionLayer: DescriptionLayer? = null
        private set

    /** Told about each item as it loads, for the panel's now-playing title. */
    var onMediaLoaded: ((AerialMedia) -> Unit)? = null
    private var forcedMuteVideo = false
    private var userMutedVideo = !GeneralPrefs.playsVideoAudio
    private val cacheRepository = PlaylistCacheRepository(context)
    private lateinit var videoViewBinding: VideoViewBinding
    private var imageViewBinding: ImageViewBinding

    // myrpi: keeps the item on screen while the panel previews a change (see ItemHold)
    private val hold = ItemHold()

    // myrpi: loads the next item in a hidden second player before the dip (see myrpi/ahead)
    private val videoStack: FrameLayout
    private val aheadHost =
        object : AheadPlayback.Host {
            override val videoStack: ViewGroup get() = this@ScreenController.videoStack
            override val imageRoot: View get() = imageViewBinding.root

            override fun configure(player: VideoPlayerView) = player.setMuteState(forcedMuteVideo, userMutedVideo)

            override fun pickItem(previous: Boolean): AerialMedia? {
                if (!this@ScreenController::playlist.isInitialized) return null
                return if (previous) playlist.previousItem() else playlist.nextItem()
            }

            override fun startDip(
                fresh: Boolean,
                next: AerialMedia,
            ): Boolean {
                if (!canSkip || blackOutMode || isStopped) return false
                // The next item is ready in the hidden player: a crossfade can go, if that is the style
                val settings = transitionSettings()
                val plan = Transition.plan(settings, nextReady = true, freshItem = fresh)
                val from = currentMedia?.type?.let(::kindOf)
                val kinds = "${from ?: "none"}>${kindOf(next.type)}"
                when (Transition.method(settings, from, kindOf(next.type), nextReady = true, freshItem = fresh)) {
                    ChangeMethod.CROSSFADE_STILL -> {
                        startStillCrossfade(plan, kinds)
                    }

                    ChangeMethod.CROSSFADE -> {
                        Log.i(TRANSITION_TAG, "$kinds crossfade ${plan.inMs} ms")
                        startCrossfade(plan)
                    }

                    ChangeMethod.DIP -> {
                        Log.i(TRANSITION_TAG, "$kinds dip (${if (settings.style == TransitionStyle.DIP) "style" else "no fresh item"})")
                        fadeOutCurrentItem(prepared = true)
                    }
                }
                return true
            }

            override fun commit(media: AerialMedia) = loadItem(media, prepared = true)

            override fun releaseIdlePhoto() = imageViewBinding.imagePlayer.stop()
        }
    private val ahead = AheadPlayback(context, aheadHost)
    private val overlayViewBinding: OverlayViewBinding
    private val loadingView: View
    private val overlayView: View
    private var loadingText: TextView
    private var loadingSpinner: View
    private var loadingContainer: View
    private lateinit var videoPlayer: VideoPlayerView
    private var imagePlayer: ImagePlayerView
    private val brightnessView: View
    private val gradientTopView: View
    private val gradientBottomView: View
    private val progressBarView: ProgressBar
    private val notificationContainer: ViewGroup
    val view: View

    private val topLeftIds: List<Int>
    private val topRightIds: List<Int>
    private val bottomLeftIds: List<Int>
    private val bottomRightIds: List<Int>

    var blackOutMode = false
        private set
    var blackOutSource: BlackOutSource = BlackOutSource.NONE
        private set
    private var scheduledBlackoutJob: Job? = null
    private var wasInScheduledBlackoutWindow: Boolean? = null

    init {
        // Which engine this session built. Without it a beta crash report or a "the clock looks
        // wrong" report cannot be attributed to the Compose path, which is the point of shipping
        // the toggle to beta at all. Logged unconditionally: the logging window in FirebaseHelper
        // closed on 2026-11-01, and an attribution tag that never fires cannot do its job.
        FirebaseHelper.analyticsUserProperty(
            name = "use_compose_screensaver",
            value = useComposeOverlays.toString(),
            alwaysLog = true,
        )
        FirebaseHelper.crashlyticsLogKeys(
            key = "use_compose_screensaver",
            value = useComposeOverlays,
            alwaysLog = true,
        )

        val inflater = LayoutInflater.from(context)
        val binding = AerialActivityBinding.inflate(inflater)

        val backgroundLoading = ColourHelper.colourFromString(GeneralPrefs.backgroundLoading)
        val backgroundPhotos = ColourHelper.colourFromString(GeneralPrefs.backgroundPhotos)

        // Setup binding for all views and controls
        view = binding.root
        loadingView = binding.loadingView.root
        loadingView.setBackgroundColor(backgroundLoading)
        loadingText = binding.loadingView.loadingText
        loadingSpinner = binding.loadingView.loadingSpinner
        loadingContainer = binding.loadingView.loadingContainer

        overlayViewBinding = binding.overlayView
        overlayView = overlayViewBinding.root
        gradientTopView = overlayViewBinding.gradientTop
        gradientBottomView = overlayViewBinding.gradientBottom

        val initialVideoRoot = binding.videoView.root
        val videoParent = initialVideoRoot.parent as? ViewGroup
        val videoRoot =
            if (videoParent != null) {
                val index = videoParent.indexOfChild(initialVideoRoot)
                // The player from the inflated layout is discarded here, so release it. Otherwise its
                // ExoPlayer is kept alive by the DefaultBandwidthMeter singleton, which retains the
                // discarded view hierarchy and the Activity for the life of the process.
                binding.videoView.videoPlayer.release()
                videoParent.removeView(initialVideoRoot)
                val replacementVideoRoot = LayoutInflater.from(context).inflate(R.layout.video_view, videoParent, false)
                videoParent.addView(replacementVideoRoot, index)
                replacementVideoRoot
            } else {
                initialVideoRoot
            }

        installVideoView(videoRoot)

        // myrpi: the video player lives in a stack, where a second one can join it
        val videoRootParent = videoRoot.parent as? ViewGroup
        val videoRootIndex = videoRootParent?.indexOfChild(videoRoot) ?: -1
        videoRootParent?.removeView(videoRoot)
        videoStack = FrameLayout(context).apply { addView(videoRoot) }
        videoRootParent?.addView(videoStack, videoRootIndex)

        imageViewBinding = binding.imageView
        imageViewBinding.root.setBackgroundColor(backgroundPhotos)
        imagePlayer = imageViewBinding.imagePlayer
        imagePlayer.setOnPlayerListener(this)

        brightnessView = binding.brightnessView
        progressBarView = binding.progressBar
        notificationContainer = view.findViewById(R.id.notification_container)

        // Setup loading message or hide it
        if (GeneralPrefs.showLoadingText) {
            loadingText.apply {
                textSize = GeneralPrefs.loadingTextSize.toFloat()
                typeface = FontHelper.getTypeface(context, GeneralPrefs.fontTypeface, GeneralPrefs.loadingTextWeight)
                includeFontPadding = false
                val offset = FontHelper.getFontVerticalOffset(context, GeneralPrefs.fontTypeface, textSize)
                setPadding(0, offset, 0, -offset)
            }
        } else {
            loadingContainer.visibility = View.INVISIBLE
        }

        if (useComposeOverlays) {
            installComposeLoading()
        }

        // Setup overlays and set initial positions
        overlayHelper = OverlayHelper(context, GeneralPrefs)
        val overlayIds =
            if (useComposeOverlays) {
                installComposeOverlays()
                OverlayIds(emptyList(), emptyList(), emptyList(), emptyList())
            } else {
                overlayHelper.buildOverlaysAndIds(overlayViewBinding)
            }
        this.bottomLeftIds = overlayIds.bottomLeftIds
        this.bottomRightIds = overlayIds.bottomRightIds
        this.topLeftIds = overlayIds.topLeftIds
        this.topRightIds = overlayIds.topRightIds
        descriptionLayer = DescriptionLayer(context, overlayViewBinding.layout, ::currentVideoPosition)
        bindOverlayState()
        overlayEventBridge.start()

        // Setup progress bar
        if (useComposeOverlays) {
            // The Compose layer draws the bar, so the View stays out of the way entirely.
            progressBarView.visibility = View.GONE
        } else if (progressBarLocation != ProgressBarLocation.DISABLED) {
            val gravity = if (progressBarLocation == ProgressBarLocation.TOP) Gravity.TOP else Gravity.BOTTOM
            (progressBarView.layoutParams as FrameLayout.LayoutParams).gravity = gravity

            progressBarView.alpha = progressBarOpacity
            Timber.i("Progress bar: $progressBarOpacity, $progressBarLocation")

            progressBarView.visibility = View.VISIBLE
        }

        // Setup brightness/dimness
        if (GeneralPrefs.videoBrightness != "100") {
            val view = brightnessView
            view.setBackgroundColor(Color.BLACK)
            view.alpha = abs((GeneralPrefs.videoBrightness.toFloat() - 100) / 100)
            view.visibility = View.VISIBLE
        }

        // Reset animation speed if needed
        if (GeneralPrefs.ignoreAnimationScale) {
            WindowHelper.resetSystemAnimationDuration(context)
        }

        // Gradients - set up backgrounds but visibility will be managed with overlays
        if (GeneralPrefs.showTopGradient) {
            gradientTopView.background = GradientHelper.smoothBackgroundAlt(GradientDrawable.Orientation.TOP_BOTTOM)
            gradientTopView.visibility = View.VISIBLE
        }

        if (GeneralPrefs.showBottomGradient) {
            gradientBottomView.background = GradientHelper.smoothBackgroundAlt(GradientDrawable.Orientation.BOTTOM_TOP)
            gradientBottomView.visibility = View.VISIBLE
        }

        DreamTiming.mark("screen.built")

        // Silent check only: a dream has nowhere sensible to show a dialog, so anything found here
        // is recorded in preferences and offered the next time the settings UI is opened.
        if (UpdateFeature.ENABLED) {
            mainScope.launch {
                UpdateController.checkIfDue(context)
            }
        }

        mainScope.launch {
            // Launch if we have permission
            // Used for a) Skip music tracks b) music info widget
            if (PermissionHelper.hasNotificationListenerPermission(context)) {
                nowPlayingService = NowPlayingService(context)
            }

            if (SonosPrefs.enabled && SonosPrefs.ipAddress.isNotEmpty()) {
                if (PermissionHelper.hasLocalNetworkPermission(context)) {
                    sonosService = SonosService(SonosPrefs.ipAddress, SonosPrefs.pollInterval).also { it.start() }
                } else {
                    Timber.w("SonosService not started: ACCESS_LOCAL_NETWORK permission not granted")
                }
            }

            // Asked of the slot preferences, not of instantiated Views: with the Compose overlay
            // layer there are no MessageOverlay Views, and the API would silently never start.
            if (enabledOverlays.any { it in MESSAGE_OVERLAYS } && GeneralPrefs.messageApiEnabled) {
                KtorServer.start(context) { messageEvent ->
                    GlobalBus.post(messageEvent)
                }
            }

            // Build playlist and start screensaver
            // myrpi: coming back to the home screen reuses the playlist it left
            val mediaResult =
                resume?.let { MediaFetchResult(it.playlist, null) }
                    ?: MediaService(context).fetchMedia { status ->
                        mainScope.launch {
                            onLoadingStatus(status)
                        }
                    }
            playlist = mediaResult.mediaPlaylist
            DreamTiming.mark("playlist.resolved", "size=${playlist.size};cached=${mediaResult.isFromCache}")
            if (playlist.size > 0) {
                Timber.i("Playlist size: ${playlist.size}")
                var startPlayback = true
                if (mediaResult.isFromCache) {
                    Timber.i("Playlist restored from cache - delaying ${CACHE_RESUME_DELAY}ms before starting playback")
                    delay(CACHE_RESUME_DELAY.milliseconds)
                    // stop() cancels mainScope, so a stopped session cannot be observed here;
                    // only a blackout entered while waiting should defer playback. Music, weather
                    // and scheduled blackout must still be set up.
                    startPlayback = !blackOutMode
                    if (!startPlayback) {
                        Timber.i("Blackout entered during cache resume delay, deferring playback start")
                    }
                }
                if (startPlayback) {
                    DreamTiming.mark("playback.start", "cached=${mediaResult.isFromCache}")
                    if (resume != null) loadItem(resume.media, resumeAtMs = resume.positionMs) else loadNextItem()
                    scheduleSleepTimer()
                }
                scheduleScheduledBlackout()
            } else {
                showLoadingError()
            }

            // Setup music service
            setupMusicPlayer(mediaResult.musicPlaylist, mediaResult.musicResumeIndex)

            // Setup weather service
            val hasWeatherNowOverlay = OverlayType.WEATHER1 in enabledOverlays
            val hasForecastOverlay = OverlayType.WEATHER2 in enabledOverlays
            if (hasWeatherNowOverlay || hasForecastOverlay) {
                weatherService =
                    WeatherService(context).apply {
                        startUpdates(
                            fetchCurrentWeather = hasWeatherNowOverlay,
                            fetchForecast = hasForecastOverlay,
                        )
                    }
            }
        }
        // 1. Load playlist
        // 2. load video, setup location/POI, start playback call
        // 3. playback started callback, fade out loading text, fade out loading view
        // 4. when video is almost finished - or skip - fade in loading view
        // 5. goto 2
    }

    private fun scheduleSleepTimer() {
        sleepTimerJob?.cancel()
        val minutes = GeneralPrefs.sleepTimer.toLongOrNull() ?: 0L
        if (minutes <= 0L) {
            Timber.i("Sleep timer disabled")
            return
        }
        Timber.i("Scheduling sleep timer for $minutes minute(s)")
        sleepTimerJob =
            mainScope.launch {
                delay((minutes * 60_000L).milliseconds)
                if (!blackOutMode) {
                    Timber.i("Sleep timer finished - toggling blackout mode")
                    toggleBlackOutMode(BlackOutSource.SLEEP_TIMER)
                }
            }
    }

    private fun scheduleScheduledBlackout() {
        scheduledBlackoutJob?.cancel()
        wasInScheduledBlackoutWindow = null
        if (!GeneralPrefs.scheduledBlackoutEnabled) {
            Timber.i("Scheduled blackout disabled")
            return
        }
        Timber.i("Scheduling blackout check ticker")
        scheduledBlackoutJob =
            mainScope.launch {
                while (true) {
                    checkScheduledBlackout()
                    delay(15_000L.milliseconds)
                }
            }
    }

    private fun checkScheduledBlackout() {
        if (!GeneralPrefs.scheduledBlackoutEnabled) return

        val startTime = parseLocalTime(GeneralPrefs.scheduledBlackoutStart) ?: return
        val endTime = parseLocalTime(GeneralPrefs.scheduledBlackoutEnd) ?: return
        val now = java.time.LocalTime.now()

        val isNowInWindow = ScheduledBlackoutWindow.contains(startTime, endTime, now)

        if (wasInScheduledBlackoutWindow == null) {
            wasInScheduledBlackoutWindow = isNowInWindow
            if (isNowInWindow && !blackOutMode) {
                Timber.i("Initial check: inside scheduled blackout window ($startTime to $endTime)")
                enterBlackOutMode(BlackOutSource.SCHEDULED)
            }
        } else if (isNowInWindow != wasInScheduledBlackoutWindow) {
            wasInScheduledBlackoutWindow = isNowInWindow
            if (isNowInWindow && !blackOutMode) {
                Timber.i("Scheduled blackout window started ($startTime to $endTime)")
                enterBlackOutMode(BlackOutSource.SCHEDULED)
            } else if (!isNowInWindow && blackOutMode && blackOutSource == BlackOutSource.SCHEDULED) {
                Timber.i("Scheduled blackout window ended ($startTime to $endTime)")
                exitBlackOutMode()
            }
        }
    }

    private fun parseLocalTime(timeStr: String): java.time.LocalTime? =
        try {
            val parts = timeStr.split(":")
            if (parts.size == 2) {
                java.time.LocalTime.of(parts[0].trim().toInt(), parts[1].trim().toInt())
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }

    private fun setVideoForcedMute(enabled: Boolean) {
        forcedMuteVideo = enabled
        videoPlayer.setMuteState(forcedMuteVideo, userMutedVideo)
    }

    private fun setupMusicPlayer(
        musicPlaylist: MusicPlaylist?,
        resumeIndex: Int = 0,
    ) {
        val backgroundMusicSelected = GeneralPrefs.playsBackgroundMusic

        if (!backgroundMusicSelected) {
            Timber.i("MusicPlayer: background music not selected, skipping")
            setVideoForcedMute(false)
            return
        }

        if (musicPlaylist == null || musicPlaylist.size == 0) {
            Timber.i("MusicPlayer: no music playlist available, skipping")
            setVideoForcedMute(false)
            return
        }

        setVideoForcedMute(true)

        musicPlayer = MusicPlayer(context, musicPlaylist)
        musicPlayer?.onMediaItemChanged = { saveMusicTrackPosition() }
        musicPlayer?.onPlaybackFailed = { handleMusicPlaybackFailed() }
        musicPlayer?.createPlayer()
        musicPlayer?.load(resumeIndex)
        if (blackOutMode) {
            musicPlayer?.pause()
            Timber.i("MusicPlayer: not starting while blackout is active")
        } else {
            musicPlayer?.play()
            Timber.i("MusicPlayer: playing ${musicPlaylist.size} tracks")
        }
    }

    /**
     * Background music could not recover from a playback error. Release it and stay silent: the
     * user asked for background music, so video audio is not restored over the top of it.
     */
    private fun handleMusicPlaybackFailed() {
        Timber.i("MusicPlayer: playback abandoned, staying silent")
        musicPlayer?.release()
        musicPlayer = null
    }

    private fun loadItem(
        media: AerialMedia,
        prepared: Boolean = false,
        resumeAtMs: Long = 0L,
    ) {
        // myrpi: loading the old way drops whatever was prepared ahead
        if (!prepared) {
            ahead.cancel()
            ahead.shown(media)
        }
        // Reset pause state when loading new item
        isPaused = false
        pauseStartTime = 0
        currentMedia = media
        if (prepared) takeOverPrepared(media)
        overlayStateStore.resetForNextMedia()

        if (media.uri.toString().contains("smb://")) {
            val pattern = Regex("(smb://)([^:]+):([^@]+)@([\\d.]+)/")
            val replacement = "$1****:****@****/"
            val url = pattern.replace(media.uri.toString(), replacement)
            Timber.i("Loading: ${media.metadata.shortDescription} - $url (${media.metadata.pointsOfInterest})")
        } else {
            Timber.i("Loading: ${media.metadata.shortDescription} - ${media.uri} (${media.metadata.pointsOfInterest})")
        }

        updateMetadataOverlayData(media)
        descriptionLayer?.setMedia(media)
        onMediaLoaded?.invoke(media)

        // Set overlay positions
        overlayHelper.assignOverlaysAndIds(
            overlayViewBinding.flowBottomLeft,
            overlayViewBinding.flowBottomRight,
            bottomLeftIds,
            bottomRightIds,
            alternate,
        )

        overlayHelper.assignOverlaysAndIds(
            overlayViewBinding.flowTopLeft,
            overlayViewBinding.flowTopRight,
            topLeftIds,
            topRightIds,
            alternate,
        )

        // The value used for this item, before the flip below - the same corner order the XML
        // path hands to assignOverlaysAndIds()
        composeAlternate.value = alternate

        if (shouldAlternateOverlays) {
            alternate = !alternate
        }

        // Videos
        if (media.type == AerialMediaType.VIDEO) {
            if (!prepared) videoPlayer.setVideo(media, resumeAtMs)
            videoViewBinding.root.visibility = View.VISIBLE
            // In a crossfade the photo that is leaving stays seen until the video has faded in
            if (!crossfading) imageViewBinding.root.visibility = View.INVISIBLE
        }

        // Images
        if (media.type == AerialMediaType.IMAGE) {
            // A video that was skipped, trimmed or looping would otherwise keep playing behind the
            // photo, and its finish callbacks would advance the photo before its timer elapses.
            // (in a crossfade the video that is leaving plays on, fading out, and stops when it is gone)
            if (!crossfading) videoPlayer.suspendPlayback()
            if (!prepared) imagePlayer.setImage(media)
            imageViewBinding.root.visibility = View.VISIBLE
            if (!crossfading) videoViewBinding.root.visibility = View.INVISIBLE
        }

        // Best to rest progress bar (if enabled) before media playback
        if (GeneralPrefs.progressBarLocation != ProgressBarLocation.DISABLED) {
            GlobalBus.post(ProgressBarEvent(ProgressState.RESET))
        }

        // Only a video has playback to start here: starting for a photo would resume the video
        // that was suspended above.
        if (media.type == AerialMediaType.VIDEO) {
            if (prepared) startPrepared() else videoPlayer.start()
        }
        if (prepared && media.type == AerialMediaType.IMAGE) {
            imagePlayer.showPrepared()
        }
    }

    private var stillView: ImageView? = null

    /** myrpi: [picture] stays over everything until the first item has faded in over it. */
    fun showStill(picture: Bitmap) {
        val root = loadingView as? ViewGroup ?: return
        dropStill()
        val still =
            ImageView(context).apply {
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageBitmap(picture)
            }
        // Above the dip's colour, below the loading text
        root.addView(still, 1)
        stillView = still
    }

    private fun dropStill() {
        val still = stillView ?: return
        stillView = null
        (loadingView as? ViewGroup)?.removeView(still)
    }

    /** myrpi: where to carry on next time, or null if nothing has been shown yet. */
    fun resumePoint(): LastPlayback.Resume? {
        val media = currentMedia ?: return null
        if (!this::playlist.isInitialized || !firstShown || blackOutMode) return null
        val position = if (media.type == AerialMediaType.VIDEO) videoPlayer.currentPosition.toLong() else 0L
        return LastPlayback.Resume(playlist, media, position, System.currentTimeMillis())
    }

    /** myrpi: keeps a copy of the picture on screen, to show at once next time. */
    fun keepLastPicture(cacheDir: java.io.File) {
        val media = currentMedia ?: return
        if (!firstShown || blackOutMode) return
        when (media.type) {
            AerialMediaType.VIDEO -> {
                videoPlayer.surfaceForCopy()?.let { PictureCopy.video(it) }?.let { LastPlayback.saveFrame(it, cacheDir) }
            }

            AerialMediaType.IMAGE -> {
                // The photo player on screen, which loading ahead may have swapped
                imageViewBinding.imagePlayer.shownPicture()?.let {
                    PictureCopy.keepPhoto(it, ColourHelper.colourFromString(GeneralPrefs.backgroundPhotos), cacheDir)
                }
            }
        }
    }

    /** myrpi: the player that loaded [media] ahead takes the place of the one on screen. */
    private fun takeOverPrepared(media: AerialMedia) {
        if (media.type == AerialMediaType.VIDEO) {
            val old = videoViewBinding
            old.videoPlayer.setOnPlayerListener(null)
            // In a crossfade it keeps playing under the new one, and is suspended when it has faded
            if (!crossfading) old.videoPlayer.suspendPlayback()
            videoViewBinding = ahead.swapVideo(old, crossfading, crossfadeStill)
            videoPlayer = videoViewBinding.videoPlayer
            videoPlayer.setOnPlayerListener(this)
            videoPlayer.setMuteState(forcedMuteVideo, userMutedVideo)
            // The metadata overlays hold a reference to the player for POI timings.
            renderMetadataOverlays(overlayStateStore.uiState.value)
        } else {
            imagePlayer.setOnPlayerListener(null)
            imageViewBinding = ahead.swapImage(imageViewBinding, crossfading)
            imagePlayer = imageViewBinding.imagePlayer
            imagePlayer.setOnPlayerListener(this)
        }
    }

    /** myrpi: the video loaded ahead was ready before the dip, so there is no "prepared" event to wait for. */
    private fun startPrepared() {
        videoPlayer.activateAhead()
        ahead.takeMetadata()?.let { onVideoMetadataExtracted(it) }
        if (!blackOutMode) fadeInNextItem()
    }

    private fun fadeOutLoadingText() {
        // Fade out container (text + spinner)
        loadingContainer
            .animate()
            .alpha(0f)
            .setDuration(LOADING_FADE_OUT)
            .withEndAction {
                loadingContainer.visibility = View.GONE
            }.start()
    }

    private fun fadeInNextItem() {
        if (blackOutMode) return

        // myrpi: an end remembered for the item that just left no longer counts
        hold.itemChanged()

        // myrpi: how this change runs: the crossfade that is under way, or a dip with the settings as they are now
        val transition = crossfadePlan?.takeIf { crossfading } ?: Transition.plan(transitionSettings(), nextReady = false)
        descriptionLayer?.plan = transition

        // myrpi: the info swaps its text while invisible and fades in as one block with the item. In a
        // crossfade it has left during the first half and comes back in the second.
        currentMedia?.let { media ->
            if (crossfading) {
                infoJob?.cancel()
                infoJob =
                    mainScope.launch {
                        delay(transition.infoOutMs.milliseconds)
                        if (currentMedia === media) descriptionLayer?.itemShown(media)
                    }
            } else {
                descriptionLayer?.itemShown(media)
            }
        }

        savePlaybackPosition()

        canShowOverlays = false
        var startDelay: Long = 0
        val overlayDelay = (overlayVisibilityDelay * 1000) + transition.inMs

        // If first video (ie. screensaver startup), fade out 'loading...' text/spinner
        if (loadingContainer.isVisible) {
            fadeOutLoadingText()
            startDelay = LOADING_DELAY
        }

        // Reset any overlay animations
        overlayHelper.getOverlaysToFade().forEach { view ->
            view.animate()?.cancel()
            view.clearAnimation()
        }

        // What this mode asks for, described once and applied by both engines: the Compose layer,
        // the View overlays and the gradients all take their numbers from the same plan. Seeding the
        // Compose values in a block of their own is what once left SHOW_AFTER_DELAY hidden.
        val plan = overlayVisibilityPlan(overlayVisibilityMode, overlayVisibleAlpha)
        applyOverlayTarget(plan.start)

        if (plan.revealsWhileWaiting) {
            canShowOverlays = true
        }

        plan.afterDelay?.let { target ->
            // One scheduler for the delay: the View animators, the gradients and the Compose fade
            // all start from here, rather than from a startDelay each. A zero-length gradient
            // animator ignores its startDelay, which made the gradient jump ahead of the overlays.
            overlayHideJob?.cancel()
            if (overlayDelay <= 0L) {
                animateOverlayTarget(target) { canShowOverlays = true }
            } else {
                overlayHideJob =
                    mainScope.launch {
                        delay(overlayDelay.milliseconds)
                        overlayHideJob = null
                        animateOverlayTarget(target) { canShowOverlays = true }
                    }
            }
        }

        if (crossfading) {
            runCrossfade(transition)
            return
        }

        // Fade out LoadingView
        // Video should be playing underneath
        loadingView
            .animate()
            .alpha(0f)
            .setStartDelay(startDelay)
            .setDuration(transition.inMs)
            .setInterpolator(transition.curve.interpolator(fadeIn = true))
            .withEndAction {
                loadingView.alpha = 0f
                loadingView.visibility = View.INVISIBLE
                dropStill()
                canSkip = true
                firstShown = true
            }.start()
    }

    /**
     * myrpi: the crossfade (experimental). The next item is ready in the hidden player, with its first
     * frame rendered, so it can be put on screen now, invisible, and faded in over the item that is
     * leaving; the leaving one is stopped and hidden when the fade is over ([finishCrossfade]).
     */
    private fun startCrossfade(
        plan: TransitionPlan,
        still: Boolean = false,
    ) {
        crossfadeStill = still
        canSkip = false
        dipOut = true
        dropStill()
        descriptionLayer?.plan = plan
        descriptionLayer?.dipStarting()
        overlayHelper.findOverlay<MetadataOverlay>().forEach { it.isFadingOutMedia = true }
        if (useComposeOverlays) overlayStateStore.setFadingOutMedia(true)

        when (currentMedia?.type) {
            AerialMediaType.VIDEO -> {
                crossfadeOutVideo = videoViewBinding
                videoPlayer.fadeOutAudio(plan.audioOutMs)
            }

            AerialMediaType.IMAGE -> {
                crossfadeOutImage = imageViewBinding
                // Its end timers stop now; the bitmap stays, for a quick way back
                imageViewBinding.imagePlayer.hold()
            }

            else -> {
                Unit
            }
        }
        crossfadePlan = plan
        crossfading = true
        isPaused = false
        pauseStartTime = 0
        // Posted, so the call that asked for the dip is over before ahead hears that the item is on screen
        val go =
            Runnable {
                if (crossfading) {
                    if (isStopped || blackOutMode) {
                        abortCrossfade()
                    } else {
                        dipOut = false
                        ahead.onDipFinished()
                    }
                }
            }
        val layer = stillLayer
        if (still && layer != null) {
            // The copy has been drawn at least once before the video under it goes away
            layer.postOnAnimation { layer.postOnAnimation(go) }
        } else {
            loadingView.post(go)
        }
    }

    private fun kindOf(type: AerialMediaType) = if (type == AerialMediaType.VIDEO) MediaKind.VIDEO else MediaKind.PHOTO

    /**
     * video -> video: the video's surface is never faded (the framework paints black behind it, and
     * the chip's video planes don't blend). A copy of the frame on screen is taken first, then shown over
     * both players while the new video goes on screen at full alpha under it; the copy is what fades.
     * If the copy fails or is slow, this change is a dip.
     */
    private fun startStillCrossfade(
        plan: TransitionPlan,
        kinds: String,
    ) {
        canSkip = false
        dipOut = true
        val surface = videoPlayer.surfaceForCopy()
        val (w, h) = Transition.stillSize(surface?.width ?: 0, surface?.height ?: 0)
        if (surface == null || w == 0 || stillCopyBusy) {
            fallBackToDip(kinds, if (stillCopyBusy) "an earlier copy is still running" else "no video surface")
            return
        }
        val bitmap = stillBitmap?.takeIf { it.width == w && it.height == h } ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        stillBitmap = bitmap
        val ticket = ++stillRequest
        val started = SystemClock.uptimeMillis()
        stillCopyBusy = true
        val timeout =
            Runnable {
                if (ticket == stillRequest) {
                    stillRequest++
                    fallBackToDip(kinds, "copy took over ${Transition.STILL_TIMEOUT_MS} ms")
                }
            }
        stillTimeout = timeout
        loadingView.postDelayed(timeout, Transition.STILL_TIMEOUT_MS)
        val asked =
            PictureCopy.videoInto(surface, bitmap) { result ->
                loadingView.post {
                    stillCopyBusy = false
                    if (ticket != stillRequest) return@post
                    stillRequest++
                    loadingView.removeCallbacks(timeout)
                    val ms = SystemClock.uptimeMillis() - started
                    if (Transition.stillUsable(result == PixelCopy.SUCCESS, ms)) {
                        Log.i(TRANSITION_TAG, "$kinds crossfade (still) ${plan.inMs} ms, copy $ms ms, ${w}x$h")
                        showCrossfadeStill(surface, bitmap)
                        startCrossfade(plan, still = true)
                    } else {
                        fallBackToDip(kinds, "copy failed ($result) after $ms ms")
                    }
                }
            }
        if (!asked) {
            stillCopyBusy = false
            stillRequest++
            loadingView.removeCallbacks(timeout)
            fallBackToDip(kinds, "copy can't be asked for")
        }
    }

    private fun fallBackToDip(
        kinds: String,
        reason: String,
    ) {
        Log.i(TRANSITION_TAG, "$kinds dip (fallback: $reason)")
        stillTimeout?.let { loadingView.removeCallbacks(it) }
        dipOut = false
        canSkip = true
        fadeOutCurrentItem(prepared = true)
    }

    /** A call that is waiting for the copy of the leaving frame is dropped. */
    private fun cancelStillRequest() {
        stillRequest++
        stillTimeout?.let { loadingView.removeCallbacks(it) }
        stillTimeout = null
    }

    /**
     * The copy of the leaving frame, over both video stacks and the photo player, under the info, the
     * overlays and the dip. It is placed where the video's surface was, so the picture is the same
     * whatever the scale mode; the colour behind it is the video background, as under a video.
     */
    private fun showCrossfadeStill(
        surface: SurfaceView,
        bitmap: Bitmap,
    ) {
        val parent = overlayView.parent as? ViewGroup ?: return
        val layer =
            stillLayer
                ?: FrameLayout(context)
                    .apply {
                        setBackgroundColor(backgroundVideosColour)
                        val picture = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_XY }
                        stillPicture = picture
                        addView(picture)
                    }.also { stillLayer = it }
        if (layer.parent !== parent) {
            (layer.parent as? ViewGroup)?.removeView(layer)
            parent.addView(layer, parent.indexOfChild(overlayView), FrameLayout.LayoutParams(-1, -1))
        }
        val at = IntArray(2)
        val origin = IntArray(2)
        surface.getLocationInWindow(at)
        parent.getLocationInWindow(origin)
        stillPicture?.apply {
            layoutParams =
                FrameLayout.LayoutParams(surface.width, surface.height).apply {
                    leftMargin = at[0] - origin[0]
                    topMargin = at[1] - origin[1]
                }
            setImageBitmap(bitmap)
        }
        layer.animate().cancel()
        layer.alpha = 1f
        layer.visibility = View.VISIBLE
    }

    /** The new item is on screen (see [loadItem]): fade in whichever of the two views is on top. */
    private fun runCrossfade(plan: TransitionPlan) {
        val outVideo = crossfadeOutVideo
        val outImage = crossfadeOutImage
        val incomingIsVideo = currentMedia?.type == AerialMediaType.VIDEO
        // Views draw in order, so what is on top is faded: in if it is the new item, out if it is the old one.
        // Opaque layers blend the same either way (the curve is the new item's, so out runs it backwards).
        val fadingIn: Boolean
        val view: View
        if (incomingIsVideo) {
            // The video is on screen in full (never a partial alpha), under what fades: the copy of the
            // video that left, or the photo that left. The copy fading out is the video fading in.
            val covering = if (crossfadeStill) stillLayer else outImage?.root
            if (covering == null) {
                finishCrossfade()
                return
            }
            fadingIn = false
            view = covering
        } else {
            val parent = imageViewBinding.root.parent as? ViewGroup
            val incomingAbove =
                outImage == null || parent == null || parent.indexOfChild(imageViewBinding.root) > parent.indexOfChild(outImage.root)
            fadingIn = incomingAbove
            view = if (incomingAbove) imageViewBinding.root else outImage!!.root
        }
        crossfadeFadedView = view
        view.animate().cancel()
        view.alpha = if (fadingIn) 0f else 1f
        view
            .animate()
            .alpha(if (fadingIn) 1f else 0f)
            .setDuration(plan.inMs)
            .setInterpolator(plan.curve.interpolator(fadeIn = true))
            .withEndAction { finishCrossfade() }
            .start()
    }

    /** The new item has faded in over the old one: the old one is stopped and hidden, and the screen can change item again. */
    private fun finishCrossfade() {
        if (!crossfading) return
        crossfading = false
        cleanUpCrossfade()
        ahead.endCrossfade()
        canSkip = true
        firstShown = true
    }

    /** Ends a crossfade at once (blackout, closing): no waiting for the fade. */
    private fun abortCrossfade() {
        cancelStillRequest()
        if (!crossfading) return
        crossfading = false
        crossfadeFadedView?.animate()?.cancel()
        infoJob?.cancel()
        cleanUpCrossfade()
        ahead.endCrossfade()
        dipOut = false
    }

    private fun cleanUpCrossfade() {
        crossfadeFadedView = null
        if (crossfadeStill) {
            crossfadeStill = false
            // The bitmap stays for the next change; the view lets go of it
            stillLayer?.apply {
                animate().cancel()
                visibility = View.GONE
            }
            stillPicture?.setImageDrawable(null)
        }
        crossfadePlan = null
        crossfadeOutVideo?.let { out ->
            out.videoPlayer.suspendPlayback()
            out.root.visibility = View.INVISIBLE
            // The hidden player's picture must never be seen; the one on screen is at full again
            if (out !== videoViewBinding) out.videoPlayer.setSurfaceOnTop(false)
        }
        crossfadeOutImage?.let { out ->
            out.root.visibility = View.INVISIBLE
            out.root.alpha = 1f
        }
        crossfadeOutVideo = null
        crossfadeOutImage = null
        imageViewBinding.root.alpha = 1f
        if (currentMedia?.type == AerialMediaType.VIDEO) videoPlayer.setSurfaceOnTop(true)
    }

    private fun fadeOutCurrentItem(prepared: Boolean = false) {
        // myrpi: the dip starts when the next item is ready, not now. A press or an ending while a
        // fade-in runs is kept, and waits for the fade to end; only the dip itself drops them.
        if (!prepared && firstShown && aheadTakesOver()) return
        if (!canSkip) return
        canSkip = false
        dipOut = true
        dropStill()
        // myrpi: the info fades out as one block with the dip, over the same time and with the same curve
        val plan = Transition.plan(transitionSettings(), nextReady = false)
        if (!prepared) Log.i(TRANSITION_TAG, "dip (item loaded the old way)")
        descriptionLayer?.plan = plan
        descriptionLayer?.dipStarting()

        overlayHelper.findOverlay<MetadataOverlay>().forEach {
            it.isFadingOutMedia = true
        }
        // Same guard for the Compose metadata line, which has no View to flag. Only in Compose mode:
        // the store emission re-renders the View overlays, and their updateLocationData clears the flag
        // it has just been given.
        if (useComposeOverlays) {
            overlayStateStore.setFadingOutMedia(true)
        }

        if (currentMedia?.type == AerialMediaType.VIDEO) {
            videoPlayer.fadeOutAudio(plan.audioOutMs)
        }

        // Fade in LoadView (ie. black screen)
        loadingView
            .animate()
            .alpha(1f)
            .setDuration(plan.outMs)
            .setInterpolator(plan.curve.interpolator(fadeIn = false))
            .withStartAction {
                loadingView.visibility = View.VISIBLE
                loadingView.alpha = 0f
            }.withEndAction {
                // Hide content views after faded out
                videoViewBinding.root.visibility = View.INVISIBLE
                // Let setVideo() replace the source without forcing a Realtek codec teardown.

                imageViewBinding.root.visibility = View.INVISIBLE
                // myrpi: a photo that was loaded ahead keeps its bitmap, for a quick way back (see AheadMachine)
                if (prepared) imageViewBinding.imagePlayer.hold() else imageViewBinding.imagePlayer.stop()

                // Reset pause state when transitioning between items
                dipOut = false
                isPaused = false
                pauseStartTime = 0

                if (prepared) {
                    val commit = Runnable { if (blackOutMode) ahead.cancel() else ahead.onDipFinished() }
                    if (plan.blackMs > 0 && !blackOutMode && !isStopped) {
                        // Black is held, then the next item appears; presses meanwhile wait in ahead's queue
                        blackHold = commit
                        loadingView.postDelayed(commit, plan.blackMs)
                    } else {
                        commit.run()
                    }
                    return@withEndAction
                }

                if (!blackOutMode) {
                    val wasExplicitSkip = explicitSkip
                    val loadPreviousItem = previousItem
                    explicitSkip = false
                    previousItem = false

                    if (wasExplicitSkip) {
                        loadNextItem(loadPreviousItem)
                    } else if (loopUntilSkipped && currentMedia != null) {
                        replayCurrentItem()
                    } else {
                        loadNextItem(false)
                    }
                } else {
                    explicitSkip = false
                    previousItem = false
                }
            }.start()
    }

    /**
     * myrpi: hands a change of item to [ahead], which loads the next item first. False means the
     * old way applies: in blackout, or with no playlist. (A looping video never ends, so the
     * ending that comes is a photo's, or a press.)
     */
    private fun aheadTakesOver(): Boolean {
        if (blackOutMode || isStopped) return false
        if (!this::playlist.isInitialized || playlist.size == 0) return false
        val explicit = explicitSkip
        val previous = previousItem
        explicitSkip = false
        previousItem = false
        ahead.changeItem(explicit, previous)
        return true
    }

    private fun replayCurrentItem() {
        val media = currentMedia
        if (media != null) {
            loadItem(media)
        } else {
            loadNextItem()
        }
    }

    private fun showLoadingError() {
        setLoadingText(resources.getString(R.string.loading_error))
        setLoadingSpinnerVisible(false)
    }

    /** Hides both layers, optionally after [delayMillis], then lets a reveal through. */
    private fun hideOverlays(delayMillis: Long = 0L) {
        if (delayMillis <= 0L) {
            animateOverlayTarget(hiddenOverlayTarget) { canShowOverlays = true }
            return
        }
        overlayHideJob?.cancel()
        overlayHideJob =
            mainScope.launch {
                delay(delayMillis.milliseconds)
                overlayHideJob = null
                animateOverlayTarget(hiddenOverlayTarget) { canShowOverlays = true }
            }
    }

    private fun setOverlayInstancesHidden(hidden: Boolean) {
        overlayHelper.findOverlay<NowPlayingOverlay>().forEach { it.isHidden = hidden }
        overlayHelper.findOverlay<WeatherNowOverlay>().forEach { it.isHidden = hidden }
        overlayHelper.findOverlay<WeatherForecastOverlay>().forEach { it.isHidden = hidden }
    }

    private fun renderMetadataOverlays(state: OverlayUiState) {
        overlayHelper.findOverlay<MetadataOverlay>().forEach { overlay ->
            state.metadata[overlay.type]?.let { overlay.render(it, videoPlayer) }
        }
    }

    fun showOverlays() {
        // Only allow reveal when overlays can be hidden
        if (overlayVisibilityMode == MODE_ALWAYS_VISIBLE) return

        // If blackout mode is on, exit
        if (blackOutMode) return

        // If media fading in/out
        if (!canSkip) return

        // Are overlays already visible
        if (!canShowOverlays) return

        canShowOverlays = false
        // A reveal interrupts an auto-hide that has not run yet, including the one this mode
        // scheduled while it was waiting to show. Leaving it in place would hide the layer the
        // viewer has just asked to see.
        overlayHideJob?.cancel()
        overlayHideJob = null
        animateOverlayTarget(visibleOverlayTarget(overlayVisibleAlpha)) {
            // A revealed overlay goes again after the timeout, the manual equivalent of
            // HIDE_AFTER_DELAY
            hideOverlays(overlayRevealTimeout * 1000)
        }
    }

    private fun loadNextItem(previous: Boolean = false) {
        if (!this::playlist.isInitialized || playlist.size == 0) {
            Timber.w("ScreenController: Cannot load an item from an empty playlist")
            showLoadingError()
            return
        }

        val media =
            if (previous) {
                playlist.previousItem()
            } else {
                playlist.nextItem()
            }

        if (media == null) {
            Timber.e("ScreenController: Playlist could not supply an item")
            showLoadingError()
            return
        }

        loadItem(media)
    }

    private fun savePlaybackPosition() {
        if (this::playlist.isInitialized && GeneralPrefs.playlistCache) {
            mainScope.launch {
                Timber.d("PlaylistCache: Saving playback position: ${playlist.currentPosition}")
                cacheRepository.saveMediaPosition(playlist.currentPosition)
            }
        }
    }

    private fun saveMusicTrackPosition() {
        if (GeneralPrefs.playlistCache) {
            mainScope.launch {
                musicPlayer?.let {
                    cacheRepository.saveMusicTrackIndex(it.getCurrentTrackIndex())
                }
            }
        }
    }

    fun stop() {
        if (isStopped) return
        isStopped = true
        hold.release()
        mix?.stop()
        removePanelListener?.invoke()
        ahead.release()
        abortCrossfade()
        infoJob?.cancel()
        blackHold?.let { loadingView.removeCallbacks(it) }
        blackHold = null

        if (GeneralPrefs.playlistCache) {
            // ExoPlayer must be accessed on the main thread
            val trackIndex = musicPlayer?.getCurrentTrackIndex() ?: 0
            runBlocking(Dispatchers.IO) {
                cacheRepository.saveMusicTrackIndex(trackIndex)
            }
        }
        RefreshRateHelper.restoreOriginalMode(context)
        overlayEventBridge.stop()
        // Release before detaching: View.removeCallbacks() does nothing once mAttachInfo is null,
        // which would leave pending delayed messages holding the view and the Activity alive.
        videoPlayer.release()
        // Remove video view from parent to break context reference chain
        val videoParent = videoViewBinding.root.parent as? ViewGroup
        videoParent?.removeView(videoViewBinding.root)
        imagePlayer.release()
        KtorServer.stop()
        nowPlayingService?.stop()
        sonosService?.stop()
        weatherService?.stop()
        musicPlayer?.pause()
        musicPlayer?.release()
        sleepTimerJob?.cancel()
        overlayHideJob?.cancel()
        overlaySettleJob?.cancel()
        scheduledBlackoutJob?.cancel()
        metadataJobs.values.forEach { it.cancel() }
        metadataJobs.clear()
        mainScope.cancel()
    }

    // myrpi: lets the panel's source and scene choices change the playlist while it plays
    private var mix: MixController? = null

    private val mixHost =
        object : MixHost {
            override fun currentMedia(): AerialMedia? = currentMedia

            override fun replacePlaylist(
                playlist: MediaPlaylist,
                skipCurrent: Boolean,
            ) {
                if (isStopped) return
                this@ScreenController.playlist = playlist
                ahead.playlistReplaced()
                if (skipCurrent) skipItem()
            }
        }

    /** Embedded mode: this process can't start the screensaver, the launcher does. */
    var launcherStartsScreensaver = false

    /** Set while a key is handled when Open default screensaver was chosen and the launcher must start it. */
    var screensaverStartRequested = false
    private var panelStore: PanelStore? = null
    private var removePanelListener: (() -> Unit)? = null

    // myrpi: behind the launcher's rows, upstream's "Loading" text never shows, and its overlays
    // (the clock) only show once the rows are gone
    fun setEmbeddedOverlaysShown(shown: Boolean) {
        loadingContainer.visibility = View.GONE
        overlayViewBinding.layout
            .animate()
            .alpha(if (shown) 1f else 0f)
            .setDuration(if (shown) EMBEDDED_OVERLAY_FADE_IN else 0L)
            .start()
    }

    fun attachPanelStore(store: PanelStore) {
        mix?.stop()
        mix = MixController(context, store, mixHost).also { it.start() }
        removePanelListener?.invoke()
        panelStore = store
        val saver = DefaultScreensaver.of(context)
        saver.restorePending()
        store.bind(SharedPrefsAppearanceStore(context.applicationContext), saver)
        removePanelListener =
            store.addEffectListener { effect ->
                if (isStopped) return@addEffectListener
                when (effect) {
                    is PanelEffect.TogglePause -> {
                        if (effect.paused) pauseMedia() else resumeMedia()
                    }

                    is PanelEffect.AppearanceChanged -> {
                        descriptionLayer?.reloadAppearance()
                    }

                    PanelEffect.NextItem -> {
                        // The panel's "Try it": the same as Right on the playback. The preview's hold doesn't stop it.
                        skipItem(previous = false)
                    }

                    PanelEffect.OpenDefaultScreensaver -> {
                        // Embedded: only switch the setting, and tell the launcher (through the key reply) to start it
                        if (saver.open(startItself = !launcherStartsScreensaver) &&
                            launcherStartsScreensaver
                        ) {
                            screensaverStartRequested = true
                        }
                    }

                    else -> {
                        Unit
                    }
                }
            }
        store.dispatch(PanelEvent.PlaybackPaused(isPaused))
    }

    /**
     * myrpi: true while the panel previews a change live: the item stays on screen. Loading ahead
     * goes on; only the automatic fade-out waits. Releasing moves on at once if an end came meanwhile.
     */
    fun holdItem(held: Boolean) {
        if (held) {
            hold.hold()
        } else if (hold.release() && !isStopped) {
            fadeOutCurrentItem()
        }
    }

    fun skipItem(previous: Boolean = false) {
        if (!firstShown) return
        explicitSkip = true
        previousItem = previous
        if (dipOut) {
            // myrpi: a press during the dip waits in ahead's queue and runs after it. Without
            // ahead it is dropped, and must not leave its direction behind.
            if (!aheadTakesOver()) {
                explicitSkip = false
                previousItem = false
            }
            return
        }
        fadeOutCurrentItem()
    }

    fun toggleBlackOutMode(source: BlackOutSource = BlackOutSource.USER) {
        if (!this::playlist.isInitialized || playlist.size == 0) {
            return
        }

        if (!blackOutMode) {
            enterBlackOutMode(source)
        } else if (
            blackOutSource != BlackOutSource.SCHEDULED || source == BlackOutSource.SCHEDULED
        ) {
            exitBlackOutMode()
        }
    }

    /**
     * Enters blackout immediately, including during initial media preparation. The normal
     * fade-out path intentionally requires a fully displayed item, which made scheduled
     * blackout ineffective when the first item was still loading.
     */
    private fun enterBlackOutMode(source: BlackOutSource) {
        blackOutMode = true
        blackOutSource = source
        sleepTimerJob?.cancel()
        canSkip = false
        dipOut = false
        ahead.cancel()
        abortCrossfade()
        blackHold?.let { loadingView.removeCallbacks(it) }
        blackHold = null

        loadingView.animate().cancel()
        loadingView.setBackgroundColor(Color.BLACK)
        loadingContainer.visibility = View.GONE
        loadingView.alpha = 1f
        loadingView.visibility = View.VISIBLE

        videoViewBinding.root.visibility = View.INVISIBLE
        videoViewBinding.videoPlayer.stop()
        imageViewBinding.root.visibility = View.INVISIBLE
        imageViewBinding.imagePlayer.stop()

        // The loading view sits below these layers, so hide them for a true blackout.
        overlayView.visibility = View.INVISIBLE
        progressBarView.visibility = View.INVISIBLE
        brightnessView.visibility = View.INVISIBLE
        notificationContainer.visibility = View.INVISIBLE
        musicPlayer?.pause()
    }

    private fun exitBlackOutMode() {
        blackOutMode = false
        blackOutSource = BlackOutSource.NONE
        loadingView.setBackgroundColor(ColourHelper.colourFromString(GeneralPrefs.backgroundLoading))
        overlayView.visibility = View.VISIBLE
        progressBarView.visibility =
            if (useComposeOverlays || progressBarLocation == ProgressBarLocation.DISABLED) View.GONE else View.VISIBLE
        brightnessView.visibility =
            if (GeneralPrefs.videoBrightness == "100") View.GONE else View.VISIBLE
        notificationContainer.visibility = View.VISIBLE
        loadNextItem()
        musicPlayer?.resume()
        scheduleSleepTimer()
    }

    fun nextTrack() {
        val music = musicPlayer
        if (music != null && music.hasMusic()) {
            music.nextTrack()
            saveMusicTrackPosition()
        } else {
            nowPlayingService?.nextTrack()
        }
    }

    fun previousTrack() {
        val music = musicPlayer
        if (music != null && music.hasMusic()) {
            music.previousTrack()
            saveMusicTrackPosition()
        } else {
            nowPlayingService?.previousTrack()
        }
    }

    fun increaseSpeed() {
        if (blackOutMode) {
            return
        }
        videoPlayer.increaseSpeed()
    }

    fun decreaseSpeed() {
        if (blackOutMode) {
            return
        }
        videoPlayer.decreaseSpeed()
    }

    fun seekForward() {
        if (blackOutMode) {
            return
        }
        videoPlayer.seekForward()
    }

    fun seekBackward() {
        if (blackOutMode) {
            return
        }
        videoPlayer.seekBackward()
    }

    fun togglePause() {
        if (isPaused) {
            resumeMedia()
        } else {
            pauseMedia()
        }
    }

    fun toggleLooping() {
        loopUntilSkipped = !loopUntilSkipped
        // Persist the toggle so the player and the next launch agree on the current state
        GeneralPrefs.loopUntilSkipped = loopUntilSkipped
        videoPlayer.refreshFinishTimer()
        val message =
            if (loopUntilSkipped) {
                resources.getString(
                    R.string.playlist_loop_enabled,
                )
            } else {
                resources.getString(R.string.playlist_loop_disabled)
            }
        NotificationHelper.show(notificationContainer, message)
    }

    fun restartVideo() {
        if (blackOutMode) return
        if (currentMedia?.type != AerialMediaType.VIDEO) return
        // Restart resumes playback, so clear any paused state
        if (isPaused) resumeMedia()
        videoPlayer.restart()
    }

    fun increaseBrightness() = changeBrightness(true)

    fun decreaseBrightness() = changeBrightness(false)

    private fun changeBrightness(increase: Boolean) {
        if (blackOutMode) return

        val brightnessValues = resources.getStringArray(R.array.percentage1_values)
        val currentBrightness = GeneralPrefs.videoBrightness
        val currentIndex = brightnessValues.indexOf(currentBrightness)

        if (currentIndex == -1) return

        if (increase && currentIndex == brightnessValues.size - 1) return
        if (!increase && currentIndex == 0) return

        val newIndex = if (increase) currentIndex + 1 else currentIndex - 1
        val newBrightness = brightnessValues[newIndex]

        GeneralPrefs.videoBrightness = newBrightness

        // Update view
        val view = brightnessView
        if (newBrightness == "100") {
            view.visibility = View.GONE
        } else {
            view.setBackgroundColor(Color.BLACK)
            view.alpha = abs((newBrightness.toFloat() - 100) / 100)
            view.visibility = View.VISIBLE
        }

        // Show notification
        NotificationHelper.show(notificationContainer, resources.getString(R.string.brightness_notification, newBrightness))
    }

    fun toggleMute() {
        videoPlayer.toggleMute()
        userMutedVideo = videoPlayer.mutedState
    }

    private fun pauseMedia() {
        if (isPaused) return

        isPaused = true
        pauseStartTime = System.currentTimeMillis()

        // Pause video if currently showing
        if (videoViewBinding.root.isVisible) {
            videoPlayer.pause()
        }

        // Pause image timer if currently showing
        if (imageViewBinding.root.isVisible) {
            imagePlayer.pauseTimer()
        }

        // Pause progress bar
        if (GeneralPrefs.progressBarLocation != ProgressBarLocation.DISABLED) {
            GlobalBus.post(ProgressBarEvent(ProgressState.PAUSE))
        }
    }

    private fun resumeMedia() {
        if (!isPaused) return

        isPaused = false
        val pauseDuration = System.currentTimeMillis() - pauseStartTime

        // Resume video if currently showing
        if (videoViewBinding.root.isVisible) {
            videoPlayer.resume()
        }

        // Resume image timer if currently showing
        if (imageViewBinding.root.isVisible) {
            imagePlayer.resumeTimer(pauseDuration)
        }

        // Resume progress bar
        if (GeneralPrefs.progressBarLocation != ProgressBarLocation.DISABLED) {
            GlobalBus.post(ProgressBarEvent(ProgressState.RESUME))
        }
    }

    private fun handleError() {
        if (blackOutMode) return

        recreateVideoPlayer()

        mainScope.launch {
            delay(ERROR_DELAY.milliseconds)
            if (loadingView.isVisible) {
                loadNextItem()
            } else {
                explicitSkip = true
                fadeOutCurrentItem()
            }
        }
    }

    private fun installVideoView(
        root: View,
        visibility: Int = View.VISIBLE,
    ) {
        videoViewBinding = VideoViewBinding.bind(root)
        videoViewBinding.root.setBackgroundColor(backgroundVideosColour)
        videoViewBinding.root.visibility = visibility
        videoPlayer = videoViewBinding.videoPlayer
        videoPlayer.setOnPlayerListener(this)
        videoPlayer.setMuteState(forcedMuteVideo, userMutedVideo)
        videoPlayer.setSurfaceOnTop(true)
    }

    private fun recreateVideoPlayer() {
        val oldRoot = videoViewBinding.root
        val videoParent = oldRoot.parent as? ViewGroup ?: return
        val index = videoParent.indexOfChild(oldRoot)
        val previousVisibility = oldRoot.visibility
        videoPlayer.release()
        videoParent.removeView(oldRoot)
        ahead.ownVideoReplaced()

        val replacement = LayoutInflater.from(context).inflate(R.layout.video_view, videoParent, false)
        videoParent.addView(replacement, index)
        installVideoView(replacement, previousVisibility)

        // The metadata overlays hold a reference to the old player for POI timings.
        renderMetadataOverlays(overlayStateStore.uiState.value)
    }

    private fun handlePlaybackSpeedChanged() {
        val message = resources.getString(R.string.playlist_playback_speed_changed, GeneralPrefs.playbackSpeed + "x")
        NotificationHelper.show(notificationContainer, message)
    }

    override fun onVideoPlaybackSpeedChanged() = handlePlaybackSpeedChanged()

    override fun onVideoAlmostFinished() {
        // A video can still report a finish after the screen has moved on to a photo.
        if (!PlaybackCallbacks.videoEventAppliesTo(currentMedia?.type)) return

        // A live stream that is the whole playlist has nothing to advance to, so fadeOutCurrentItem
        // would only reload the same URL through a black screen.
        val isSingleLiveItem =
            this::playlist.isInitialized &&
                PlaybackCallbacks.keepLiveItemOnScreen(currentMedia?.isLive == true, playlist.size)
        if (isSingleLiveItem) {
            Timber.i("Live stream is the only item in the playlist, leaving it playing")
            return
        }

        // myrpi: while the panel previews a change the item stays; the video starts over, the end waits for release
        if (!hold.onEnd()) {
            videoPlayer.restartFromStart()
            return
        }

        fadeOutCurrentItem()
    }

    override fun onVideoNearEnd() {
        if (!blackOutMode && PlaybackCallbacks.videoEventAppliesTo(currentMedia?.type)) ahead.nearEnd()
    }

    override fun onImageNearEnd() {
        if (!blackOutMode && currentMedia?.type == AerialMediaType.IMAGE) ahead.nearEnd()
    }

    override fun onVideoPrepared() {
        if (!blackOutMode && PlaybackCallbacks.videoEventAppliesTo(currentMedia?.type)) fadeInNextItem()
    }

    override fun onVideoError() {
        // A late error from a video must not skip the photo that replaced it.
        if (!PlaybackCallbacks.videoEventAppliesTo(currentMedia?.type)) return
        handleError()
    }

    override fun onVideoMetadataExtracted(metadata: ExtractedVideoMetadata) {
        // A late metadata report from the previous video must not overwrite the photo's details.
        val media = currentMedia?.takeIf { PlaybackCallbacks.videoEventAppliesTo(it.type) } ?: return
        Timber.i("Video metadata: %s", formatVideoMetadataForLog(metadata))
        val changed = applyVideoMetadataToMedia(media, metadata)

        if (changed) {
            updateMetadataOverlayData(media)
        }
    }

    override fun onImageFinished() {
        // myrpi: a photo stays on screen while held; its end waits for release
        if (!hold.onEnd()) return
        fadeOutCurrentItem()
    }

    override fun onImageError() = handleError()

    private fun updateMetadataOverlayData(media: AerialMedia) {
        val metadataSlots =
            listOf(
                OverlayType.METADATA1,
                OverlayType.METADATA2,
                OverlayType.METADATA3,
                OverlayType.METADATA4,
            )

        metadataSlots.forEach { slot ->
            metadataJobs[slot]?.cancel()
            metadataJobs[slot] =
                mainScope.launch {
                    try {
                        val preferences = getMetadataPreferences(slot)
                        val resolved = metadataResolver.resolve(context, media, preferences)
                        if (currentMedia !== media) return@launch

                        overlayStateStore.setMetadata(
                            slot,
                            resolved.text,
                            resolved.poi,
                            resolved.metadataType,
                        )
                    } catch (e: Exception) {
                        Timber.e(e, "Metadata slot $slot resolver failed")
                        if (currentMedia === media) {
                            overlayStateStore.setMetadata(slot, "", emptyMap(), MetadataType.STATIC)
                        }
                    }
                }
        }
    }

    private fun getMetadataPreferences(slot: OverlayType): MetadataResolver.Preferences =
        when (slot) {
            OverlayType.METADATA1 -> {
                MetadataResolver.Preferences(
                    videoSelection = GeneralPrefs.overlayMetadata1Videos,
                    videoFolderDepth = GeneralPrefs.overlayMetadata1VideosFolderLevel.toIntOrNull() ?: 1,
                    videoLocationType =
                        GeneralPrefs.overlayMetadata1VideosLocationType ?: LocationType.CITY_COUNTRY,
                    photoSelection = GeneralPrefs.overlayMetadata1Photos,
                    photoFolderDepth = GeneralPrefs.overlayMetadata1PhotosFolderLevel.toIntOrNull() ?: 1,
                    photoLocationType =
                        GeneralPrefs.overlayMetadata1PhotosLocationType ?: LocationType.CITY_COUNTRY,
                    photoDateType =
                        GeneralPrefs.overlayMetadata1PhotosDateType ?: DateType.COMPACT,
                    photoDateCustom = GeneralPrefs.overlayMetadata1PhotosDateCustom,
                )
            }

            OverlayType.METADATA2 -> {
                MetadataResolver.Preferences(
                    videoSelection = GeneralPrefs.overlayMetadata2Videos,
                    videoFolderDepth = GeneralPrefs.overlayMetadata2VideosFolderLevel.toIntOrNull() ?: 1,
                    videoLocationType =
                        GeneralPrefs.overlayMetadata2VideosLocationType ?: LocationType.CITY_COUNTRY,
                    photoSelection = GeneralPrefs.overlayMetadata2Photos,
                    photoFolderDepth = GeneralPrefs.overlayMetadata2PhotosFolderLevel.toIntOrNull() ?: 1,
                    photoLocationType =
                        GeneralPrefs.overlayMetadata2PhotosLocationType ?: LocationType.CITY_COUNTRY,
                    photoDateType =
                        GeneralPrefs.overlayMetadata2PhotosDateType ?: DateType.COMPACT,
                    photoDateCustom = GeneralPrefs.overlayMetadata2PhotosDateCustom,
                )
            }

            OverlayType.METADATA3 -> {
                MetadataResolver.Preferences(
                    videoSelection = GeneralPrefs.overlayMetadata3Videos,
                    videoFolderDepth = GeneralPrefs.overlayMetadata3VideosFolderLevel.toIntOrNull() ?: 1,
                    videoLocationType =
                        GeneralPrefs.overlayMetadata3VideosLocationType ?: LocationType.CITY_COUNTRY,
                    photoSelection = GeneralPrefs.overlayMetadata3Photos,
                    photoFolderDepth = GeneralPrefs.overlayMetadata3PhotosFolderLevel.toIntOrNull() ?: 1,
                    photoLocationType =
                        GeneralPrefs.overlayMetadata3PhotosLocationType ?: LocationType.CITY_COUNTRY,
                    photoDateType =
                        GeneralPrefs.overlayMetadata3PhotosDateType ?: DateType.COMPACT,
                    photoDateCustom = GeneralPrefs.overlayMetadata3PhotosDateCustom,
                )
            }

            else -> {
                MetadataResolver.Preferences(
                    videoSelection = GeneralPrefs.overlayMetadata4Videos,
                    videoFolderDepth = GeneralPrefs.overlayMetadata4VideosFolderLevel.toIntOrNull() ?: 1,
                    videoLocationType =
                        GeneralPrefs.overlayMetadata4VideosLocationType ?: LocationType.CITY_COUNTRY,
                    photoSelection = GeneralPrefs.overlayMetadata4Photos,
                    photoFolderDepth = GeneralPrefs.overlayMetadata4PhotosFolderLevel.toIntOrNull() ?: 1,
                    photoLocationType =
                        GeneralPrefs.overlayMetadata4PhotosLocationType ?: LocationType.CITY_COUNTRY,
                    photoDateType =
                        GeneralPrefs.overlayMetadata4PhotosDateType ?: DateType.COMPACT,
                    photoDateCustom = GeneralPrefs.overlayMetadata4PhotosDateCustom,
                )
            }
        }

    override fun onImagePrepared() {
        Timber.d("onImagePrepared")
        if (blackOutMode) return
        currentMedia
            ?.takeIf { it.type == AerialMediaType.IMAGE }
            ?.let { updateMetadataOverlayData(it) }
        fadeInNextItem()
    }

    private fun bindOverlayState() {
        mainScope.launch {
            overlayStateStore.uiState.collectLatest { state ->
                renderOverlayState(state)
            }
        }
    }

    private fun renderOverlayState(state: OverlayUiState) {
        renderMetadataOverlays(state)

        overlayHelper.findOverlay<NowPlayingOverlay>().forEach {
            it.render(state.nowPlaying)
        }

        overlayHelper.findOverlay<WeatherNowOverlay>().forEach {
            it.render(state.weather)
        }

        overlayHelper.findOverlay<WeatherForecastOverlay>().forEach {
            it.render(state.forecast)
        }

        overlayHelper.findOverlay<MessageOverlay>().forEach { overlay ->
            overlay.render(state.message[overlay.type] ?: MessageOverlayState())
        }

        // The Compose bar animates itself from state.progress; driving the View as well would
        // animate a second, hidden bar.
        if (!useComposeOverlays) {
            progressBarView.render(state.progress)
        }
    }

    private fun currentVideoPosition(): Long = if (this::videoPlayer.isInitialized) videoPlayer.currentPosition.toLong() else 0L

    /** Puts both layers straight into [target]: the state a mode starts in, not a transition. */
    private fun applyOverlayTarget(target: OverlayVisibilityTarget) {
        overlaySettleJob?.cancel()
        overlaySettleJob = null
        overlayHelper.getOverlaysToFade().forEach { it.alpha = target.alpha }
        setGradients(target, animate = false)
        setComposeFadeAlpha(target.alpha, animate = false)
    }

    /**
     * Moves both layers to [target] with the usual fade. Callers own the delay, so the View
     * animators, the gradients and the Compose fade cannot start at different times.
     *
     * [onSettled] runs when the transition is over, which is straight away in Compose mode: the
     * layer has no Views to animate.
     */
    private fun animateOverlayTarget(
        target: OverlayVisibilityTarget,
        onSettled: (() -> Unit)? = null,
    ) {
        overlaySettleJob?.cancel()
        overlaySettleJob = null
        val hiding = target.alpha <= 0f
        overlayHelper.isHidden = hiding
        setOverlayInstancesHidden(hiding)

        val overlaysToFade = overlayHelper.getOverlaysToFade()
        if (overlaysToFade.isEmpty()) {
            // The View path has nothing to animate, but the Compose layer always does: settle
            // after the fade, so a reveal cannot race a transition that is still running
            // (SHOW_AFTER_DELAY) and the reveal timeout starts when the layer is actually visible.
            if (useComposeOverlays) {
                val fadeDuration = if (hiding) overlayFadeOut else overlayFadeIn
                overlaySettleJob =
                    mainScope.launch {
                        delay(fadeDuration.milliseconds)
                        overlaySettleJob = null
                        onSettled?.invoke()
                    }
            } else {
                onSettled?.invoke()
            }
        } else {
            overlaysToFade.forEachIndexed { index, view ->
                val animator =
                    view
                        .animate()
                        .alpha(target.alpha)
                        .setStartDelay(0)
                        .setDuration(if (hiding) overlayFadeOut else overlayFadeIn)

                // Only set the end action on the last overlay
                if (index == overlaysToFade.lastIndex) {
                    animator.withEndAction { onSettled?.invoke() }
                }
                animator.start()
            }
        }

        setGradients(target, animate = true)
        setComposeFadeAlpha(target.alpha, animate = true)
    }

    /**
     * Applies [target]'s gradient to the rows that follow the overlays. Both engines are given the
     * same number; what differs is only how a row is asked whether it should move at all.
     */
    private fun setGradients(
        target: OverlayVisibilityTarget,
        animate: Boolean,
    ) {
        if (useComposeOverlays) {
            setComposeGradientAlpha(target.gradient, animate)
            return
        }

        // A row is only managed when its overlays fade and none of them stay: a persistent overlay
        // keeps the gradient it is backed by.
        if (GeneralPrefs.showTopGradient && overlayHelper.hasTopOverlaysToFade() && !overlayHelper.hasTopPersistentOverlays()) {
            applyGradientAlpha(gradientTopView, target.gradient, animate)
        }
        if (GeneralPrefs.showBottomGradient && overlayHelper.hasBottomOverlaysToFade() && !overlayHelper.hasBottomPersistentOverlays()) {
            applyGradientAlpha(gradientBottomView, target.gradient, animate)
        }
    }

    /**
     * Sets the gradient alphas for the Compose overlay layer.
     *
     * The XML path asks OverlayHelper, which inspects the instantiated overlay Views to decide
     * whether a row has anything to fade and whether anything stays visible. There are no such
     * Views in Compose mode, so the same questions are answered from the slot preferences. A row
     * is only managed when its overlays fade: with a persistent overlay the gradient has to stay,
     * so it is left alone at whatever alpha it already had.
     */
    private fun setComposeGradientAlpha(
        alpha: Float,
        animate: Boolean,
    ) {
        // The same value the overlay layer is using, not the mutable field: the field is flipped
        // after loadItem, while the Compose layer keeps the value it was given for the item.
        val corners = overlayCorners(slotPrefs, composeAlternate.value)

        if (GeneralPrefs.showTopGradient && shouldFadeRow(listOf(corners.topStart, corners.topEnd), fadeCorners)) {
            applyGradientAlpha(gradientTopView, alpha, animate)
        }

        if (GeneralPrefs.showBottomGradient && shouldFadeRow(listOf(corners.bottomStart, corners.bottomEnd), fadeCorners)) {
            applyGradientAlpha(gradientBottomView, alpha, animate)
        }
    }

    private fun applyGradientAlpha(
        view: View,
        alpha: Float,
        animate: Boolean,
    ) {
        if (!animate) {
            view.animate().cancel()
            view.alpha = alpha
            return
        }

        view
            .animate()
            .alpha(alpha)
            .setStartDelay(0)
            .setDuration(if (alpha >= 1f) overlayFadeIn else overlayFadeOut)
            .start()
    }

    /**
     * Applies a playlist fetch status to the loading indicator.
     *
     * A named function rather than a body inlined into the MediaService callback, so the loading
     * state can be driven from a unit test without running a fetch.
     */
    internal fun onLoadingStatus(status: LoadingStatus) {
        setLoadingText(
            when (status) {
                LoadingStatus.RESUMING -> resources.getString(R.string.loading_resuming)
                LoadingStatus.BUILDING -> resources.getString(R.string.loading_building)
                LoadingStatus.LOADING -> resources.getString(R.string.loading_title)
            },
        )
        setLoadingSpinnerVisible(true)
    }

    /** Whether the Compose loading indicator is showing. Used by the loading indicator test. */
    internal val composeLoadingIndicatorVisible: Boolean
        get() = composeLoadingSpinner.value

    /** The alpha the Compose overlay layer is fading towards, for the fade/reveal tests. */
    internal val fadingOutMedia: Boolean
        get() = overlayStateStore.uiState.value.fadingOutMedia

    internal val composeFade: Float
        get() = composeFadeAlpha.value

    /** Whether a user reveal is currently accepted, for the auto-hide/reveal tests. */
    internal val canRevealOverlays: Boolean
        get() = canShowOverlays

    private fun setLoadingText(text: String) {
        if (!useComposeOverlays) {
            loadingText.text = text
        }
        composeLoadingText.value = text
    }

    private fun setLoadingSpinnerVisible(visible: Boolean) {
        // installComposeLoading() hides the XML spinner and label, and the Compose indicator
        // replaces them. Re-showing the View here would draw a second spinner beside it.
        if (!useComposeOverlays) {
            loadingSpinner.visibility = if (visible) View.VISIBLE else View.GONE
        }
        composeLoadingSpinner.value = visible
    }

    /**
     * The Compose counterpart of loading_view.xml's spinner and status text.
     *
     * Added inside the existing loading_container so its visibility, margins and fade out keep
     * working unchanged: the View animations still drive the parent, and the Compose content goes
     * with it.
     */
    private fun installComposeLoading() {
        loadingSpinner.visibility = View.GONE
        loadingText.visibility = View.GONE

        val sizeSp = GeneralPrefs.loadingTextSize.toFloat()
        val weight = GeneralPrefs.loadingTextWeight
        val composeView =
            ComposeView(context).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                layoutParams =
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    )
                setContent {
                    val text by composeLoadingText.collectAsStateWithLifecycle()
                    val spinner by composeLoadingSpinner.collectAsStateWithLifecycle()

                    AerialTheme {
                        LoadingIndicator(
                            text = text,
                            spinnerVisible = spinner,
                            sizeSp = sizeSp,
                            weight = weight,
                        )
                    }
                }
            }

        (loadingContainer as? ViewGroup)?.addView(composeView)
    }

    /**
     * Hosts the Compose overlay layer inside overlay_view.
     *
     * Not at the root of aerial_activity: a FrameLayout draws children in order, so appending it
     * there would put the overlays above the brightness dimmer and above the notification toasts.
     * Living under overlayView also means blackout mode hides them, as it hides the XML overlays.
     */
    private fun installComposeOverlays() {
        val composeView =
            ComposeView(context).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                layoutParams =
                    ConstraintLayout
                        .LayoutParams(
                            ConstraintLayout.LayoutParams.MATCH_CONSTRAINT,
                            ConstraintLayout.LayoutParams.MATCH_CONSTRAINT,
                        ).apply {
                            topToTop = ConstraintLayout.LayoutParams.PARENT_ID
                            bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
                            startToStart = ConstraintLayout.LayoutParams.PARENT_ID
                            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
                        }
                setContent {
                    val state by overlayStateStore.uiState.collectAsStateWithLifecycle()
                    val alternatePosition by composeAlternate.collectAsStateWithLifecycle()
                    val fade by composeFadeAlpha.collectAsStateWithLifecycle()
                    val animateFade by composeFadeAnimate.collectAsStateWithLifecycle()

                    AerialTheme {
                        Box(modifier = Modifier.fillMaxSize()) {
                            ScreensaverOverlays(
                                state = state,
                                slots = slotPrefs,
                                alternate = alternatePosition,
                                visibleAlpha = overlayVisibleAlpha,
                                videoPosition = ::currentVideoPosition,
                                fadeAlpha = fade,
                                animateFade = animateFade,
                                fadeInDurationMillis = overlayFadeIn.toInt(),
                                fadeOutDurationMillis = overlayFadeOut.toInt(),
                                fadeCorners = fadeCorners,
                            )

                            // Outside ScreensaverOverlays so the bar tracks playback rather than
                            // the overlay fade, and hidden with the layer during blackout.
                            ProgressBarOverlay(
                                state = state.progress,
                                location = progressBarLocation,
                                opacity = progressBarOpacity,
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .align(
                                            if (progressBarLocation == ProgressBarLocation.TOP) {
                                                Alignment.TopCenter
                                            } else {
                                                Alignment.BottomCenter
                                            },
                                        ),
                            )
                        }
                    }
                }
            }

        overlayViewBinding.layout.addView(composeView)

        // The Compose layer replaces the four XML corners. The gradients stay Views so their own
        // fade behaviour keeps working while the overlays move to Compose.
        with(overlayViewBinding) {
            flowTopLeft.visibility = View.GONE
            flowTopRight.visibility = View.GONE
            flowBottomLeft.visibility = View.GONE
            flowBottomRight.visibility = View.GONE
        }
    }

    private fun setComposeFadeAlpha(
        alpha: Float,
        animate: Boolean,
    ) {
        if (!useComposeOverlays) return
        composeFadeAlpha.value = alpha
        composeFadeAnimate.value = animate
    }

    companion object {
        const val TRANSITION_TAG = "AvTransition"
        const val LOADING_FADE_OUT: Long = 300 // Fade out loading text
        const val EMBEDDED_OVERLAY_FADE_IN: Long = 400 // myrpi: overlays once the launcher's rows are gone
        const val LOADING_DELAY: Long = 300 // Delay before fading out loading view
        const val ERROR_DELAY: Long = 1000 // Delay before loading next item, after error
        const val CACHE_RESUME_DELAY: Long = 300 // Delay before starting playback when restoring from cache

        private val MESSAGE_OVERLAYS =
            setOf(OverlayType.MESSAGE1, OverlayType.MESSAGE2, OverlayType.MESSAGE3, OverlayType.MESSAGE4)
    }
}
