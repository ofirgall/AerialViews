package com.neilturner.aerialviews.myrpi.description

import com.neilturner.aerialviews.models.enums.SceneType
import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.appearance.AppearanceStore
import com.neilturner.aerialviews.myrpi.mix.MixScenes
import com.neilturner.aerialviews.myrpi.photos.PiPhotoScenes

/** What the description layer draws, read from the settings in one go. Plain data, no Compose. */
data class Look(
    val title: Float,
    val text: Float,
    val source: Float,
    val scene: Float,
    val infoShadow: String,
    val infoFont: String,
    val infoOpacity: Float,
    val clock: Float,
    val clockCorner: String,
    val clockFormat: String,
    val clockShadow: String,
    val clockFont: String,
    val clockOpacity: Float,
    val musicShow: Boolean,
    val musicCorner: String,
    val musicSize: Float,
    val musicArt: Boolean,
    val musicOpacity: Float,
    val fadeStrength: String,
    val fadeHeight: String,
) {
    /** The music line's size, or 0 when it is switched off (by the toggle or by Off). */
    val music: Float get() = if (musicShow) musicSize else 0f

    companion object {
        fun read(store: AppearanceStore): Look =
            Look(
                title = InfoLook.sizeSp(store.get(AppearanceSettings.TITLE_SIZE)),
                text = InfoLook.sizeSp(store.get(AppearanceSettings.TEXT_SIZE)),
                source = InfoLook.sizeSp(store.get(AppearanceSettings.SOURCE_SIZE)),
                scene = InfoLook.sizeSp(store.get(AppearanceSettings.SCENE_SIZE)),
                infoShadow = store.get(AppearanceSettings.INFO_SHADOW),
                infoFont = store.get(AppearanceSettings.INFO_FONT),
                infoOpacity = InfoLook.opacity(store.get(AppearanceSettings.INFO_OPACITY)),
                clock = InfoLook.sizeSp(store.get(AppearanceSettings.CLOCK_SIZE)),
                clockCorner = store.get(AppearanceSettings.CLOCK_CORNER),
                clockFormat = store.get(AppearanceSettings.CLOCK_FORMAT),
                clockShadow = store.get(AppearanceSettings.CLOCK_SHADOW),
                clockFont = store.get(AppearanceSettings.CLOCK_FONT),
                clockOpacity = InfoLook.opacity(store.get(AppearanceSettings.CLOCK_OPACITY)),
                musicShow = store.get(AppearanceSettings.MUSIC_SHOW),
                musicCorner = store.get(AppearanceSettings.MUSIC_CORNER),
                musicSize = InfoLook.sizeSp(store.get(AppearanceSettings.MUSIC_SIZE)),
                musicArt = store.get(AppearanceSettings.MUSIC_ART),
                musicOpacity = InfoLook.opacity(store.get(AppearanceSettings.MUSIC_OPACITY)),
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
    const val TITLE_SP = AppearanceSettings.TITLE_DEFAULT_SP
    const val DESCRIPTION_SP = AppearanceSettings.DESCRIPTION_DEFAULT_SP
    const val SOURCE_SP = AppearanceSettings.SOURCE_DEFAULT_SP
    const val SCENE_SP = AppearanceSettings.SCENE_DEFAULT_SP

    /** Upstream's clock_size default. */
    const val CLOCK_SP = AppearanceSettings.CLOCK_DEFAULT_SP

    const val INFO_WIDTH_FRACTION = 0.6f
    const val START_PADDING_DP = 48f
    const val END_PADDING_DP = 48f

    /** Gap kept between the info and a clock beside it. */
    const val CLOCK_GAP_DP = 24f

    /** A stored size ("34", "34.5") in sp; "off" (or anything unreadable) is 0, which draws nothing. */
    fun sizeSp(value: String): Float = value.toFloatOrNull()?.takeIf { it > 0f } ?: 0f

    /**
     * The shadow for a stored percentage `s` (5 to 100): none at "off", else alpha 0.4 + 0.5·s and
     * radius 16·s, dropped 2 px. 50 is the old Soft and 100 the old Strong. Unreadable counts as 50.
     */
    fun shadow(choice: String): ShadowSpec? {
        if (choice == "off") return null
        val s = (choice.toIntOrNull()?.takeIf { it in 1..100 } ?: 50) / 100f
        return ShadowSpec(alpha = 0.4f + 0.5f * s, radius = 16f * s, dy = 2f)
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
        sourceSp: Float,
        sceneSp: Float,
    ): List<Segment> {
        val parts =
            listOf(source to sourceSp, scene to sceneSp)
                .filter { (text, sp) -> text.isNotEmpty() && sp > 0f }
                .map { (text, sp) -> Segment(text, sp) }
        return if (parts.size == 2) listOf(parts[0], Segment(SEPARATOR, parts[0].sp), parts[1]) else parts
    }

    /** Share of the screen's height the bottom fade covers: the stored percentage (10 to 70). */
    fun fadeHeightFraction(choice: String): Float = (choice.toIntOrNull()?.takeIf { it in 1..100 } ?: 40) / 100f

    /** How dark the fade gets at the bottom edge, the stored percentage (0 to 100); 0 draws nothing. */
    fun fadeStrengthAlpha(choice: String): Float = (choice.toIntOrNull()?.takeIf { it in 0..100 } ?: 60) / 100f

    /**
     * Longer text is cut earlier at bigger sizes so it still fits its lines; smaller sizes keep the
     * usual limit. The factor is [sp] over the default size [baseSp].
     */
    fun maxChars(
        base: Int,
        sp: Float,
        baseSp: Float,
    ): Int {
        val factor = sp / baseSp
        return if (factor > 1f) (base / factor).toInt() else base
    }

    fun fit(
        text: String,
        base: Int,
        sp: Float,
        baseSp: Float,
    ): String = DescriptionModel.shorten(text, maxChars(base, sp, baseSp))

    /** Rough width of the clock's text ("10:45 PM") at [sizeSp]. */
    fun clockWidthDp(sizeSp: Float): Float = sizeSp * 5.2f

    /** Most of the screen's width the music line may take. */
    const val MUSIC_WIDTH_FRACTION = 0.4f

    /** The music line's width limit in dp. */
    fun musicMaxWidthDp(screenWidthDp: Float): Float = screenWidthDp * MUSIC_WIDTH_FRACTION

    /** Album art's side in dp: 40 at the default 16 sp, growing with the text. */
    fun musicArtDp(sizeSp: Float): Float = sizeSp * 2.5f

    /** The artist's size under the title. */
    fun musicArtistSp(sizeSp: Float): Float = sizeSp * 0.8f

    /**
     * Width the info may take. Normally 60% of the screen; with the clock or the music in the bottom
     * right corner it is narrowed so they never meet (the music is counted at its widest, playing or
     * not, so the info doesn't jump). Top corners can't meet the info, which sits at the bottom.
     * While the Settings panel previews, a right-corner item has moved left by [endInsetDp], so it is
     * the screen minus the inset that the info shares with it.
     */
    fun infoMaxWidthDp(
        screenWidthDp: Float,
        clockCorner: String,
        clockSp: Float,
        endInsetDp: Float = 0f,
        musicCorner: String = "",
        musicSp: Float = 0f,
    ): Float {
        val normal = screenWidthDp * INFO_WIDTH_FRACTION
        val right = screenWidthDp - endInsetDp - END_PADDING_DP
        var start = right
        if (clockSp > 0f && clockCorner == "bottom_right") start = minOf(start, right - clockWidthDp(clockSp))
        if (musicSp > 0f && musicCorner == "bottom_right") start = minOf(start, right - musicMaxWidthDp(screenWidthDp))
        if (start == right) return normal
        return minOf(normal, start - CLOCK_GAP_DP - START_PADDING_DP)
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

    /**
     * A video's scene for the info line: "<Chip> · <Tag>" ("Nature · Countryside", "Abstract · Patterns"),
     * or just the chip when the tag is its own name ("Sea"); empty when unknown.
     */
    fun videoSceneText(scene: SceneType): String {
        val tag = sceneLabel(scene)
        val chip = MixScenes.panelSceneOfVideo(scene.name)?.let { PiPhotoScenes.chipLabel(MixScenes.name(it)) }.orEmpty()
        return PiPhotoScenes.sceneText(chip, tag)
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
