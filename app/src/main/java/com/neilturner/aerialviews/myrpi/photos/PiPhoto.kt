package com.neilturner.aerialviews.myrpi.photos

import kotlinx.serialization.Serializable

/** One photo in the Pi's `launcher.json`. Every field has a default so a sparse entry still parses. */
@Serializable
data class PiPhoto(
    val id: String = "",
    val url: String = "",
    val source: String = "",
    val subjects: List<String> = emptyList(),
    val title: String = "",
    val credit: String = "",
    val licence: String = "",
    val page: String = "",
) {
    /** For example `Bing · © novikat/Getty Images`, with the licence last when there is one. */
    val sourceLine: String get() = PiPhotoSourceLine.build(source, credit, licence)
}

@Serializable
data class PiFeed(
    val version: Int = 0,
    val generated: String = "",
    val photos: List<PiPhoto> = emptyList(),
)

object PiPhotoSourceLine {
    private val names =
        mapOf(
            "bing" to "Bing",
            "commons" to "Wikimedia Commons",
            "earth_view" to "Google Earth View",
            "nasa" to "NASA",
            "chromecast" to "Google Chromecast",
        )

    fun displayName(sourceKey: String): String = names[sourceKey.trim().lowercase()] ?: sourceKey.trim()

    fun build(
        sourceKey: String,
        credit: String,
        licence: String,
    ): String =
        listOf(displayName(sourceKey), credit.trim(), licence.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
}
