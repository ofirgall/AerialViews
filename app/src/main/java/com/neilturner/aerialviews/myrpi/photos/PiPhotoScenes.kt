package com.neilturner.aerialviews.myrpi.photos

import com.neilturner.aerialviews.models.enums.SceneType

/** The panel's scenes, and how the Pi's photo subjects fall under them (design.md, "Scenes across sources"). */
object PiPhotoScenes {
    val ALL = listOf("nature", "sea", "beach", "city", "space", "aerial", "abstract")

    private val subjectToScenes =
        mapOf(
            "mountains" to setOf("nature"),
            "lakes" to setOf("nature"),
            "waterfalls" to setOf("nature"),
            "forest" to setOf("nature"),
            "desert" to setOf("nature"),
            "countryside" to setOf("nature"),
            "snow" to setOf("nature"),
            "sky" to setOf("nature"),
            "animals" to setOf("nature"),
            "coast" to setOf("sea", "beach"),
            "city" to setOf("city"),
            "landmarks" to setOf("city"),
            "space" to setOf("space"),
            "earth_from_space" to setOf("space"),
            "aerial" to setOf("aerial"),
        )

    /** The photo's scene for the info line: the first of [ALL] its subjects fall under that the app names; UNKNOWN if none. */
    fun sceneTypeOf(photo: PiPhoto): SceneType {
        val scenes = photo.subjects.flatMap(::scenesFor).toSet()
        return ALL
            .filter { it in scenes }
            .map { SceneType.fromString(it) }
            .firstOrNull { it != SceneType.UNKNOWN } ?: SceneType.UNKNOWN
    }

    /** The photo's scene as the panel names it (including Aerial, which SceneType lacks); empty if none. */
    fun sceneLabelOf(photo: PiPhoto): String {
        val scenes = photo.subjects.flatMap(::scenesFor).toSet()
        return ALL.firstOrNull { it in scenes }?.replaceFirstChar { it.uppercase() } ?: ""
    }

    private fun key(subject: String) =
        subject
            .trim()
            .lowercase()
            .replace(' ', '_')
            .replace('-', '_')

    fun scenesFor(subject: String): Set<String> = subjectToScenes[key(subject)] ?: emptySet()

    /**
     * Plays if any subject maps to an enabled scene. "other" always plays, because the filters were
     * already chosen on the Pi. A photo with no subject the app knows also plays, so a new subject on
     * the Pi can't silently hide photos.
     */
    fun matches(
        photo: PiPhoto,
        enabledScenes: Set<String>,
    ): Boolean {
        val subjects = photo.subjects.map(::key)
        if ("other" in subjects) return true
        val known = subjects.filter { it in subjectToScenes }
        if (known.isEmpty()) return true
        val enabled = enabledScenes.map { it.trim().lowercase() }.toSet()
        return known.any { s -> subjectToScenes.getValue(s).any { it in enabled } }
    }

    fun filter(
        photos: List<PiPhoto>,
        enabledScenes: Set<String>,
    ): List<PiPhoto> = photos.filter { matches(it, enabledScenes) }
}
