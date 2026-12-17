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
    val clock: SizeStep,
    val clockCorner: String,
    val clockFormat: String,
    val clockShadow: String,
    val clockFont: String,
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
                clock = SizeStep.of(store.get(AppearanceSettings.CLOCK_SIZE)),
                clockCorner = store.get(AppearanceSettings.CLOCK_CORNER),
                clockFormat = store.get(AppearanceSettings.CLOCK_FORMAT),
                clockShadow = store.get(AppearanceSettings.CLOCK_SHADOW),
                clockFont = store.get(AppearanceSettings.CLOCK_FONT),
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
     */
    fun infoMaxWidthDp(
        screenWidthDp: Float,
        clockCorner: String,
        clock: SizeStep,
    ): Float {
        val normal = screenWidthDp * INFO_WIDTH_FRACTION
        if (clock == SizeStep.OFF || clockCorner != "bottom_right") return normal
        val clockStart = screenWidthDp - END_PADDING_DP - clockWidthDp(sp(CLOCK_SP, clock))
        return minOf(normal, clockStart - CLOCK_GAP_DP - START_PADDING_DP)
    }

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
