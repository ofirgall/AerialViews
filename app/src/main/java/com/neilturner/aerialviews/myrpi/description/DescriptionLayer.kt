package com.neilturner.aerialviews.myrpi.description

import android.content.Context
import android.view.ViewGroup
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.constraintlayout.widget.ConstraintLayout
import com.neilturner.aerialviews.R
import com.neilturner.aerialviews.models.videos.AerialMedia
import kotlinx.coroutines.delay

/**
 * The description view: its own ComposeView above the existing views (upstream's Compose overlays
 * stay off). Text only recomposes when the [DescriptionText] changes; fades run in the draw phase.
 *
 * Panel API: [setPartEnabled] (persisted) and [setPanelOpen]. Screensaver API: [setMedia].
 */
class DescriptionLayer(
    context: Context,
    parent: ViewGroup,
    /** Playback position in milliseconds; only read for items with timed descriptions. */
    private val positionMillis: () -> Long,
) {
    private var titleOn by mutableStateOf(DescriptionPrefs.titleEnabled)
    private var descriptionOn by mutableStateOf(DescriptionPrefs.textEnabled)
    private var sourceOn by mutableStateOf(DescriptionPrefs.sourceEnabled)
    private var panelIsOpen by mutableStateOf(false)

    // Behind the launcher's rows the text waits for the rows to be gone (see InfoGate)
    private var gateOpen by mutableStateOf(true)
    private var target by mutableStateOf(DescriptionText.EMPTY)
    private var timedMedia by mutableStateOf<AerialMedia?>(null)

    fun isEnabled(part: InfoPart): Boolean =
        when (part) {
            InfoPart.TITLE -> titleOn
            InfoPart.DESCRIPTION -> descriptionOn
            InfoPart.SOURCE -> sourceOn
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

    /** A new item starts. Null clears the text. */
    fun setMedia(newMedia: AerialMedia?) {
        target = if (newMedia == null) DescriptionText.EMPTY else DescriptionModel.describe(newMedia, 0)
        timedMedia = newMedia?.takeIf { it.metadata.pointsOfInterest.size > 1 }
    }

    /** Fades one line in or out straight away and remembers the choice. */
    fun setPartEnabled(
        part: InfoPart,
        value: Boolean,
    ) {
        DescriptionPrefs.set(part, value)
        when (part) {
            InfoPart.TITLE -> titleOn = value
            InfoPart.DESCRIPTION -> descriptionOn = value
            InfoPart.SOURCE -> sourceOn = value
        }
    }

    /** The text fades away while the panel is open. */
    fun reloadAppearance() {}

    fun setPanelOpen(open: Boolean) {
        panelIsOpen = open
    }

    /**
     * Whether any text may show. Closing it hides the lines at once (no fade) so nothing is left
     * when the launcher's rows fade back in; opening it lets them fade in as usual.
     */
    fun setInfoVisible(visible: Boolean) {
        gateOpen = visible
    }

    @Composable
    private fun DescriptionContent() {
        val open = panelIsOpen
        val gate = gateOpen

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

        // Each line fades on its own, and a line that is gone takes no room, so the rest close up.
        // With all three off nothing is composed: there is no text, and no shading of ours.
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(MAX_WIDTH_FRACTION)
                        .padding(start = 48.dp, bottom = 36.dp),
            ) {
                FadeLine(target.title, titleOn && !open, gate, TITLE, 2)
                FadeLine(target.description, descriptionOn && !open, gate, DESCRIPTION, 2)
                FadeLine(target.source, sourceOn && !open, gate, SOURCE, 1)
            }
        }
    }

    /** One line: fades out, swaps its text while invisible, fades in; leaves the layout once invisible. */
    @Composable
    private fun FadeLine(
        text: String,
        wanted: Boolean,
        gate: Boolean,
        style: TextStyle,
        maxLines: Int,
    ) {
        val alpha = remember { Animatable(0f) }
        var shown by remember { mutableStateOf("") }
        var present by remember { mutableStateOf(false) }

        LaunchedEffect(text, wanted, gate) {
            if (!gate) {
                alpha.snapTo(0f)
                shown = text
                present = false
                return@LaunchedEffect
            }
            if (shown != text) {
                if (alpha.value > 0f) alpha.animateTo(0f, tween(FADE_MILLIS))
                shown = text
            }
            val goal = if (wanted && shown.isNotEmpty()) 1f else 0f
            if (goal > 0f) present = true
            if (alpha.value != goal) alpha.animateTo(goal, tween(FADE_MILLIS))
            if (goal == 0f) present = false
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
        const val POI_POLL_MILLIS = 1000L
        const val MAX_WIDTH_FRACTION = 0.6f

        val FONT =
            FontFamily(
                Font(R.font.googlesans_regular, FontWeight.Normal),
                Font(R.font.googlesans_medium, FontWeight.Medium),
                Font(R.font.googlesans_semibold, FontWeight.SemiBold),
            )
        val SHADOW = Shadow(Color.Black.copy(alpha = 0.65f), Offset(0f, 2f), 8f)

        val TITLE = TextStyle(color = Color.White, fontFamily = FONT, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, shadow = SHADOW)
        val DESCRIPTION =
            TextStyle(color = Color.White.copy(alpha = 0.92f), fontFamily = FONT, fontSize = 18.sp, shadow = SHADOW)
        val SOURCE =
            TextStyle(
                color = Color.White.copy(alpha = 0.7f),
                fontFamily = FONT,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                shadow = SHADOW,
            )
    }
}
