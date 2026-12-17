package com.neilturner.aerialviews.myrpi.description

import com.neilturner.aerialviews.models.enums.SceneType
import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.appearance.AppearanceStore
import com.neilturner.aerialviews.myrpi.appearance.SizeStep

/** What the description layer draws, read from the settings in one go. Plain data, no Compose. */
data class Look(
    val title: SizeStep,
    val text: SizeStep,
    val source: SizeStep,
    val scene: SizeStep,
    val infoShadow: String,
    val infoFont: String,
    val infoOpacity: Float,
    val clock: SizeStep,
    val clockCorner: String,
    val clockFormat: String,
    val clockShadow: String,
    val clockFont: String,
    val clockOpacity: Float,
    val fadeStrength: String,
    val fadeHeight: String,
) {
    companion object {
        fun read(store: AppearanceStore): Look =
            Look(
                title = SizeStep.of(store.get(AppearanceSettings.TITLE_SIZE)),
                text = SizeStep.of(store.get(AppearanceSettings.TEXT_SIZE)),
                source = SizeStep.of(store.get(AppearanceSettings.SOURCE_SIZE)),
                scene = SizeStep.of(store.get(AppearanceSettings.SCENE_SIZE)),
                infoShadow = store.get(AppearanceSettings.INFO_SHADOW),
                infoFont = store.get(AppearanceSettings.INFO_FONT),
                infoOpacity = InfoLook.opacity(store.get(AppearanceSettings.INFO_OPACITY)),
                clock = SizeStep.of(store.get(AppearanceSettings.CLOCK_SIZE)),
                clockCorner = store.get(AppearanceSettings.CLOCK_CORNER),
                clockFormat = store.get(AppearanceSettings.CLOCK_FORMAT),
                clockShadow = store.get(AppearanceSettings.CLOCK_SHADOW),
                clockFont = store.get(AppearanceSettings.CLOCK_FONT),
                clockOpacity = InfoLook.opacity(store.get(AppearanceSettings.CLOCK_OPACITY)),
                fadeStrength = store.get(AppearanceSettings.FADE_STRENGTH),
                fadeHeight = store.get(AppearanceSettings.FADE_HEIGHT),
            )
    }
}

/** A text shadow: [alpha] of black, [radius] in pixels, dropped [dy] pixels. */
data class ShadowSpec(
    val alpha: Float,
    val radius: Float,
    val dy: Float,
)

/** The numbers behind the Appearance choices, kept apart from Compose so they can be tested. */
object InfoLook {
    const val TITLE_SP = 34f
    const val DESCRIPTION_SP = 18f
    const val SOURCE_SP = 13f
    const val SCENE_SP = 13f

    /** Upstream's clock_size default, which Medium keeps. */
    const val CLOCK_SP = 18f

    const val INFO_WIDTH_FRACTION = 0.6f
    const val START_PADDING_DP = 48f
    const val END_PADDING_DP = 48f

    /** Gap kept between the info and a clock beside it. */
    const val CLOCK_GAP_DP = 24f

    fun sp(
        base: Float,
        step: SizeStep,
    ): Float = base * step.factor

    /** Off draws no shadow; Soft is the one used before the Appearance page; Strong doubles the radius and darkens it. */
    fun shadow(choice: String): ShadowSpec? =
        when (choice) {
            "off" -> null
            "strong" -> ShadowSpec(alpha = 0.9f, radius = 16f, dy = 2f)
            else -> ShadowSpec(alpha = 0.65f, radius = 8f, dy = 2f)
        }

    /** A stored opacity ("70" is 70%) as an alpha; anything else is fully opaque. */
    fun opacity(choice: String): Float = choice.toIntOrNull()?.takeIf { it in 1..100 }?.let { it / 100f } ?: 1f

    /** One piece of the source line, drawn at [sp]. */
    data class Segment(
        val text: String,
        val sp: Float,
    )

    /** Between the source and the scene on their shared line. */
    const val SEPARATOR = " · "

