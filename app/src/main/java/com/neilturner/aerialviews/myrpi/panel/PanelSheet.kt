package com.neilturner.aerialviews.myrpi.panel

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neilturner.aerialviews.R
import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.photos.PiPhotoSources
import kotlinx.coroutines.flow.StateFlow

private val PanelFont =
    FontFamily(
        Font(R.font.googlesans_regular, FontWeight.Normal),
        Font(R.font.googlesans_medium, FontWeight.Medium),
        Font(R.font.googlesans_semibold, FontWeight.SemiBold),
    )

private val OnFill = Color.White.copy(alpha = 0.20f)
private val OffFill = Color.White.copy(alpha = 0.07f)
private const val OFF_CONTENT_ALPHA = 0.45f
private const val SELECTED_SCALE = 1.06f
private const val SELECT_MS = 120
private const val ENTER_MS = 250
private const val EXIT_MS = 200
private val CARD_WIDTH = 200.dp

/**
 * The panel as the ComposeView draws it: collects the state once and shows the sheet while
 * `state.open`. [onClosed] is called when the exit animation has finished, so the host can hide
 * the view completely.
 */
@Composable
fun PanelOverlay(
    state: StateFlow<PanelState>,
    nowPlaying: StateFlow<String>,
    onClosed: () -> Unit,
) {
    val visible = remember { MutableTransitionState(false) }
    val open by state.collectOpen()
    visible.targetState = open
    LaunchedEffect(visible) {
        snapshotFlow { visible.isIdle && !visible.currentState }.collect { if (it) onClosed() }
    }
    AnimatedVisibility(
        visibleState = visible,
        enter = slideInVertically(tween(ENTER_MS)) { it / 3 } + fadeIn(tween(ENTER_MS)),
        exit = slideOutVertically(tween(EXIT_MS)) { it / 3 } + fadeOut(tween(EXIT_MS)),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            PanelSheet(state, nowPlaying)
        }
    }
}

@Composable
private fun StateFlow<PanelState>.collectOpen(): State<Boolean> {
    val full = collectAsState()
    return remember { derivedStateOf { full.value.open } }
}

@Composable
private fun PanelSheet(
    stateFlow: StateFlow<PanelState>,
    nowPlayingFlow: StateFlow<String>,
) {
    val state by stateFlow.collectAsState()
    val nowPlaying by nowPlayingFlow.collectAsState()
    PanelSheetContent(state, nowPlaying)
}

@Composable
internal fun PanelSheetContent(
    state: PanelState,
    nowPlaying: String,
) {
    val sel = state.selection
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (state.page == PanelPage.TOP) Modifier else Modifier.fillMaxHeight(0.74f))
            .background(
                // Dark enough behind the top line already, so text stays readable over bright photos
                // The sheet is tall, so the top line sits near its top: the gradient darkens early
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.06f to Color.Black.copy(alpha = 0.45f),
                    0.14f to Color.Black.copy(alpha = 0.65f),
                    0.4f to Color.Black.copy(alpha = 0.8f),
                    1f to Color.Black.copy(alpha = 0.88f),
                ),
            ).padding(start = 48.dp, end = 48.dp, top = 40.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        // Top line: what's playing, and the buttons
        Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = nowPlaying,
                modifier = Modifier.weight(1f).padding(end = 24.dp),
                style = panelText(18, FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((i, button) in PanelLayout.buttons.withIndex()) {
                    val (icon, label, on) =
                        when (button) {
                            PanelButton.PAUSE -> {
                                if (state.paused) {
                                    Triple(R.drawable.ic_panel_play, "Paused", true)
                                } else {
                                    Triple(R.drawable.ic_panel_pause, "Pause", true)
                                }
                            }

                            PanelButton.SOURCE_SETTINGS -> {
                                Triple(R.drawable.ic_panel_photo, "Source settings", true)
                            }

                            PanelButton.APPEARANCE -> {
                                Triple(R.drawable.ic_panel_description, "Appearance", true)
                            }

                            PanelButton.OPEN_DEFAULT -> {
                                if (state.defaultSaverAvailable) {
                                    Triple(R.drawable.ic_panel_space, "Open default screensaver", true)
                                } else {
                                    Triple(R.drawable.ic_panel_space, PanelState.MSG_NOT_AVAILABLE, false)
                                }
                            }
                        }
                    PanelButtonView(icon, label, on, sel.row == PanelLayout.ROW_BUTTONS && sel.col == i)
                }
            }
        }

        when (state.page) {
            PanelPage.TOP -> Unit
            PanelPage.SOURCES -> SourcesPage(state)
            PanelPage.APPEARANCE -> AppearancePage(state)
        }

        // A fixed-height line, so a message appearing doesn't move the rows
        Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.CenterStart) {
            state.message?.let { Text(it, style = panelText(14, FontWeight.Medium, 0.8f)) }
        }
    }
}

