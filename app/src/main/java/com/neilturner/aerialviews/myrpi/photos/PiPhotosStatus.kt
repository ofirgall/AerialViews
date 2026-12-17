package com.neilturner.aerialviews.myrpi.photos

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the last fetch of the Pi's feed found, for the panel's "not available" / "50 photos" card. */
data class PiPhotosState(
    /** null until a fetch has happened. */
    val reachable: Boolean? = null,
    /** Photos in the feed on the Pi's own server, before scene filtering and limiting. */
    val photoCount: Int = 0,
    /** The feed's photos, unfiltered, kept so the panel can count scenes without fetching again. */
    val photos: List<PiPhoto> = emptyList(),
)

object PiPhotosStatus {
    private val _state = MutableStateFlow(PiPhotosState())
    val state: StateFlow<PiPhotosState> = _state

    fun update(
        reachable: Boolean,
        photoCount: Int,
        photos: List<PiPhoto> = emptyList(),
    ) {
        _state.value = PiPhotosState(reachable, photoCount, photos)
    }
}