    /**
     * The source and the scene share one line ("Apple · Aerial"), each at its own size; the dot
     * takes the source's size. A part that is off or empty drops out, and so does the dot.
     */
    fun sourceLine(
        source: String,
        scene: String,
        sourceSize: SizeStep,
        sceneSize: SizeStep,
    ): List<Segment> {
        val parts =
            listOf(source to sp(SOURCE_SP, sourceSize), scene to sp(SCENE_SP, sceneSize))
                .filter { (text, sp) -> text.isNotEmpty() && sp > 0f }
                .map { (text, sp) -> Segment(text, sp) }
        return if (parts.size == 2) listOf(parts[0], Segment(SEPARATOR, parts[0].sp), parts[1]) else parts
    }

    /** Share of the screen's height the bottom fade covers. */
    fun fadeHeightFraction(choice: String): Float =
        when (choice) {
            "low" -> 0.25f
            "high" -> 0.55f
            else -> 0.40f
        }

    /** How dark the fade gets at the bottom edge; 0 draws nothing. */
    fun fadeStrengthAlpha(choice: String): Float =
        when (choice) {
            "off" -> 0f
            "light" -> 0.35f
            "strong" -> 0.85f
            else -> 0.6f
        }

    /** Longer text is cut earlier at bigger sizes so it still fits its lines; smaller sizes keep the usual limit. */
    fun maxChars(
        base: Int,
        step: SizeStep,
    ): Int = if (step.factor > 1f) (base / step.factor).toInt() else base

    fun fit(
        text: String,
        base: Int,
        step: SizeStep,
    ): String = DescriptionModel.shorten(text, maxChars(base, step))

    /** Rough width of the clock's text ("10:45 PM") at [sizeSp]. */
    fun clockWidthDp(sizeSp: Float): Float = sizeSp * 5.2f

    /**
     * Width the info may take. Normally 60% of the screen; with the clock in the bottom right corner
     * it is narrowed so the two never meet. Top corners can't meet the info, which sits at the bottom.
     * While the Settings panel previews, that clock has moved left by [endInsetDp], so it is the
     * screen minus the inset that the info shares with it.
     */
    fun infoMaxWidthDp(
        screenWidthDp: Float,
        clockCorner: String,
        clock: SizeStep,
        endInsetDp: Float = 0f,
    ): Float {
        val normal = screenWidthDp * INFO_WIDTH_FRACTION
        if (clock == SizeStep.OFF || clockCorner != "bottom_right") return normal
        val clockStart = screenWidthDp - endInsetDp - END_PADDING_DP - clockWidthDp(sp(CLOCK_SP, clock))
        return minOf(normal, clockStart - CLOCK_GAP_DP - START_PADDING_DP)
    }

    const val SAMPLE_TITLE = "Title"
    const val SAMPLE_DESCRIPTION = "A short description of the place appears here, up to two lines."
    const val SAMPLE_SOURCE = "Source"
    const val SAMPLE_SCENE = "Scene"

    /** The item's [text], or [sample] when the preview shows samples and the item has none. */
    fun previewText(
        text: String,
        sample: String,
        samples: Boolean,
    ): String = if (text.isEmpty() && samples) sample else text

    /** The clock's shift to the left, in dp: only a clock in a right corner moves out of the panel's way. */
    fun clockShiftDp(
        clockCorner: String,
        endInsetDp: Float,
    ): Float = if (clockCorner == "top_left") 0f else endInsetDp.coerceAtLeast(0f)

    /** The scene's name for the info line; empty when unknown. */
    fun sceneLabel(scene: SceneType): String =
        when (scene) {
            SceneType.UNKNOWN -> ""
            SceneType.NATURE -> "Nature"
            SceneType.COUNTRYSIDE -> "Countryside"
            SceneType.WATERFALL -> "Waterfall"
            SceneType.BEACH -> "Beach"
            SceneType.CITY -> "City"
            SceneType.SEA -> "Sea"
            SceneType.SPACE -> "Space"
            SceneType.PATTERNS -> "Patterns"
            SceneType.FIRE -> "Fire"
        }

    /** Milliseconds from a stored duration, or [default] if it isn't a sensible number. */
    fun fadeMillis(
        stored: String?,
        default: Long,
    ): Long = stored?.toLongOrNull()?.takeIf { it in 0..5000 } ?: default

    const val DIP_OUT_DEFAULT_MS = 280L
    const val DIP_IN_DEFAULT_MS = 210L
}