/** Today's rows: the video cards, the photo cards and the scene chips. */
@Composable
private fun SourcesPage(state: PanelState) {
    val sel = state.selection
    Spacer(Modifier.height(16.dp))

    CardRow(state, PanelLayout.videoSources, PanelLayout.ROW_VIDEOS)
    Spacer(Modifier.height(16.dp))

    CardRow(state, state.photoCards, PanelLayout.ROW_PHOTOS)
    Spacer(Modifier.height(16.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((i, scene) in PanelLayout.scenes.withIndex()) {
            SceneChip(
                scene = scene,
                on = scene in state.scenesOn,
                selected = sel.row == PanelLayout.ROW_SCENES && sel.col == i,
            )
        }
    }
}

private val ENTRY_HEIGHT = 34.dp
private val LIST_WIDTH = 560.dp

/** The Appearance list: [AppearanceLayout.VISIBLE] entries from `appearanceTop`, so the selected row is always drawn. */
@Composable
private fun AppearancePage(state: PanelState) {
    Spacer(Modifier.height(12.dp))
    Column(Modifier.width(LIST_WIDTH).height(ENTRY_HEIGHT * AppearanceLayout.VISIBLE)) {
        val shown = AppearanceLayout.entries.drop(state.appearanceTop).take(AppearanceLayout.VISIBLE)
        for (entry in shown) {
            when (entry) {
                is AppearanceLayout.Entry.Heading -> {
                    Box(
                        Modifier.fillMaxWidth().height(ENTRY_HEIGHT).padding(start = 16.dp, bottom = 4.dp),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        Text(entry.text.uppercase(), style = panelText(12, FontWeight.SemiBold, 0.6f), maxLines = 1)
                    }
                }

                is AppearanceLayout.Entry.Row -> {
                    val (label, value) =
                        when (val setting = entry.setting) {
                            is AppearanceSettings.Stepped -> setting.label to setting.label(state.stepped(setting))
                            is AppearanceSettings.Toggle -> setting.label to if (state.toggled(setting)) "On" else "Off"
                            else -> "" to ""
                        }
                    SettingRow(label, value, state.selection.row == entry.index + 1)
                }
            }
        }
    }
}

@Composable
private fun SettingRow(
    label: String,
    value: String,
    selected: Boolean,
) {
    Selectable(
        selected = selected,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().height(ENTRY_HEIGHT),
        fill = if (selected) OnFill else Color.Transparent,
        scaleOnSelect = false,
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = panelText(16, FontWeight.Medium), maxLines = 1)
            Text(
                " " + ".".repeat(60),
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                style = panelText(12, FontWeight.Normal, 0.25f),
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
            Text(if (selected) "\u2039  $value  \u203A" else value, style = panelText(16, FontWeight.SemiBold), maxLines = 1)
        }
    }
}

