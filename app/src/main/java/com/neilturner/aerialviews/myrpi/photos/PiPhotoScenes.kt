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

    /** Every subject the app knows, in the order the Advanced filters page lists them (by chip). */
    val SUBJECTS: List<String> = subjectToScenes.keys.toList()

    private val subjectLabels =
        mapOf(
            "earth_from_space" to "Earth from space",
        )

    /** The subject's readable name: "Mountains", "Earth from space". */
    fun subjectLabel(subject: String): String {
        val k = key(subject)
        return subjectLabels[k] ?: k.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    /** The chip's name as the panel and the info line say it ("Nature"). */
    fun chipLabel(scene: String): String = scene.trim().lowercase().replaceFirstChar { it.uppercase() }

    /** Known subjects that fall under [scene] (a chip name), in list order. */
    fun subjectsOf(scene: String): List<String> = SUBJECTS.filter { scene in subjectToScenes.getValue(it) }

    /** Subject names as stored in `pi_photos_subjects_off`: lowercase with underscores. */
    fun normalSubject(subject: String): String = key(subject)

    /**
     * The photo's scene for the info line: "<Chip> · <Subject>", or just "<Chip>" when the subject
     * is named like the chip ("City", "Aerial"). The chip is the first, in panel order, of the
     * [enabledScenes] that one of the photo's subjects not in [subjectsOff] falls under; the subject
     * is that one. A photo with no such subject is named by its subjects regardless of the filters.
     * Empty if no subject is known.
     */
    fun sceneLabelOf(
        photo: PiPhoto,
        enabledScenes: Set<String> = ALL.toSet(),
        subjectsOff: Set<String> = emptySet(),
    ): String {
        val known = photo.subjects.map(::key).filter { it in subjectToScenes }
        val enabled = enabledScenes.map { it.trim().lowercase() }.toSet()
        val off = subjectsOff.map(::key).toSet()

        fun pick(
            usable: List<String>,
            chips: Set<String>,
        ): String? {
            for (chip in ALL) {
                if (chip !in chips) continue
                val subject = usable.firstOrNull { chip in subjectToScenes.getValue(it) } ?: continue
                return sceneText(chipLabel(chip), subjectLabel(subject))
            }
            return null
        }
        return pick(known.filter { it !in off }, enabled) ?: pick(known, ALL.toSet()) ?: ""
    }

    /** "Nature · Mountains"; the tag is left out when it is the chip's own name or empty. */
    fun sceneText(
        chip: String,
        tag: String,
    ): String =
        when {
            tag.isEmpty() -> chip
            chip.isEmpty() -> tag
            chip.equals(tag, ignoreCase = true) -> chip
            else -> "$chip \u00b7 $tag"
        }

    private fun key(subject: String) =
        subject
            .trim()
            .lowercase()
            .replace(' ', '_')
            .replace('-', '_')

    fun scenesFor(subject: String): Set<String> = subjectToScenes[key(subject)] ?: emptySet()

    /**
     * Plays if any subject that is not in [subjectsOff] maps to an enabled scene. "other" always plays, because the filters were
     * already chosen on the Pi. A photo with no subject the app knows also plays, so a new subject on
     * the Pi can't silently hide photos.
     */
    fun matches(
        photo: PiPhoto,
        enabledScenes: Set<String>,
        subjectsOff: Set<String> = emptySet(),
    ): Boolean {
        val subjects = photo.subjects.map(::key)
        if ("other" in subjects) return true
        val known = subjects.filter { it in subjectToScenes }
        if (known.isEmpty()) return true
        val enabled = enabledScenes.map { it.trim().lowercase() }.toSet()
        val off = subjectsOff.map(::key).toSet()
        return known.any { s -> s !in off && subjectToScenes.getValue(s).any { it in enabled } }
    }

    fun filter(
        photos: List<PiPhoto>,
        enabledScenes: Set<String>,
        subjectsOff: Set<String> = emptySet(),
    ): List<PiPhoto> = photos.filter { matches(it, enabledScenes, subjectsOff) }
}
