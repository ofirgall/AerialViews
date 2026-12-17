package com.neilturner.aerialviews.myrpi.photos

/** The feed's `source` ids: their names for the panel and the source line, and the on/off filter. */
object PiPhotoSources {
    const val OTHER = "other"

    /** What a stored or ADB-written id must look like. */
    val ID_PATTERN = Regex("[a-z0-9_]{1,32}")

    private val names =
        mapOf(
            "bing" to "Bing",
            "chromecast" to "Google Chromecast",
            "commons" to "Wikimedia Commons",
            "earth_view" to "Google Earth View",
            "nasa" to "NASA",
        )

    /** Shorter names for the panel's cards, so five fit on one row. The source line keeps the full names. */
    private val cardNames =
        mapOf(
            "chromecast" to "Chromecast",
            "commons" to "Commons",
            "earth_view" to "Earth View",
        )

    fun cardName(source: String): String = cardNames[source.trim().lowercase()] ?: displayName(source)

    /** Lowercase, trimmed; a photo with no source is "other". */
    fun idOf(source: String): String = source.trim().lowercase().ifEmpty { OTHER }

    fun idOf(photo: PiPhoto): String = idOf(photo.source)

    /** Known id: its name. Unknown id: the id with the first letter capitalised and underscores as spaces. */
    fun displayName(source: String): String {
        val id = source.trim().lowercase()
        names[id]?.let { return it }
        return id.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    /** The ids in the feed, sorted by their card name. */
    fun idsIn(photos: List<PiPhoto>): List<String> =
        photos
            .map(::idOf)
            .distinct()
            .sortedWith(compareBy<String> { cardName(it).lowercase() }.thenBy { it })

    fun isOn(
        photo: PiPhoto,
        off: Set<String>,
    ): Boolean = idOf(photo) !in off.map(::idOf)

    /** Photos from sources that are on. An id the TV hasn't seen is not in [off], so it is on. */
    fun filter(
        photos: List<PiPhoto>,
        off: Set<String>,
    ): List<PiPhoto> {
        val offIds = off.map(::idOf).toSet()
        return photos.filter { idOf(it) !in offIds }
    }
}