@Composable
private fun PanelButtonView(
    @DrawableRes icon: Int,
    label: String,
    on: Boolean,
    selected: Boolean,
) {
    Selectable(
        selected = selected,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.height(40.dp),
        fill = if (on) OnFill else OffFill,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp).fillMaxHeight().alpha(if (on) 1f else OFF_CONTENT_ALPHA),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PanelIcon(icon, 20)
            Text(label, maxLines = 1, style = panelText(14, FontWeight.Medium))
        }
    }
}

/** A row of source cards. Cards are 200 dp wide, narrower when more than fit, so all are on screen. */
@Composable
private fun CardRow(
    state: PanelState,
    cards: List<PanelSource>,
    row: Int,
) {
    val selectedCol = if (state.selection.row == row) state.selection.col else -1
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        val gap = 16.dp
        val width = minOf(CARD_WIDTH, (maxWidth - gap * (cards.size - 1)) / cards.size)
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            cards.forEachIndexed { i, source ->
                SourceCard(
                    source = source,
                    on = source in state.sourcesOn,
                    info = state.info(source),
                    selected = i == selectedCol,
                    width = width,
                )
            }
        }
    }
}

private data class CardLook(
    @DrawableRes val icon: Int,
    val name: String,
    val unit: String,
)

private fun cardLook(source: PanelSource): CardLook =
    when (source) {
        PanelSource.APPLE -> {
            CardLook(R.drawable.ic_panel_film, "Apple", "videos")
        }

        PanelSource.AMAZON -> {
            CardLook(R.drawable.ic_panel_globe, "Amazon", "videos")
        }

        PanelSource.COMMUNITY -> {
            CardLook(R.drawable.ic_panel_people, "Community", "videos")
        }

        PanelSource.PhotosPlaceholder -> {
            CardLook(R.drawable.ic_panel_photo, "Photos", "photos")
        }

        is PanelSource.Photo -> {
            val icon =
                when (source.id) {
                    "nasa" -> R.drawable.ic_panel_space
                    "earth_view" -> R.drawable.ic_panel_aerial
                    "chromecast" -> R.drawable.ic_panel_globe
                    else -> R.drawable.ic_panel_photo
                }
            CardLook(icon, PiPhotoSources.cardName(source.id), "photos")
        }

        is PanelSource.Video -> {
            CardLook(R.drawable.ic_panel_film, source.kind.name, "videos")
        }
    }

@Composable
private fun SourceCard(
    source: PanelSource,
    on: Boolean,
    info: SourceInfo,
    selected: Boolean,
    width: Dp = CARD_WIDTH,
) {
    val (icon, name, unit) = cardLook(source)
    val narrow = width < CARD_WIDTH
    val count =
        when {
            !info.available -> PanelState.MSG_NOT_AVAILABLE
            info.count == null -> if (source == PanelSource.PhotosPlaceholder) "Loading" else ""
            else -> "${info.count} $unit"
        }
    val bright = on && info.available
    Selectable(
        selected = selected,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.width(width).height(84.dp),
        fill = if (bright) OnFill else OffFill,
    ) {
        Box(Modifier.fillMaxSize().padding(14.dp)) {
            // Icon beside the name and count: stacked, the three don't fit in the card's height
            Row(
                Modifier.fillMaxHeight().alpha(if (bright) 1f else OFF_CONTENT_ALPHA),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (narrow) 8.dp else 12.dp),
            ) {
                PanelIcon(icon, if (narrow) 24 else 30)
                Column {
                    // A narrow card, or a long name, gets a smaller size, so the name ends before the check
                    Text(
                        name,
                        style = panelText(if (narrow || name.length > 14) 14 else 17, FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(count, style = panelText(13, FontWeight.Normal, 0.75f), maxLines = 1)
                }
            }
            if (on) {
                PanelIcon(R.drawable.ic_panel_check, 22, Modifier.align(Alignment.TopEnd))
            }
        }
    }
}

@Composable
private fun SceneChip(
    scene: PanelScene,
    on: Boolean,
    selected: Boolean,
) {
    val (icon, name) =
        when (scene) {
            PanelScene.NATURE -> R.drawable.ic_panel_nature to "Nature"
            PanelScene.SEA -> R.drawable.ic_panel_sea to "Sea"
            PanelScene.BEACH -> R.drawable.ic_panel_beach to "Beach"
            PanelScene.CITY -> R.drawable.ic_panel_city to "City"
            PanelScene.SPACE -> R.drawable.ic_panel_space to "Space"
            PanelScene.AERIAL -> R.drawable.ic_panel_aerial to "Aerial"
            PanelScene.ABSTRACT -> R.drawable.ic_panel_abstract to "Abstract"
        }
    Selectable(
        selected = selected,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.height(40.dp),
        fill = if (on) OnFill else OffFill,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp).fillMaxHeight().alpha(if (on) 1f else OFF_CONTENT_ALPHA),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            PanelIcon(icon, 20)
            Text(name, style = panelText(15, FontWeight.Medium), maxLines = 1)
            if (on) PanelIcon(R.drawable.ic_panel_check, 16)
        }
    }
}

