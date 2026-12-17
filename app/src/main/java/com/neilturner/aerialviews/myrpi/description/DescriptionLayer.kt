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
 * Panel API: [setEnabled] (persisted) and [setPanelOpen]. Screensaver API: [setMedia].
 */
class DescriptionLayer(
    context: Context,
    parent: ViewGroup,
    /** Playback position in milliseconds; only read for items with timed descriptions. */
    private val positionMillis: () -> Long,
) {
    private var on by mutableStateOf(DescriptionPrefs.enabled)
    private var panelIsOpen by mutableStateOf(false)
    private var target by mutableStateOf(DescriptionText.EMPTY)
    private var timedMedia by mutableStateOf<AerialMedia?>(null)

    val isEnabled: Boolean get() = on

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

    /** Fades the text in or out straight away and remembers the choice. */
    fun setEnabled(value: Boolean) {
        DescriptionPrefs.enabled = value
        on = value
    }

    /** The text fades away while the panel is open. */
    fun setPanelOpen(open: Boolean) {
        panelIsOpen = open
    }

    @Composable
    private fun DescriptionContent() {
        val visible = on && !panelIsOpen
        val alpha = remember { Animatable(0f) }
        var shown by remember { mutableStateOf(DescriptionText.EMPTY) }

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

        // One effect decides the fades: out, swap the text while it is invisible, in again.
        LaunchedEffect(target, visible) {
            if (shown != target) {
                if (alpha.value > 0f) alpha.animateTo(0f, tween(FADE_MILLIS))
                shown = target
            }
            val goal = if (visible && !shown.isEmpty) 1f else 0f
            if (alpha.value != goal) alpha.animateTo(goal, tween(FADE_MILLIS))
        }

        Box(Modifier.fillMaxSize()) {
            if (!shown.isEmpty) {
                Column(
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth(MAX_WIDTH_FRACTION)
                            .padding(start = 48.dp, bottom = 36.dp)
                            .graphicsLayer { this.alpha = alpha.value },
                ) {
                    if (shown.title.isNotEmpty()) {
                        BasicText(shown.title, style = TITLE, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (shown.description.isNotEmpty()) {
                        BasicText(shown.description, style = DESCRIPTION, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (shown.source.isNotEmpty()) {
                        BasicText(shown.source, style = SOURCE, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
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
