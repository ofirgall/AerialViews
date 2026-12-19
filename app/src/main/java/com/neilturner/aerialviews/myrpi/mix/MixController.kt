package com.neilturner.aerialviews.myrpi.mix

import android.content.Context
import com.neilturner.aerialviews.R
import com.neilturner.aerialviews.data.network.JsonHelper.parseJson
import com.neilturner.aerialviews.models.MediaPlaylist
import com.neilturner.aerialviews.models.enums.AerialMediaSource
import com.neilturner.aerialviews.models.enums.AerialMediaType
import com.neilturner.aerialviews.models.enums.TimeOfDay
import com.neilturner.aerialviews.models.videos.AbstractVideo
import com.neilturner.aerialviews.models.videos.AerialMedia
import com.neilturner.aerialviews.models.videos.AmazonVideos
import com.neilturner.aerialviews.models.videos.Apple2018Videos
import com.neilturner.aerialviews.models.videos.Comm1Videos
import com.neilturner.aerialviews.models.videos.Comm2Videos
import com.neilturner.aerialviews.myrpi.panel.PanelEffect
import com.neilturner.aerialviews.myrpi.panel.PanelEvent
import com.neilturner.aerialviews.myrpi.panel.PanelSource
import com.neilturner.aerialviews.myrpi.panel.PanelStore
import com.neilturner.aerialviews.myrpi.photos.PiPhotoSources
import com.neilturner.aerialviews.myrpi.photos.PiPhotosPrefs
import com.neilturner.aerialviews.myrpi.photos.PiPhotosStatus
import com.neilturner.aerialviews.providers.PiPhotosMediaProvider
import com.neilturner.aerialviews.services.MediaService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/** What the mix needs from the screen: the item on screen, and a way to swap the playlist. Main thread. */
interface MixHost {
    fun currentMedia(): AerialMedia?

    fun replacePlaylist(
        playlist: MediaPlaylist,
        skipCurrent: Boolean,
    )
}

/**
 * Applies the panel's source and scene choices: saves them as they change, keeps the counts up to
 * date while the panel is open, and swaps in a new playlist when it closes.
 */
