package com.neilturner.aerialviews.myrpi.photos

import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Turns the Pi's `launcher.json` into photos, keeping only addresses on the feed's own server. */
object PiPhotoParser {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

    /** Throws on broken JSON; the caller treats that as "no photos". */
    fun parse(
        body: String,
        feedUrl: String,
    ): List<PiPhoto> {
        val feed = json.decodeFromString(PiFeed.serializer(), body)
        val base = feedUrl.trim().toHttpUrlOrNull() ?: return emptyList()
        return feed.photos.filter { it.url.isNotBlank() && sameServer(base, it.url.trim()) }
    }

    internal fun sameServer(
        base: HttpUrl,
        address: String,
    ): Boolean {
        val other = address.toHttpUrlOrNull() ?: return false
        return other.scheme == base.scheme && other.host == base.host && other.port == base.port
    }
}
