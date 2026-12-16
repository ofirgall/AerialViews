package com.neilturner.aerialviews.myrpi.photos

import timber.log.Timber

data class PiPhotoLoadResult(
    val reachable: Boolean,
    /** Every usable photo in the feed (own server only), before scene filtering. */
    val photos: List<PiPhoto>,
)

/** Fetches and parses the feed. Never throws: any error means no photos. */
class PiPhotoLoader(
    private val fetch: suspend (url: String) -> String,
) {
    suspend fun load(feedUrl: String): PiPhotoLoadResult {
        if (feedUrl.isBlank()) return PiPhotoLoadResult(reachable = false, photos = emptyList())
        return try {
            PiPhotoLoadResult(reachable = true, photos = PiPhotoParser.parse(fetch(feedUrl), feedUrl))
        } catch (ex: kotlinx.coroutines.CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.w(ex, "Pi photos: feed not available")
            PiPhotoLoadResult(reachable = false, photos = emptyList())
        }
    }
}
