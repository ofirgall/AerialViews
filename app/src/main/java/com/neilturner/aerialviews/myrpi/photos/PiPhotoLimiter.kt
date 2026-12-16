package com.neilturner.aerialviews.myrpi.photos

import kotlin.random.Random

object PiPhotoLimiter {
    /**
     * With videos in the playlist, a random half as many photos as videos (so one item in three is a
     * photo). With no videos, all photos stay.
     */
    fun <T> limit(
        photos: List<T>,
        videoCount: Int,
        random: Random = Random.Default,
    ): List<T> {
        if (videoCount <= 0) return photos
        val max = videoCount / 2
        if (photos.size <= max) return photos
        return photos.shuffled(random).take(max)
    }
}
