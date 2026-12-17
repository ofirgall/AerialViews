package com.neilturner.aerialviews.myrpi.photos

import kotlin.random.Random

object PiPhotoLimiter {
    /**
     * With videos in the playlist, half as many photos as videos (so one item in three is a photo),
     * picked evenly across the sources in [photos]: one from each in turn, so a source with few
     * photos is not drowned by one with many, and a source that runs out leaves its share to the
     * others. With no videos, all photos stay.
     */
    fun <T> limit(
        photos: List<T>,
        videoCount: Int,
        random: Random = Random.Default,
        sourceOf: (T) -> String = { "" },
    ): List<T> {
        if (videoCount <= 0) return photos
        val max = videoCount / 2
        if (photos.size <= max) return photos
        val queues =
            photos
                .groupBy(sourceOf)
                .values
                .map { ArrayDeque(it.shuffled(random)) }
                .shuffled(random)
        val picked = ArrayList<T>(max)
        while (picked.size < max) {
            var tookAny = false
            for (queue in queues) {
                if (picked.size >= max) break
                queue.removeFirstOrNull()?.let {
                    picked += it
                    tookAny = true
                }
            }
            if (!tookAny) break
        }
        return picked.shuffled(random)
    }
}
