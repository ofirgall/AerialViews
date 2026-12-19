package com.neilturner.aerialviews.providers

import android.content.Context
import androidx.core.net.toUri
import com.neilturner.aerialviews.models.enums.AerialMediaSource
import com.neilturner.aerialviews.models.enums.AerialMediaType
import com.neilturner.aerialviews.models.enums.ProviderSourceType
import com.neilturner.aerialviews.models.prefs.settingsHashWithPrefix
import com.neilturner.aerialviews.models.videos.AerialMedia
import com.neilturner.aerialviews.models.videos.AerialMediaMetadata
import com.neilturner.aerialviews.myrpi.photos.PiPhotoLoader
import com.neilturner.aerialviews.myrpi.photos.PiPhotoScenes
import com.neilturner.aerialviews.myrpi.photos.PiPhotoSources
import com.neilturner.aerialviews.myrpi.photos.PiPhotosPrefs
import com.neilturner.aerialviews.myrpi.photos.PiPhotosStatus
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.util.concurrent.TimeUnit

/**
 * The photos the Pi collected, read from its `launcher.json`. Logic lives in `myrpi.photos`; this
 * only wires it to the playlist. The video/photo mix is limited in MediaService.
 */
class PiPhotosMediaProvider(
    context: Context,
    private val prefs: PiPhotosPrefs = PiPhotosPrefs,
    private val loader: PiPhotoLoader = PiPhotoLoader(::download),
) : MediaProvider(context) {
    // The Pi is on the local network, so WiFi-only mode must not drop it.
    override val type = ProviderSourceType.LOCAL

    override val enabled: Boolean
        get() = prefs.enabled

    override fun settingsHash(): String = prefs.settingsHashWithPrefix("pi_photos_")

    override suspend fun fetch(): ProviderFetchResult {
        val result = loader.load(prefs.url)
        PiPhotosStatus.update(result.reachable, result.photos.size, result.photos)
        val photos = PiPhotoScenes.filter(PiPhotoSources.filter(result.photos, prefs.sourcesOff), prefs.scene, prefs.subjectsOff)
        Timber.i("Pi photos: ${result.photos.size} in feed, ${photos.size} in the chosen sources and scenes")
        val media =
            photos.map {
                AerialMedia(
                    it.url.trim().toUri(),
                    type = AerialMediaType.IMAGE,
                    source = AerialMediaSource.PI_PHOTOS,
                    metadata =
                        AerialMediaMetadata(
                            title = it.title.trim(),
                            scene = PiPhotoScenes.sceneTypeOf(it),
                            sceneLabel = PiPhotoScenes.sceneLabelOf(it, prefs.scene, prefs.subjectsOff),
                            sourceLine = it.sourceLine,
                            photoSourceId = PiPhotoSources.idOf(it),
                        ),
                )
            }
        return ProviderFetchResult.Success(media = media, summary = "")
    }

    override suspend fun fetchMetadata(media: List<AerialMedia>): List<AerialMedia> = media

    private companion object {
        val client: OkHttpClient by lazy {
            OkHttpClient
                .Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .callTimeout(15, TimeUnit.SECONDS)
                .build()
        }

        suspend fun download(url: String): String {
            val request = Request.Builder().url(url.trim()).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                return response.body.string()
            }
        }
    }
}
