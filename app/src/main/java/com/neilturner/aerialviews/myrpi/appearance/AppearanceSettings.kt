package com.neilturner.aerialviews.myrpi.appearance

/**
 * The Appearance page's settings: each is a preference key with a fixed list of choices, so the
 * remote can step through them, the ADB allow-list can check them, and the file in git can hold them.
 * Keys are SharedPreferences keys in `${packageName}_preferences`; a few are upstream's own.
 */
object AppearanceSettings {
    /** One choice: [value] is what's stored, [label] what the page shows. */
    data class Choice(
        val value: String,
        val label: String,
    )

    /** A setting stepped with Left and Right. [default] is one of [choices]' values. */
    data class Stepped(
        val key: String,
        val label: String,
        val choices: List<Choice>,
        val default: String,
    ) {
        init {
            require(choices.any { it.value == default }) { "$key: default $default isn't a choice" }
        }

        val values: Set<String> get() = choices.map { it.value }.toSet()

        /** The choice [delta] steps from [current], stopping at the ends. An unknown value starts at the default. */
        fun step(
            current: String?,
            delta: Int,
        ): String {
            val i = choices.indexOfFirst { it.value == current }.takeIf { it >= 0 } ?: choices.indexOfFirst { it.value == default }
            return choices[(i + delta).coerceIn(0, choices.size - 1)].value
        }

        fun label(current: String?): String = (choices.firstOrNull { it.value == current } ?: choices.first { it.value == default }).label
    }

    /** A yes/no setting, flipped with OK. */
    data class Toggle(
        val key: String,
        val label: String,
        val default: Boolean,
    )

    private val sizes = listOf(Choice("off", "Off"), Choice("s", "Small"), Choice("m", "Medium"), Choice("l", "Large"))
    private val shadows = listOf(Choice("off", "Off"), Choice("soft", "Soft"), Choice("strong", "Strong"))
    private val fonts = listOf(Choice("google_sans", "Google Sans"), Choice("open_sans", "Open Sans"))
    private val opacities = listOf("100", "85", "70", "55", "40").map { Choice(it, "$it%") }

    // Info lines
    val TITLE_SIZE = Stepped("description_title_size", "Title", sizes, "m")
    val TEXT_SIZE = Stepped("description_text_size", "Description", sizes, "m")
    val SOURCE_SIZE = Stepped("description_source_size", "Source", sizes, "m")
    val SCENE_SIZE = Stepped("description_scene_size", "Scene", sizes, "m")
    val INFO_SHADOW = Stepped("description_shadow", "Shadow", shadows, "soft")
    val INFO_FONT = Stepped("description_font", "Font", fonts, "google_sans")
    val INFO_OPACITY = Stepped("description_opacity", "Opacity", opacities, "100")

    // Clock (ours; upstream's slot clock stays off)
    val CLOCK_SIZE = Stepped("clock_overlay_size", "Clock", sizes, "m")
    val CLOCK_CORNER =
        Stepped(
            "clock_overlay_corner",
            "Corner",
            listOf(Choice("top_right", "Top right"), Choice("top_left", "Top left"), Choice("bottom_right", "Bottom right")),
            "top_right",
        )

    /** Upstream's own key and values (ClockType). DEFAULT follows the TV's setting and is accepted but not offered. */
    val CLOCK_FORMAT = Stepped("clock_format", "Format", listOf(Choice("HOUR_12", "12 hour"), Choice("HOUR_24", "24 hour")), "HOUR_12")
    val CLOCK_SHADOW = Stepped("clock_overlay_shadow", "Shadow", shadows, "soft")
    val CLOCK_FONT = Stepped("clock_overlay_font", "Font", fonts, "google_sans")
    val CLOCK_OPACITY = Stepped("clock_overlay_opacity", "Opacity", opacities, "100")

    // Bottom fade (ours; upstream's bottom gradient stays off)
    val FADE_STRENGTH =
        Stepped(
            "bottom_fade_strength",
            "Fade",
            listOf(Choice("off", "Off"), Choice("light", "Light"), Choice("medium", "Medium"), Choice("strong", "Strong")),
            "medium",
        )
    val FADE_HEIGHT =
        Stepped("bottom_fade_height", "Height", listOf(Choice("low", "Low"), Choice("medium", "Medium"), Choice("high", "High")), "medium")

    // Timing: upstream's own keys, stored as strings of seconds
    val PHOTO_TIME =
        Stepped(
            "slideshow_speed",
            "Photo time",
            listOf(
                Choice("10", "10 s"),
                Choice("15", "15 s"),
                Choice("20", "20 s"),
                Choice("30", "30 s"),
                Choice("45", "45 s"),
                Choice("60", "1 min"),
                Choice("120", "2 min"),
                Choice("180", "3 min"),
                Choice("300", "5 min"),
            ),
            "30",
        )

    /** "0" is upstream's "no limit", and comes last so stepping right ends there. */
    val VIDEO_LIMIT =
        Stepped(
            "playback_max_video_length",
            "Longest video",
            listOf(
                Choice("30", "30 s"),
                Choice("60", "1 min"),
                Choice("120", "2 min"),
                Choice("180", "3 min"),
                Choice("300", "5 min"),
                Choice("600", "10 min"),
                Choice("0", "No limit"),
            ),
            "0",
        )
    val LOOP_VIDEO = Toggle("loop_until_skipped", "Loop video", false)

    /** The page's groups, in order. */
    val groups: List<Pair<String, List<Any>>> =
        listOf(
            "Info" to listOf(TITLE_SIZE, TEXT_SIZE, SOURCE_SIZE, SCENE_SIZE, INFO_SHADOW, INFO_FONT, INFO_OPACITY),
            "Clock" to listOf(CLOCK_SIZE, CLOCK_CORNER, CLOCK_FORMAT, CLOCK_SHADOW, CLOCK_FONT, CLOCK_OPACITY),
            "Bottom fade" to listOf(FADE_STRENGTH, FADE_HEIGHT),
            "Timing" to listOf(PHOTO_TIME, VIDEO_LIMIT, LOOP_VIDEO),
        )

    val stepped: List<Stepped> get() = groups.flatMap { it.second }.filterIsInstance<Stepped>()
    val toggles: List<Toggle> get() = groups.flatMap { it.second }.filterIsInstance<Toggle>()
}

/** Reads and writes the settings by key, so the page and the drawing can be tested without Android. */
interface AppearanceStore {
    fun get(setting: AppearanceSettings.Stepped): String

    fun set(
        setting: AppearanceSettings.Stepped,
        value: String,
    )

    fun get(setting: AppearanceSettings.Toggle): Boolean

    fun set(
        setting: AppearanceSettings.Toggle,
        value: Boolean,
    )
}

/** Size steps: Medium is the size before the Appearance page; Small and Large scale it. */
enum class SizeStep(
    val factor: Float,
) {
    OFF(0f),
    S(0.8f),
    M(1f),
    L(1.25f),
    ;

    companion object {
        fun of(value: String): SizeStep =
            when (value) {
                "off" -> OFF
                "s" -> S
                "l" -> L
                else -> M
            }
    }
}