class MixController(
    private val context: Context,
    private val store: PanelStore,
    private val host: MixHost,
    private val prefs: MixPrefs = MixPrefs(KotprefMixStore),
    /** Builds the whole playlist again; null if it could not. */
    private val build: suspend () -> MediaPlaylist? = { MediaService(context).fetchMedia().mediaPlaylist },
    private val loadVideos: suspend () -> Map<VideoSource, List<CatalogVideo>> = { loadCatalogVideos(context) },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var rebuild: Job? = null
    private var removeListener: (() -> Unit)? = null
    private var catalog = MixCatalog()

    fun start() {
        removeListener = store.addEffectListener(::onEffect)
        scope.launch {
            val videos =
                try {
                    withContext(Dispatchers.IO) { loadVideos() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Mix: could not read the video lists, counts stay unknown")
                    emptyMap()
                }
            catalog = catalog.copy(videos = videos)
            recount()
        }
        PiPhotosStatus.state
            .onEach { s ->
                catalog = catalog.copy(piPhotos = if (s.reachable == null) null else s.photos, piReachable = s.reachable)
                val ids = PiPhotoSources.idsIn(s.photos)
                store.dispatch(PanelEvent.PhotoSourcesLoaded(ids, prefs.photoSourcesOn(ids)))
                recount()
            }.launchIn(scope)
        // The playlist only reads the feed when the Pi's photos are on. Read it once for the panel's
        // card if they are off. fetch() doesn't look at the "enabled" setting.
        if (PiPhotosStatus.state.value.reachable == null && PiPhotosPrefs.url.isNotBlank()) {
            scope.launch(Dispatchers.IO) {
                try {
                    PiPhotosMediaProvider(context).fetch()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Mix: Pi photos feed could not be read for the panel")
                }
            }
        }
    }

    fun stop() {
        removeListener?.invoke()
        removeListener = null
        scope.cancel()
    }

    private fun onEffect(effect: PanelEffect) {
        when (effect) {
            is PanelEffect.SourcesChanged -> {
                prefs.saveSources(effect.sources, store.state.value.photoIds)
                recount()
            }

            is PanelEffect.ScenesChanged -> {
                prefs.saveScenes(effect.scenes, effect.tagsOff, effect.subjectsOff)
                recount()
            }

            is PanelEffect.Close -> {
                if (effect.changedSources || effect.changedScenes) rebuildPlaylist()
            }

            else -> {
                Unit
            }
        }
    }

    /** Counts per source for the current scenes, from the lists in memory, and "nothing matches" if so. */
    private fun recount() {
        val state = store.state.value
        val timeOfDay = VideoSource.entries.associateWith { KotprefMixStore.getSet(it.timeOfDayKey).orEmpty() }
        val info = MixCounts.sourceInfo(catalog, state.scenesOn, timeOfDay, state.tagsOff, state.subjectsOff)
        store.dispatch(PanelEvent.SourceInfoChanged(info))
        store.dispatch(PanelEvent.FilterCountsChanged(MixCounts.filterCounts(catalog, state.sourcesOn, timeOfDay)))
        val empty = MixCounts.nothingMatches(state.sourcesOn, store.state.value.sourceInfo)
        val message = store.state.value.message
        if (empty && message == null) {
            store.dispatch(PanelEvent.ShowMessage(MixCounts.NOTHING_MATCHES))
        } else if (!empty && message == MixCounts.NOTHING_MATCHES) {
            store.dispatch(PanelEvent.ShowMessage(null))
        }
    }

    private fun rebuildPlaylist() {
        rebuild?.cancel()
        val state = store.state.value
        val sources = state.sourcesOn
        val scenes = state.scenesOn
        val tagsOff = state.tagsOff
        val subjectsOff = state.subjectsOff
        rebuild =
            scope.launch {
                val playlist =
                    try {
                        withContext(Dispatchers.IO) { build() }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.e(e, "Mix: could not build the new playlist, keeping the old one")
                        null
                    }
                val change = MixDecision.change(playlist?.size, currentFacts(), sources, scenes, tagsOff, subjectsOff)
                when (change) {
                    is PlaylistChange.Replace -> {
                        Timber.i("Mix: new playlist of ${playlist?.size} items, skipping current: ${change.skipCurrent}")
                        host.replacePlaylist(requireNotNull(playlist), change.skipCurrent)
                    }

                    PlaylistChange.Keep -> {
                        Timber.w("Mix: new playlist is empty or failed, keeping the old one")
                    }
                }
            }
    }

    private fun currentFacts(): ItemFacts? = host.currentMedia()?.let { factsOf(it) }

    private fun factsOf(media: AerialMedia): ItemFacts {
        val source =
            when (media.source) {
                AerialMediaSource.APPLE -> PanelSource.APPLE
                AerialMediaSource.AMAZON -> PanelSource.AMAZON
                AerialMediaSource.COMM1, AerialMediaSource.COMM2 -> PanelSource.COMMUNITY
                AerialMediaSource.PI_PHOTOS -> PanelSource.PhotosPlaceholder
                else -> null
            }
        val photo =
            if (source == PanelSource.PhotosPlaceholder) {
                val uri = media.uri.toString()
                catalog.piPhotos?.firstOrNull { it.url.trim() == uri }
            } else {
                null
            }
        // A Pi photo is judged by its own source; if the feed no longer has it, by the photos in general
        val photoSource =
            when {
                photo != null -> PanelSource.Photo(PiPhotoSources.idOf(photo))
                media.metadata.photoSourceId.isNotEmpty() -> PanelSource.Photo(media.metadata.photoSourceId)
                else -> source
            }
        val scene = if (media.type == AerialMediaType.VIDEO) media.metadata.scene.name else null
        return ItemFacts(photoSource, scene, photo)
    }

    companion object {
        /** Every video of each collection (the bundled lists), before any scene or time-of-day choice. */
        suspend fun loadCatalogVideos(context: Context): Map<VideoSource, List<CatalogVideo>> {
            fun entries(assets: List<AbstractVideo>?) =
                assets.orEmpty().map { CatalogVideo(it.scene.uppercase(), TimeOfDay.fromString(it.timeOfDay).toString()) }
            return mapOf(
                VideoSource.APPLE to entries(parseJson<Apple2018Videos>(context, R.raw.tvos26).assets),
                VideoSource.AMAZON to entries(parseJson<AmazonVideos>(context, R.raw.fireos8).assets),
                VideoSource.COMM1 to entries(parseJson<Comm1Videos>(context, R.raw.comm1).assets),
                VideoSource.COMM2 to entries(parseJson<Comm2Videos>(context, R.raw.comm2).assets),
            )
        }
    }
}