/** Fill, white outline and scale for the selected item. The scale is read at draw time only. */
@Composable
private fun Selectable(
    selected: Boolean,
    shape: RoundedCornerShape,
    modifier: Modifier,
    fill: Color,
    scaleOnSelect: Boolean = true,
    content: @Composable () -> Unit,
) {
    val scale by animateFloatAsState(if (selected && scaleOnSelect) SELECTED_SCALE else 1f, tween(SELECT_MS), label = "scale")
    val outline by animateFloatAsState(if (selected) 1f else 0f, tween(SELECT_MS), label = "outline")
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }.background(fill, shape)
            .border(2.dp, Color.White.copy(alpha = outline), shape),
        contentAlignment = Alignment.CenterStart,
    ) {
        content()
    }
}

@Composable
private fun PanelIcon(
    @DrawableRes id: Int,
    size: Int,
    modifier: Modifier = Modifier,
) {
    Image(
        painter = painterResource(id),
        contentDescription = null,
        modifier = modifier.size(size.dp),
        contentScale = ContentScale.Fit,
        colorFilter = ColorFilter.tint(Color.White),
    )
}

private fun panelText(
    sizeSp: Int,
    weight: FontWeight,
    alpha: Float = 1f,
) = TextStyle(
    fontFamily = PanelFont,
    fontWeight = weight,
    fontSize = sizeSp.sp,
    color = Color.White.copy(alpha = alpha),
)

@Preview(widthDp = 960, heightDp = 540, backgroundColor = 0xFF3A5F7A, showBackground = true)
@Composable
private fun PanelPreview() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        PanelSheetContent(
            state =
                PanelState(
                    open = true,
                    selection = PanelSelection(PanelLayout.ROW_PHOTOS, 1),
                    photoIds = listOf("bing", "chromecast", "commons", "earth_view", "nasa"),
                    sourcesOn = setOf(PanelSource.APPLE, PanelSource.Photo("bing"), PanelSource.Photo("nasa")),
                    sourceInfo =
                        mapOf(
                            PanelSource.APPLE to SourceInfo(139),
                            PanelSource.AMAZON to SourceInfo(null, available = false),
                            PanelSource.Photo("bing") to SourceInfo(15),
                            PanelSource.Photo("chromecast") to SourceInfo(5),
                            PanelSource.Photo("commons") to SourceInfo(15),
                            PanelSource.Photo("earth_view") to SourceInfo(10),
                            PanelSource.Photo("nasa") to SourceInfo(5),
                        ),
                    message = PanelState.MSG_ONE_SOURCE,
                ),
            nowPlaying = "Liwa Oasis, United Arab Emirates",
        )
    }
}
