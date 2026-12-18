package com.neilturner.aerialviews.myrpi.description

import android.content.Context
import android.text.format.DateFormat
import android.view.ViewGroup
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.constraintlayout.widget.ConstraintLayout
import com.neilturner.aerialviews.R
import com.neilturner.aerialviews.models.enums.ClockType
import com.neilturner.aerialviews.models.prefs.GeneralPrefs
import com.neilturner.aerialviews.models.videos.AerialMedia
import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.appearance.AppearanceStore
import com.neilturner.aerialviews.myrpi.appearance.SharedPrefsAppearanceStore
import com.neilturner.aerialviews.myrpi.music.NowPlaying
import com.neilturner.aerialviews.myrpi.transition.Transition
import com.neilturner.aerialviews.myrpi.transition.TransitionPlan
import com.neilturner.aerialviews.myrpi.transition.TransitionSettings
import com.neilturner.aerialviews.myrpi.transition.easing
import com.neilturner.aerialviews.ui.overlays.utils.ClockFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDateTime

/**
 * The description view: its own ComposeView above the existing views (upstream's Compose overlays
 * stay off). It draws the info lines, our own clock and our own bottom fade, all from the
 * Appearance settings (see [reloadAppearance]). Text only recomposes when the [DescriptionText]
 * changes; fades run in the draw phase.
 *
 * The info changes as one block with the dip ([dipStarting], [itemShown]); a line fades by itself
 * only when it is switched on or off, or when a timed description changes within a video.
 *
 * Panel API: [setPartEnabled], [reloadAppearance] and [setPreview]. Screensaver API: [setMedia],
 * [dipStarting] and [itemShown].
 */
