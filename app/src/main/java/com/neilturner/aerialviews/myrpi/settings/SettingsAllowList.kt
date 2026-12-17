package com.neilturner.aerialviews.myrpi.settings

import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.photos.PiPhotoScenes
import com.neilturner.aerialviews.myrpi.photos.PiPhotoSources

/** How a setting is stored, which decides its prefix in the file (`bool_`, `string_`, `stringset_`). */
enum class Kind(
    val prefix: String,
) {
    BOOL("bool_"),
    STRING("string_"),
    STRING_SET("stringset_"),
}

/** One setting the ADB provider may read and change. [key] is the SharedPreferences key. */
class Setting(
    val key: String,
    val kind: Kind,
    /** Returns a message if [value] is not acceptable, otherwise null. Booleans are checked on their own. */
    val check: (String) -> String? = { null },
    /** For sets: the values an element may have. */
    val elements: Set<String> = emptySet(),
    /** For sets with free-form elements: what each must match (used instead of [elements]). */
    val elementPattern: Regex? = null,
) {
    val fileKey get() = kind.prefix + key
}

/**
 * The only settings the provider touches. Nothing outside this list is ever read or written,
 * so another source's address, password or token cannot leave through it.
 * Keys and value formats are those of upstream's settings export (PreferenceHelper).
 */
object SettingsAllowList {
    private val allQualities = setOf("VIDEO_1080_H264", "VIDEO_1080_SDR", "VIDEO_1080_HDR", "VIDEO_4K_SDR", "VIDEO_4K_HDR")
    private val comm1Qualities = setOf("VIDEO_1080_H264", "VIDEO_1080_SDR", "VIDEO_4K_SDR")
    private val amazonQualities = setOf("VIDEO_1080_SDR", "VIDEO_4K_SDR")

    private val classicScenes = setOf("NATURE", "COUNTRYSIDE", "BEACH", "CITY", "SEA", "SPACE")
    private val amazonScenes = setOf("NATURE", "BEACH", "CITY", "SEA", "SPACE", "PATTERNS", "FIRE")
    private val comm2Scenes = setOf("NATURE", "WATERFALL", "BEACH", "SEA")

    /** Where the clock (or anything else) is shown: the values of upstream's OverlayType. */
    private val overlayTypes =
        setOf(
            "EMPTY",
            "CLOCK",
            "METADATA1",
            "METADATA2",
            "METADATA3",
            "METADATA4",
            "WEATHER1",
            "WEATHER2",
            "MUSIC1",
            "MUSIC2",
            "DATE",
            "MESSAGE1",
            "MESSAGE2",
            "MESSAGE3",
            "MESSAGE4",
            "COUNTDOWN",
        )

    private val slots =
        listOf(
            "slot_top_left1",
            "slot_top_left2",
            "slot_top_right1",
            "slot_top_right2",
            "slot_bottom_left1",
            "slot_bottom_left2",
            "slot_bottom_right1",
            "slot_bottom_right2",
        )

    private fun oneOf(allowed: Set<String>): (String) -> String? =
        { value -> if (value in allowed) null else "'$value' is not one of ${allowed.sorted().joinToString(", ")}" }

    private fun count(value: String): String? {
        val number = value.toIntOrNull()
        return if (number != null && number >= -1) null else "'$value' is not a number (-1 means no limit)"
    }

    private fun millis(value: String): String? {
        val number = value.toIntOrNull()
        return if (number != null && number in 0..5000) null else "'$value' is not a time from 0 to 5000 ms"
    }

    private fun url(value: String): String? = if (value.isEmpty() || isHttpUrl(value)) null else "'$value' is not a http(s) address"

    private fun video(
        name: String,
        qualities: Set<String>,
        scenes: Set<String>,
        hasCount: Boolean,
    ): List<Setting> =
        listOfNotNull(
            Setting("${name}_videos_enabled", Kind.BOOL),
            Setting("${name}_videos_quality", Kind.STRING, oneOf(qualities)),
            Setting("${name}_videos_scene_type", Kind.STRING_SET, elements = scenes),
            if (hasCount) Setting("${name}_videos_count", Kind.STRING, ::count) else null,
        )

    /**
     * The Appearance page's keys, each with the values its page offers. Upstream's own clock_format
     * also accepts DEFAULT (the TV's setting), which the page doesn't offer but a file may hold.
     */
    private fun appearance(): List<Setting> =
        AppearanceSettings.stepped.map { s ->
            val allowed = if (s == AppearanceSettings.CLOCK_FORMAT) s.values + "DEFAULT" else s.values
            Setting(s.key, Kind.STRING, oneOf(allowed))
        } + AppearanceSettings.toggles.map { Setting(it.key, Kind.BOOL) }

    val settings: List<Setting> =
        video("apple", allQualities, classicScenes, hasCount = true) +
            video("amazon", amazonQualities, amazonScenes, hasCount = true) +
            video("comm1", comm1Qualities, classicScenes, hasCount = true) +
            video("comm2", comm1Qualities, comm2Scenes, hasCount = true) +
            listOf(
                Setting("pi_photos_enabled", Kind.BOOL),
                Setting("pi_photos_url", Kind.STRING, ::url),
                // Feed source ids switched off; the Pi can add sources, so the ids are free-form
                Setting("pi_photos_sources_off", Kind.STRING_SET, elementPattern = PiPhotoSources.ID_PATTERN),
                Setting("pi_photos_scene_type", Kind.STRING_SET, elements = PiPhotoScenes.ALL.toSet()),
                // The panel's own scenes, lowercase; each source's own scene setting follows from it
                Setting("panel_scenes", Kind.STRING_SET, elements = PiPhotoScenes.ALL.toSet()),
                // Upstream moves the overlays between corners now and then; the clock stays top right
                Setting("alt_text_position", Kind.BOOL),
                // Upstream's bottom gradient stays off: our own fade, set on the Appearance page, replaces it
                Setting("gradient_bottom_show", Kind.BOOL),
                // Upstream's dip to black between items, in milliseconds
                Setting("media_fade_out_duration", Kind.STRING, ::millis),
                Setting("media_fade_in_duration", Kind.STRING, ::millis),
                // Up and Down end the system screensaver (the panel opens with Back); nothing else allowed
                Setting("button_up_press", Kind.STRING, oneOf(setOf("EXIT", "IGNORE"))),
                Setting("button_down_press", Kind.STRING, oneOf(setOf("EXIT", "IGNORE"))),
            ) +
            appearance() +
            slots.map { Setting(it, Kind.STRING, oneOf(overlayTypes)) }

    /** By the key as written in the file, for example `bool_amazon_videos_enabled`. */
    val byFileKey: Map<String, Setting> = settings.associateBy { it.fileKey }

    /** By the preference key, for example `amazon_videos_enabled`. */
    val byKey: Map<String, Setting> = settings.associateBy { it.key }

    fun isHttpUrl(value: String): Boolean =
        try {
            val uri = java.net.URI(value)
            uri.scheme?.lowercase() in setOf("http", "https") && !uri.host.isNullOrEmpty()
        } catch (_: java.net.URISyntaxException) {
            false
        }
}
