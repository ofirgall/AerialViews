package com.neilturner.aerialviews.myrpi.appearance

/**
 * The Settings panel's settings: each is a preference key with a fixed list of choices, so the
 * remote can step through them, the ADB allow-list can check them, and the file in git can hold them.
 * Keys are SharedPreferences keys in `${packageName}_preferences`; a few are upstream's own.
 */
object AppearanceSettings {
    /** One choice: [value] is what's stored, [label] what the page shows. */
    data class Choice(
        val value: String,
        val label: String,
    )

    /**
     * How a stepped setting is drawn and driven. A SLIDER has an order (more to the right), so Left
     * and Right move it at once. A CHOICE has no order (a font, 12 or 24 hour, a corner): Left and
     * Right step without wrapping, and OK moves to the next option, wrapping round.
     */
    enum class Control { SLIDER, CHOICE }

    /** A setting stepped with Left and Right. [default] is one of [choices]' values. */
    data class Stepped(
        val key: String,
        val label: String,
        val choices: List<Choice>,
        val default: String,
        val control: Control,
    ) {
        init {
            require(choices.any { it.value == default }) { "$key: default $default isn't a choice" }
        }

        val values: Set<String> get() = choices.map { it.value }.toSet()

        /** The position of [current] among [choices]; an unknown or missing value counts as the default. */
        fun index(current: String?): Int =
            choices.indexOfFirst { it.value == current }.takeIf { it >= 0 } ?: choices.indexOfFirst { it.value == default }

        /** The choice [delta] steps from [current], stopping at the ends. An unknown value starts at the default. */
        fun step(
            current: String?,
            delta: Int,
        ): String = choices[(index(current) + delta).coerceIn(0, choices.size - 1)].value

        /** The next choice after [current], going back to the first after the last (OK on a choice row). */
        fun cycle(current: String?): String = choices[(index(current) + 1) % choices.size].value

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

    // Right is always more, so the opacity grows to the right
    private val opacities = listOf("40", "55", "70", "85", "100").map { Choice(it, "$it%") }

    // Info lines
    val TITLE_SIZE = Stepped("description_title_size", "Title", sizes, "m", Control.SLIDER)
    val TEXT_SIZE = Stepped("description_text_size", "Description", sizes, "m", Control.SLIDER)
    val SOURCE_SIZE = Stepped("description_source_size", "Source", sizes, "m", Control.SLIDER)
    val SCENE_SIZE = Stepped("description_scene_size", "Scene", sizes, "m", Control.SLIDER)
    val INFO_SHADOW = Stepped("description_shadow", "Shadow", shadows, "soft", Control.SLIDER)
    val INFO_FONT = Stepped("description_font", "Font", fonts, "google_sans", Control.CHOICE)
    val INFO_OPACITY = Stepped("description_opacity", "Opacity", opacities, "100", Control.SLIDER)

    // Clock (ours; upstream's slot clock stays off)
    val CLOCK_SIZE = Stepped("clock_overlay_size", "Clock", sizes, "m", Control.SLIDER)
    val CLOCK_CORNER =
        Stepped(
            "clock_overlay_corner",
            "Corner",
            listOf(Choice("top_left", "Top left"), Choice("top_right", "Top right"), Choice("bottom_right", "Bottom right")),
            "top_right",
            Control.CHOICE,
        )

    /** Upstream's own key and values (ClockType). DEFAULT follows the TV's setting and is accepted but not offered. */
    val CLOCK_FORMAT =
        Stepped("clock_format", "Format", listOf(Choice("HOUR_12", "12 hour"), Choice("HOUR_24", "24 hour")), "HOUR_12", Control.CHOICE)
    val CLOCK_SHADOW = Stepped("clock_overlay_shadow", "Shadow", shadows, "soft", Control.SLIDER)
    val CLOCK_FONT = Stepped("clock_overlay_font", "Font", fonts, "google_sans", Control.CHOICE)
    val CLOCK_OPACITY = Stepped("clock_overlay_opacity", "Opacity", opacities, "100", Control.SLIDER)

    // Bottom fade (ours; upstream's bottom gradient stays off)
    val FADE_STRENGTH =
        Stepped(
            "bottom_fade_strength",
            "Fade",
            listOf(Choice("off", "Off"), Choice("light", "Light"), Choice("medium", "Medium"), Choice("strong", "Strong")),
            "medium",
            Control.SLIDER,
        )
    val FADE_HEIGHT =
        Stepped(
            "bottom_fade_height",
            "Height",
            listOf(Choice("low", "Low"), Choice("medium", "Medium"), Choice("high", "High")),
            "medium",
            Control.SLIDER,
        )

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
            Control.SLIDER,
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
            Control.SLIDER,
        )
    val LOOP_VIDEO = Toggle("loop_until_skipped", "Loop video", false)

    /** One page of the Settings panel: at most [MAX_ROWS] rows, so a page never has to scroll. [settings] are [Stepped] or [Toggle]. */
    data class Category(
        val id: String,
        val title: String,
        val settings: List<Any>,
    ) {
        init {
            require(settings.size <= MAX_ROWS) { "$id has ${settings.size} rows, more than $MAX_ROWS fit" }
        }
    }

    const val MAX_ROWS = 7

    /** The categories, in the order the list shows them. */
    val categories: List<Category> =
        listOf(
            Category("info", "Info", listOf(TITLE_SIZE, TEXT_SIZE, SOURCE_SIZE, SCENE_SIZE, INFO_SHADOW, INFO_FONT, INFO_OPACITY)),
            Category("clock", "Clock", listOf(CLOCK_SIZE, CLOCK_CORNER, CLOCK_FORMAT, CLOCK_SHADOW, CLOCK_FONT, CLOCK_OPACITY)),
            Category("fade", "Bottom fade", listOf(FADE_STRENGTH, FADE_HEIGHT)),
            Category("timing", "Timing", listOf(PHOTO_TIME, VIDEO_LIMIT, LOOP_VIDEO)),
        )

    val stepped: List<Stepped> get() = categories.flatMap { it.settings }.filterIsInstance<Stepped>()
    val toggles: List<Toggle> get() = categories.flatMap { it.settings }.filterIsInstance<Toggle>()

    /**
     * The one line under a category's name in the list, from the current values: [stepped] gives a
     * setting's stored value and [toggled] a switch. Pure, so it is tested without a screen.
     * An item's size that is Off, or a fade that is Off, says just "Off".
     */
    fun summary(
        category: Category,
        stepped: (Stepped) -> String,
        toggled: (Toggle) -> Boolean,
    ): String {
        fun label(s: Stepped) = s.label(stepped(s))
        return when (category.id) {
            "info" -> {
                "Title ${label(TITLE_SIZE)} \u00b7 Description ${label(TEXT_SIZE)}"
            }

            "clock" -> {
                if (stepped(CLOCK_SIZE) ==
                    "off"
                ) {
                    "Off"
                } else {
                    "${label(CLOCK_SIZE)} \u00b7 ${label(CLOCK_CORNER)} \u00b7 ${label(CLOCK_FORMAT)}"
                }
            }

            "fade" -> {
                if (stepped(FADE_STRENGTH) == "off") "Off" else "${label(FADE_STRENGTH)} \u00b7 ${label(FADE_HEIGHT)} height"
            }

            "timing" -> {
                "Photos ${label(PHOTO_TIME)} \u00b7 Videos ${label(VIDEO_LIMIT)}" + if (toggled(LOOP_VIDEO)) " \u00b7 Loop" else ""
            }

            else -> {
                ""
            }
        }
    }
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