class DescriptionLayer(
    context: Context,
    parent: ViewGroup,
    /** Playback position in milliseconds; only read for items with timed descriptions. */
    private val positionMillis: () -> Long,
    private val store: AppearanceStore = SharedPrefsAppearanceStore(context),
) {
    init {
        // The old enabled switches become sizes before the first read
        DescriptionPrefs.ensureMigrated()
    }

    private var look by mutableStateOf(Look.read(store))
    private var previewMode by mutableStateOf<Preview>(Preview.None)

    // While Live, the info shows in full (opening Settings mid-dip must not leave it empty), until the next change of item starts
    private var infoForced by mutableStateOf(false)

    // Behind the launcher's rows the info and the clock wait for the rows to be gone (see InfoGate)
    private var gateOpen by mutableStateOf(true)
    private var target by mutableStateOf(DescriptionText.EMPTY)

    // What the followed Sonos speaker plays; set by the host for the length of the session
    private var musicFlow by mutableStateOf<StateFlow<NowPlaying?>?>(null)

    /** Counts item changes, so a line can tell "a new item" (swap at once) from "the same item, new text" (fade). */
    private var epoch by mutableIntStateOf(0)
    private var timedMedia by mutableStateOf<AerialMedia?>(null)

    /** A new object for every request, so asking for the same fade twice still runs it. */
    private class BlockFade(
        val visible: Boolean,
        val millis: Long,
        val easing: Easing,
    )

    /** How the change that is running goes; the screen sets it before each one (see [Transition.plan]). */
    @Volatile
    var plan: TransitionPlan = Transition.plan(TransitionSettings.read(store), nextReady = false)

    private var blockFade by mutableStateOf(BlockFade(visible = false, millis = 0, easing = LinearEasing))

    private val block =
        InfoBlock(
            object : InfoBlock.Sink {
                override fun fadeBlock(
                    visible: Boolean,
                    millis: Long,
                ) {
                    blockFade = BlockFade(visible, millis, plan.curve.easing(fadeIn = visible))
                }

                override fun swapText(
                    text: DescriptionText,
                    media: AerialMedia?,
                ) {
                    target = text
                    timedMedia = media?.takeIf { it.metadata.pointsOfInterest.size > 1 }
                    epoch++
                }
            },
            fadeOutMillis = { plan.infoOutMs },
            fadeInMillis = { plan.infoInMs },
        )

    fun isEnabled(part: InfoPart): Boolean = sizeOf(part) > 0f

    private fun sizeOf(part: InfoPart): Float =
        when (part) {
            InfoPart.TITLE -> look.title
            InfoPart.DESCRIPTION -> look.text
            InfoPart.SOURCE -> look.source
        }

    private val composeView =
        ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            layoutParams =
                ConstraintLayout
                    .LayoutParams(
                        ConstraintLayout.LayoutParams.MATCH_CONSTRAINT,
                        ConstraintLayout.LayoutParams.MATCH_CONSTRAINT,
                    ).apply {
                        topToTop = ConstraintLayout.LayoutParams.PARENT_ID
                        bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
                        startToStart = ConstraintLayout.LayoutParams.PARENT_ID
                        endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
                    }
            setContent { DescriptionContent() }
        }

    init {
        parent.addView(composeView)
    }

    /** A new item is loading. Nothing changes on screen until [itemShown]. Null clears the text. */
    fun setMedia(newMedia: AerialMedia?) = block.setMedia(newMedia)

    /** The dip to black starts: the info fades out over the media fade-out time. */
    fun dipStarting() {
        infoForced = false
        block.dipStarting()
    }

    /** The new item is fading in: the text is swapped while invisible, then the info fades in. */
    fun itemShown(media: AerialMedia) = block.itemShown(media)

    /** Switches one line off, or on at Medium (a line that is already on keeps its size), and remembers it. */
    fun setPartEnabled(
        part: InfoPart,
        value: Boolean,
    ) {
        val setting =
            when (part) {
                InfoPart.TITLE -> AppearanceSettings.TITLE_SIZE
                InfoPart.DESCRIPTION -> AppearanceSettings.TEXT_SIZE
                InfoPart.SOURCE -> AppearanceSettings.SOURCE_SIZE
            }
        val now = store.get(setting)
        store.set(
            setting,
            if (!value) {
                "off"
            } else if (now == "off") {
                setting.default
            } else {
                now
            },
        )
        reloadAppearance()
    }

    /** Where the music line gets what is playing (see SonosFollower); null for none. */
    fun setMusic(flow: StateFlow<NowPlaying?>?) {
        musicFlow = flow
    }

    /** Reads every Appearance setting again and draws it straight away. */
    fun reloadAppearance() {
        look = Look.read(store)
    }

    /**
     * How the panel affects what shows: [Preview.Hidden] fades everything away, [Preview.Live] keeps
     * the info, the clock and the fade up (the info ignoring the dip) and moves a right-corner clock
     * out of the panel's way.
     */
    fun setPreview(value: Preview) {
        if (value is Preview.Live && previewMode !is Preview.Live) infoForced = true
        previewMode = value
    }

    /**
     * Whether the info and the clock may show. Closing it hides them at once (no fade) so nothing is
     * left when the launcher's rows fade back in; opening it lets them fade in as usual.
     */
    fun setInfoVisible(visible: Boolean) {
        gateOpen = visible
    }

    @Composable
    private fun DescriptionContent() {
        val look = look
        val mode = previewMode
        val hidden = mode == Preview.Hidden
        val live = mode as? Preview.Live
        val samples = live?.samples == true
        val gate = gateOpen

        // The whole block: out with the dip, in with the next item
        val blockAlpha = remember { Animatable(0f) }
        val fade = blockFade
        LaunchedEffect(fade) {
            blockAlpha.animateTo(if (fade.visible) 1f else 0f, tween(fade.millis.toInt(), easing = fade.easing))
        }

        // Hidden behind the rows, or while the panel is open
        val visibility = remember { Animatable(if (gate && !hidden) 1f else 0f) }
        LaunchedEffect(gate, hidden) {
            if (!gate) visibility.snapTo(0f) else visibility.animateTo(if (hidden) 0f else 1f, tween(FADE_MILLIS))
        }

        // The clock and the music in a right corner step aside for the Settings panel; moved in the draw phase only
        val density = LocalDensity.current.density
        val shiftPx = remember { Animatable(0f) }
        val shiftGoal = InfoLook.clockShiftDp("top_right", live?.endInsetDp ?: 0f) * density
        LaunchedEffect(shiftGoal) { shiftPx.animateTo(shiftGoal, tween(SHIFT_MILLIS)) }

        // What plays now; the Music page shows a sample while nothing does
        val playing = musicFlow?.collectAsState()?.value
        val music = playing ?: if (live?.music == true) SAMPLE_MUSIC else null

        // Timed descriptions: poll once a second, and only touch state when the timed text changed.
        val timed = timedMedia
        if (timed != null) {
            LaunchedEffect(timed) {
                var lastKey = DescriptionModel.poiKeyAt(timed.metadata.pointsOfInterest, 0)
                while (true) {
                    delay(POI_POLL_MILLIS)
                    val key = DescriptionModel.poiKeyAt(timed.metadata.pointsOfInterest, positionMillis() / 1000)
                    if (key != lastKey) {
                        lastKey = key
                        target = DescriptionModel.describe(timed, positionMillis() / 1000)
                    }
                }
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val screenWidthDp = maxWidth.value

            // Our own bottom fade, behind everything
            val fadeAlpha = InfoLook.fadeStrengthAlpha(look.fadeStrength)
            if (fadeAlpha > 0f) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(InfoLook.fadeHeightFraction(look.fadeHeight))
                        .graphicsLayer { alpha = visibility.value }
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = fadeAlpha)))),
                )
            }

            // Each line fades on its own when switched, and a line that is gone takes no room.
            val infoWidth =
                InfoLook
                    .infoMaxWidthDp(
                        screenWidthDp,
                        look.clockCorner,
                        look.clock,
                        live?.endInsetDp ?: 0f,
                        look.musicCorner,
                        look.music,
                    ).coerceAtLeast(120f)
            Column(
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .widthIn(max = infoWidth.dp)
                        .padding(start = InfoLook.START_PADDING_DP.dp, bottom = 36.dp)
                        .graphicsLayer {
                            alpha =
                                (if (live != null && infoForced) 1f else blockAlpha.value) * visibility.value * look.infoOpacity
                        },
            ) {
                val shadow = shadowOf(look.infoShadow)
                val font = fontOf(look.infoFont)
                // The title is never cut: it wraps onto as many lines as it needs
                FadeLine(
                    AnnotatedString(InfoLook.previewText(target.title, InfoLook.SAMPLE_TITLE, samples)),
                    look.title > 0f,
                    gate,
                    epoch,
                    TextStyle(
                        color = Color.White,
                        fontFamily = font,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = look.title.sp,
                        shadow = shadow,
                    ),
                    Int.MAX_VALUE,
                )
                FadeLine(
                    AnnotatedString(
                        InfoLook.fit(
                            InfoLook.previewText(target.description, InfoLook.SAMPLE_DESCRIPTION, samples),
                            DescriptionModel.MAX_DESCRIPTION,
                            look.text,
                            InfoLook.DESCRIPTION_SP,
                        ),
                    ),
                    look.text > 0f,
                    gate,
                    epoch,
                    TextStyle(
                        color = Color.White.copy(alpha = 0.92f),
                        fontFamily = font,
                        fontSize = look.text.sp,
                        shadow = shadow,
                    ),
                    2,
                )
                val small =
                    TextStyle(
                        color = Color.White.copy(alpha = 0.7f),
                        fontFamily = font,
                        fontWeight = FontWeight.Medium,
                        shadow = shadow,
                    )
                // The source and the scene on one line, each at its own size
                val segments =
                    InfoLook.sourceLine(
                        InfoLook.fit(
                            InfoLook.previewText(target.source, InfoLook.SAMPLE_SOURCE, samples),
                            DescriptionModel.MAX_SOURCE,
                            look.source,
                            InfoLook.SOURCE_SP,
                        ),
                        InfoLook.previewText(target.scene, InfoLook.SAMPLE_SCENE, samples),
                        look.source,
                        look.scene,
                    )
                val sourceLine =
                    buildAnnotatedString {
                        segments.forEach { seg -> withStyle(SpanStyle(fontSize = seg.sp.sp)) { append(seg.text) } }
                    }
                FadeLine(
                    sourceLine,
                    segments.isNotEmpty(),
                    gate,
                    epoch,
                    small.copy(fontSize = (segments.firstOrNull()?.sp ?: InfoLook.SOURCE_SP).sp),
                    1,
                )
            }

            // The clock and the music share a corner by stacking: the clock keeps its edge, the music
            // sits under it (top) or over it (bottom), so the two never overlap. Neither can meet the info:
            // that is bottom left, and the info is narrowed for a bottom right corner.
            for (corner in CORNERS) {
                val hasClock = look.clock > 0f && look.clockCorner == corner
                val hasMusic = look.music > 0f && look.musicCorner == corner
                if (!hasClock && !hasMusic) continue
                val bottom = corner == "bottom_right"
                val left = corner == "top_left"
                Column(
                    modifier =
                        Modifier
                            .align(clockAlignment(corner))
                            .padding(
                                start = InfoLook.START_PADDING_DP.dp,
                                end = InfoLook.END_PADDING_DP.dp,
                                top = if (bottom) 0.dp else 32.dp,
                                bottom = if (bottom) 36.dp else 0.dp,
                            ).graphicsLayer { translationX = if (left) 0f else -shiftPx.value },
                    horizontalAlignment = if (left) Alignment.Start else Alignment.End,
                ) {
                    if (bottom && hasMusic) MusicLine(music, look, screenWidthDp, playing == null) { visibility.value }
                    if (hasClock) {
                        ClockText(look, Modifier.graphicsLayer { alpha = visibility.value * look.clockOpacity })
                    }
                    if (!bottom && hasMusic) MusicLine(music, look, screenWidthDp, playing == null) { visibility.value }
                }
            }
        }
    }

    private fun clockAlignment(corner: String): Alignment =
        when (corner) {
            "top_left" -> Alignment.TopStart
            "bottom_right" -> Alignment.BottomEnd
            else -> Alignment.TopEnd
        }

    /** Our own clock; ticks on the minute. */
    @Composable
    private fun ClockText(
        look: Look,
        modifier: Modifier,
    ) {
        val context = LocalContext.current
        val type = runCatching { ClockType.valueOf(look.clockFormat) }.getOrDefault(ClockType.DEFAULT)
        val pattern = remember(type) { ClockFormatter.pattern(type, DateFormat.is24HourFormat(context)) }
        var time by remember { mutableStateOf(LocalDateTime.now()) }
        LaunchedEffect(pattern) {
            while (true) {
                time = LocalDateTime.now()
                delay(ClockFormatter.millisToNextMinute(time))
            }
        }
        val weight = GeneralPrefs.clockWeight.toIntOrNull()?.coerceIn(100, 900) ?: 300
        BasicText(
            ClockFormatter.format(time, pattern),
            modifier = modifier,
            style =
                TextStyle(
                    color = Color.White,
                    fontFamily = fontOf(look.clockFont),
                    fontWeight = FontWeight(weight),
                    fontSize = look.clock.sp,
                    shadow = shadowOf(look.clockShadow),
                ),
            maxLines = 1,
        )
    }

    /**
     * The music line: album art, then the title over the artist (two lines, because a long title and
     * artist on one line would be cut sooner in the narrow space; each is cut with "..." only when
     * it really can't fit). A new track, or music starting or stopping, fades out, swaps while
     * invisible and fades in. Not drawn at all when nothing shows, so it takes no room.
     */
    @Composable
    private fun MusicLine(
        target: NowPlaying?,
        look: Look,
        screenWidthDp: Float,
        real: Boolean,
        visibility: () -> Float,
    ) {
        val alpha = remember { Animatable(0f) }
        var shown by remember { mutableStateOf<NowPlaying?>(null) }
        LaunchedEffect(target) {
            if (shown != target) {
                if (alpha.value > 0f) alpha.animateTo(0f, tween(FADE_MILLIS))
                shown = target
            }
            if (target != null) alpha.animateTo(1f, tween(FADE_MILLIS))
        }
        val item = shown ?: return
        val size = look.music
        val artDp = InfoLook.musicArtDp(size)
        val font = fontOf(look.infoFont)
        val shadow = shadowOf(look.infoShadow)
        Row(
            modifier =
                Modifier
                    .padding(top = MUSIC_GAP_DP.dp, bottom = MUSIC_GAP_DP.dp)
                    .widthIn(max = InfoLook.musicMaxWidthDp(screenWidthDp).dp)
                    .graphicsLayer { this.alpha = alpha.value * visibility() * look.musicOpacity },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            val bitmap = item.art
            if (look.musicArt && (bitmap != null || !real)) {
                val art = Modifier.size(artDp.dp).clip(RoundedCornerShape((artDp / 8f).dp))
                if (bitmap != null) {
                    val image = remember(bitmap) { bitmap.asImageBitmap() }
                    Image(image, null, art, contentScale = ContentScale.Crop)
                } else {
                    Box(art.background(Color.White.copy(alpha = 0.25f)))
                }
                Spacer(Modifier.width((size * 0.6f).dp))
            }
            Column(Modifier.weight(1f, fill = false)) {
                if (item.title.isNotBlank()) {
                    BasicText(
                        item.title,
                        style =
                            TextStyle(
                                color = Color.White,
                                fontFamily = font,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = size.sp,
                                shadow = shadow,
                            ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.artist.isNotBlank()) {
                    BasicText(
                        item.artist,
                        style =
                            TextStyle(
                                color = Color.White.copy(alpha = 0.78f),
                                fontFamily = font,
                                fontWeight = FontWeight.Medium,
                                fontSize = InfoLook.musicArtistSp(size).sp,
                                shadow = shadow,
                            ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    private fun shadowOf(choice: String): Shadow? =
        InfoLook.shadow(choice)?.let { Shadow(Color.Black.copy(alpha = it.alpha), Offset(0f, it.dy), it.radius) }

    private fun fontOf(choice: String): FontFamily = if (choice == "open_sans") OPEN_SANS else GOOGLE_SANS

    /**
     * One line. A new item swaps its text at once (the block is invisible then). Otherwise a change
     * of text fades out, swaps, and fades in, and so does switching the line on or off. A line that
     * is off or empty leaves the layout once invisible.
     */
    @Composable
    private fun FadeLine(
        text: AnnotatedString,
        wanted: Boolean,
        gate: Boolean,
        itemEpoch: Int,
        style: TextStyle,
        maxLines: Int,
    ) {
        val alpha = remember { Animatable(0f) }
        var shown by remember { mutableStateOf(AnnotatedString("")) }
        var present by remember { mutableStateOf(false) }
        var seenEpoch by remember { mutableIntStateOf(itemEpoch) }

        LaunchedEffect(text, wanted, gate, itemEpoch) {
            val newItem = seenEpoch != itemEpoch
            seenEpoch = itemEpoch
            val goal = if (wanted && text.isNotEmpty()) 1f else 0f
            if (!gate || newItem) {
                alpha.snapTo(goal)
                shown = text
                present = goal > 0f
                return@LaunchedEffect
            }
            if (shown != text) {
                if (alpha.value > 0f) alpha.animateTo(0f, tween(FADE_MILLIS))
                shown = text
            }
            val now = if (wanted && shown.isNotEmpty()) 1f else 0f
            if (now > 0f) present = true
            if (alpha.value != now) alpha.animateTo(now, tween(FADE_MILLIS))
            if (now == 0f) present = false
        }

        if (present) {
            BasicText(
                shown,
                modifier = Modifier.graphicsLayer { this.alpha = alpha.value },
                style = style,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    private companion object {
        const val FADE_MILLIS = 500
        const val SHIFT_MILLIS = 250
        const val POI_POLL_MILLIS = 1000L
        const val MUSIC_GAP_DP = 4f
        val CORNERS = listOf("top_left", "top_right", "bottom_right")

        /** Shown on the Music page while no speaker plays. */
        val SAMPLE_MUSIC = NowPlaying("Song title", "Artist name", null)

        val GOOGLE_SANS =
            FontFamily(
                Font(R.font.googlesans_regular, FontWeight.Normal),
                Font(R.font.googlesans_medium, FontWeight.Medium),
                Font(R.font.googlesans_semibold, FontWeight.SemiBold),
            )
        val OPEN_SANS =
            FontFamily(
                Font(R.font.opensans_light, FontWeight.Light),
                Font(R.font.opensans_regular, FontWeight.Normal),
                Font(R.font.opensans_medium, FontWeight.Medium),
                Font(R.font.opensans_semibold, FontWeight.SemiBold),
            )
    }
}
