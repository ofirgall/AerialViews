package com.neilturner.aerialviews.myrpi.appearance

import com.neilturner.aerialviews.myrpi.mix.MixFilters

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

    /**
     * A row that does something instead of holding a value: OK runs it (Left and Right do nothing), and
     * nothing is stored. [label] is the row's name, [actionText] what its button says, [hint] the footer line.
     */
    data class Action(
        val id: String,
        val label: String,
        val actionText: String,
        val hint: String,
    )

    /** A number as it is stored: whole numbers without ".0" ("34"), halves as "34.5". */
    fun num(x: Double): String = if (x == Math.floor(x)) x.toLong().toString() else x.toString()

    /** Sizes in half-sp steps from [min] to [max], Off first. Stored as "off" or the number; labelled "34 sp". */
    private fun sizes(
        min: Int,
        max: Int,
    ): List<Choice> =
        listOf(Choice("off", "Off")) +
            (min * 2..max * 2).map { Choice(num(it / 2.0), "${num(it / 2.0)} sp") }

    /** 5 to 100 in fives, Off first (shadows); the stored value is the percentage. */
    private val shadows = listOf(Choice("off", "Off")) + (5..100 step 5).map { Choice("$it", "$it%") }
    private val fonts = listOf(Choice("google_sans", "Google Sans"), Choice("open_sans", "Open Sans"))

    // Right is always more, so the opacity grows to the right
    private val opacities = (40..100 step 5).map { Choice("$it", "$it%") }

    /** "45 s", "1 min", "1 min 5 s". */
    fun durationLabel(seconds: Int): String {
        val m = seconds / 60
        val s = seconds % 60
        return when {
            m == 0 -> "$s s"
            s == 0 -> "$m min"
            else -> "$m min $s s"
        }
    }

    /** "0 ms" to "950 ms", then "1 s", "1.05 s", "1.25 s". */
    fun millisLabel(ms: Int): String = if (ms < 1000) "$ms ms" else "${num(ms / 1000.0)} s"

    private fun millis(range: IntProgression): List<Choice> = range.map { Choice("$it", millisLabel(it)) }

    private fun seconds(range: IntProgression): List<Choice> = range.map { Choice("$it", durationLabel(it)) }

    /** The sizes before the Appearance page (Medium), which the defaults keep. */
    const val TITLE_DEFAULT_SP = 34f
    const val DESCRIPTION_DEFAULT_SP = 18f
    const val SOURCE_DEFAULT_SP = 13f
    const val SCENE_DEFAULT_SP = 13f

    /** Upstream's clock_size default. */
    const val CLOCK_DEFAULT_SP = 18f

    /** The music line's size: the title at this, the artist a little smaller. */
    const val MUSIC_DEFAULT_SP = 16f

    // Info lines
    val TITLE_SIZE = Stepped("description_title_size", "Title", sizes(16, 60), num(TITLE_DEFAULT_SP.toDouble()), Control.SLIDER)
    val TEXT_SIZE = Stepped("description_text_size", "Description", sizes(10, 32), num(DESCRIPTION_DEFAULT_SP.toDouble()), Control.SLIDER)
    val SOURCE_SIZE = Stepped("description_source_size", "Source", sizes(8, 24), num(SOURCE_DEFAULT_SP.toDouble()), Control.SLIDER)
    val SCENE_SIZE = Stepped("description_scene_size", "Scene", sizes(8, 24), num(SCENE_DEFAULT_SP.toDouble()), Control.SLIDER)
    val INFO_SHADOW = Stepped("description_shadow", "Shadow", shadows, "50", Control.SLIDER)
    val INFO_FONT = Stepped("description_font", "Font", fonts, "google_sans", Control.CHOICE)
    val INFO_OPACITY = Stepped("description_opacity", "Opacity", opacities, "100", Control.SLIDER)

    // Clock (ours; upstream's slot clock stays off)
    val CLOCK_SIZE = Stepped("clock_overlay_size", "Clock", sizes(10, 48), num(CLOCK_DEFAULT_SP.toDouble()), Control.SLIDER)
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
    val CLOCK_SHADOW = Stepped("clock_overlay_shadow", "Shadow", shadows, "50", Control.SLIDER)
    val CLOCK_FONT = Stepped("clock_overlay_font", "Font", fonts, "google_sans", Control.CHOICE)
    val CLOCK_OPACITY = Stepped("clock_overlay_opacity", "Opacity", opacities, "100", Control.SLIDER)

    // Music (ours): what a Sonos speaker on the network is playing; font and shadow follow the info's
    val MUSIC_SHOW = Toggle("music_show", "Show music", true)
    val MUSIC_CORNER =
        Stepped(
            "music_corner",
            "Corner",
            // No bottom left: that is the info's
            listOf(Choice("top_left", "Top left"), Choice("top_right", "Top right"), Choice("bottom_right", "Bottom right")),
            "top_left",
            Control.CHOICE,
        )
    val MUSIC_SIZE = Stepped("music_size", "Size", sizes(10, 32), num(MUSIC_DEFAULT_SP.toDouble()), Control.SLIDER)
    val MUSIC_ART = Toggle("music_art", "Album art", true)
    val MUSIC_OPACITY = Stepped("music_opacity", "Opacity", opacities, "100", Control.SLIDER)

    // Bottom fade (ours; upstream's bottom gradient stays off)
    val FADE_STRENGTH =
        Stepped(
            "bottom_fade_strength",
            "Fade",
            (0..100 step 5).map { Choice("$it", if (it == 0) "Off" else "$it%") },
            "60",
            Control.SLIDER,
        )
    val FADE_HEIGHT =
        Stepped("bottom_fade_height", "Height", (10..70 step 5).map { Choice("$it", "$it%") }, "40", Control.SLIDER)

    // Timing: upstream's own keys, stored as strings of seconds
    val PHOTO_TIME = Stepped("slideshow_speed", "Photo time", seconds(5..300 step 5), "30", Control.SLIDER)

    /** "0" is upstream's "no limit", and comes last so stepping right ends there. */
    val VIDEO_LIMIT =
        Stepped(
            "playback_max_video_length",
            "Longest video",
            seconds(10..600 step 10) + Choice("0", "No limit"),
            "0",
            Control.SLIDER,
        )
    val LOOP_VIDEO = Toggle("loop_until_skipped", "Loop video", false)

    // Transition: what happens at each change of item. The two fade keys are upstream's own (strings of ms)
    val TRANSITION_STYLE =
        Stepped(
            "transition_style",
            "Style",
            listOf(Choice("dip", "Dip to black"), Choice("crossfade", "Crossfade (experimental)")),
            "dip",
            Control.CHOICE,
        )
    val FADE_OUT = Stepped("media_fade_out_duration", "Fade out", millis(0..2000 step 50), "300", Control.SLIDER)
    val FADE_IN = Stepped("media_fade_in_duration", "Fade in", millis(0..2000 step 50), "200", Control.SLIDER)
    val BLACK_PAUSE = Stepped("transition_black_ms", "Black pause", millis(0..1000 step 50), "0", Control.SLIDER)

    /** Linear is today's look: the dip's default curve (accelerate-decelerate) is closest to it of these four. */
    val TRANSITION_CURVE =
        Stepped(
            "transition_curve",
            "Curve",
            listOf(
                // Short, so four fit side by side on the page; the hint row says what each does
                Choice("linear", "Linear"),
                Choice("ease_in_out", "In-out"),
                Choice("ease_out", "Out"),
                Choice("emphasized", "Strong"),
            ),
            "linear",
            Control.CHOICE,
        )

    /** The last row of the Transition page: shows the next item, to try the settings live. */
    val TRY_IT = Action("try_it", "Try it", "Next item", "OK shows the next item with these settings")

    /** Every row of the Music page. */
    val musicRows: List<Any> get() = listOf(MUSIC_SHOW, MUSIC_CORNER, MUSIC_SIZE, MUSIC_ART, MUSIC_OPACITY)

    /** One page of the Settings panel: at most [MAX_ROWS] rows, so a page never has to scroll (but Advanced filters). [settings] are [Stepped], [Toggle] or [Action]. */
    data class Category(
        val id: String,
        val title: String,
        val settings: List<Any>,
        /** The one page allowed to scroll (Advanced filters); its rows are [MixFilters.Row]. */
        val scrolls: Boolean = false,
    ) {
        init {
            require(scrolls || settings.size <= MAX_ROWS) { "$id has ${settings.size} rows, more than $MAX_ROWS fit" }
        }
    }

    const val MAX_ROWS = 7

    /** The categories, in the order the list shows them. */
    val categories: List<Category> =
        listOf(
            Category("info", "Info", listOf(TITLE_SIZE, TEXT_SIZE, SOURCE_SIZE, SCENE_SIZE, INFO_SHADOW, INFO_FONT, INFO_OPACITY)),
            Category("clock", "Clock", listOf(CLOCK_SIZE, CLOCK_CORNER, CLOCK_FORMAT, CLOCK_SHADOW, CLOCK_FONT, CLOCK_OPACITY)),
            Category("music", "Music", musicRows),
            Category("fade", "Bottom fade", listOf(FADE_STRENGTH, FADE_HEIGHT)),
            Category("timing", "Timing", listOf(PHOTO_TIME, VIDEO_LIMIT, LOOP_VIDEO)),
            Category("transition", "Transition", listOf(TRANSITION_STYLE, FADE_OUT, FADE_IN, BLACK_PAUSE, TRANSITION_CURVE, TRY_IT)),
        )

    /**
     * The Advanced filters page: not in [categories], it opens from the Sources sheet. Drawn as a scrolling list under the
     * chips' names; its rows are switches on single tags and subjects.
     */
    val filtersPage: Category = Category("filters", "Advanced filters", MixFilters.rows, scrolls = true)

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

        fun size(s: Stepped) = label(s).removeSuffix(" sp")
        return when (category.id) {
            "info" -> {
                "Title ${size(TITLE_SIZE)} \u00b7 Description ${size(TEXT_SIZE)}"
            }

            "clock" -> {
                if (stepped(CLOCK_SIZE) == "off") {
                    "Off"
                } else {
                    "${label(CLOCK_SIZE)} \u00b7 ${label(CLOCK_CORNER)} \u00b7 ${label(CLOCK_FORMAT)}"
                }
            }

            "music" -> {
                if (!toggled(MUSIC_SHOW) ||
                    stepped(MUSIC_SIZE) == "off"
                ) {
                    "Off"
                } else {
                    "On \u00b7 ${label(MUSIC_CORNER)} \u00b7 ${label(MUSIC_SIZE)}"
                }
            }

            "fade" -> {
                if (stepped(FADE_STRENGTH) == "0") "Off" else "${label(FADE_STRENGTH)} \u00b7 ${label(FADE_HEIGHT)} high"
            }

            "timing" -> {
                "Photos ${label(PHOTO_TIME)} \u00b7 Videos ${label(VIDEO_LIMIT)}" + if (toggled(LOOP_VIDEO)) " \u00b7 Loop" else ""
            }

            "transition" -> {
                val curve = label(TRANSITION_CURVE)
                if (stepped(TRANSITION_STYLE) == "crossfade") {
                    "Crossfade \u00b7 ${label(FADE_IN)} \u00b7 $curve"
                } else {
                    val out = label(FADE_OUT)
                    val into = label(FADE_IN)
                    val times = if (out.endsWith(" ms") && into.endsWith(" ms")) "${out.removeSuffix(" ms")} / $into" else "$out / $into"
                    val black = if (stepped(BLACK_PAUSE) == "0") "" else " \u00b7 ${label(BLACK_PAUSE)} black"
                    "Dip \u00b7 $times$black \u00b7 $curve"
                }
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
