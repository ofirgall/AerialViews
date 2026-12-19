package com.neilturner.aerialviews.myrpi.panel

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import com.neilturner.aerialviews.myrpi.description.DescriptionText
import com.neilturner.aerialviews.myrpi.description.InfoLook
import com.neilturner.aerialviews.myrpi.mix.MixFilters
import com.neilturner.aerialviews.myrpi.music.NowPlaying
import com.neilturner.aerialviews.myrpi.photos.PiPhotoSources
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

internal val PanelFont =
    FontFamily(
        Font(R.font.googlesans_regular, FontWeight.Normal),
        Font(R.font.googlesans_medium, FontWeight.Medium),
        Font(R.font.googlesans_semibold, FontWeight.SemiBold),
    )

internal val OnFill = Color.White.copy(alpha = 0.20f)
internal val OffFill = Color.White.copy(alpha = 0.07f)
internal const val OFF_CONTENT_ALPHA = 0.45f
private const val SELECTED_SCALE = 1.06f
internal const val SELECT_MS = 120
private const val ENTER_MS = 250
private const val EXIT_MS = 200
private val CARD_WIDTH = 200.dp

/**
 * The panel as the ComposeView draws it: two surfaces, the bar (with Sources under it) and the right
 * side panel (Settings), of which at most one is on screen. Each slides with a `graphicsLayer`
 * translation only, read in the draw phase: the bar down and away, the side panel out to the right.
 * A surface that has to enter waits until the other has left. [onClosed] is called when nothing is
 * shown any more, so the host can hide the view completely.
 */
@Composable
fun PanelOverlay(
    state: StateFlow<PanelState>,
    nowPlaying: StateFlow<DescriptionText>,
    music: StateFlow<NowPlaying?>,
    onClosed: () -> Unit,
) {
    val wanted by remember(state) {
        state.map { Wanted(it.open && it.surface == PanelSurface.BAR, it.open && it.surface == PanelSurface.SIDE) }.distinctUntilChanged()
    }.collectAsState(state.value.let { Wanted(it.open && it.surface == PanelSurface.BAR, it.open && it.surface == PanelSurface.SIDE) })
    val bar = remember { Slide() }
    val side = remember { Slide() }
    SlideEffect(bar, wanted.bar, side)
    SlideEffect(side, wanted.side, bar)
    LaunchedEffect(bar, side) {
        snapshotFlow { !bar.shown && !side.shown && !wanted.bar && !wanted.side }.collect { if (it) onClosed() }
    }
    Box(Modifier.fillMaxSize()) {
        if (bar.shown) {
            Box(
                Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = bar.fraction.value * size.height },
            ) {
                PanelBar(state, nowPlaying, music)
            }
        }
        if (side.shown) {
            Box(
                Modifier.align(Alignment.CenterEnd).graphicsLayer { translationX = side.fraction.value * size.width },
            ) {
                SettingsPanel(state)
            }
        }
    }
}

private data class Wanted(
    val bar: Boolean,
    val side: Boolean,
)

/** One surface's slide: [fraction] 0 is in place and 1 is off screen; [shown] is false once it has left (so it isn't composed). */
private class Slide {
    val fraction = Animatable(1f)
    var shown by mutableStateOf(false)
}

@Composable
private fun SlideEffect(
    slide: Slide,
    visible: Boolean,
    other: Slide,
) {
    LaunchedEffect(visible) {
        if (visible) {
            snapshotFlow { !other.shown }.first { it }
            slide.shown = true
            slide.fraction.animateTo(0f, tween(ENTER_MS))
        } else {
            slide.fraction.animateTo(1f, tween(EXIT_MS))
            slide.shown = false
        }
    }
}

/** The state as drawn: key presses only change the timing fields, which are blanked so they don't recompose the panel. */
@Composable
internal fun StateFlow<PanelState>.collectDrawn(): State<PanelState> {
    val flow = this
    return remember(
        flow,
    ) {
        flow
            .map {
                it.copy(
                    lastInputAt = 0L,
                    lastStepAt = null,
                    holdStartAt = null,
                    lastMoveAt = null,
                    resume = null,
                )
            }.distinctUntilChanged()
    }.collectAsState(flow.value)
}

/** The bar's info block: title, description, then source and scene on one line. Empty parts take no room. */
@Composable
private fun NowPlayingInfo(
    text: DescriptionText,
    music: NowPlaying?,
) {
    val musicLine = music?.barLine
    if (text.isEmpty && musicLine == null) return
    Column(Modifier.widthIn(max = 640.dp).padding(bottom = 16.dp)) {
        if (text.title.isNotEmpty()) {
            Text(text.title, style = panelText(26, FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (text.description.isNotEmpty()) {
            Text(
                text.description,
                modifier = Modifier.padding(top = 4.dp),
                style = panelText(16, FontWeight.Normal, 0.88f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val sourceLine = listOf(text.source, text.scene).filter { it.isNotEmpty() }.joinToString(InfoLook.SEPARATOR)
        if (sourceLine.isNotEmpty()) {
            Text(
                sourceLine,
                modifier = Modifier.padding(top = 6.dp),
                style = panelText(13, FontWeight.Medium, 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // What a Sonos speaker plays, under the source and scene
        if (musicLine != null) {
            Text(
                musicLine,
                modifier = Modifier.padding(top = 4.dp),
                style = panelText(14, FontWeight.Medium, 0.7f),
            )
        }
    }
}

@Composable
private fun PanelBar(
    stateFlow: StateFlow<PanelState>,
    nowPlayingFlow: StateFlow<DescriptionText>,
    musicFlow: StateFlow<NowPlaying?>,
) {
    val state by stateFlow.collectDrawn()
    val nowPlaying by nowPlayingFlow.collectAsState()
    val music by musicFlow.collectAsState()
    PanelSheetContent(state, nowPlaying, music)
}

@Composable
internal fun PanelSheetContent(
    state: PanelState,
    nowPlaying: DescriptionText,
    music: NowPlaying? = null,
) {
    val sel = state.selection
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (state.page != PanelPage.SOURCES) Modifier else Modifier.fillMaxHeight(0.74f))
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
        // On the bar, everything about what's playing sits above the buttons: the title, the
        // description and the source and scene, whatever lines are hidden on the playback itself
        val onBar = state.page != PanelPage.SOURCES
        if (onBar) NowPlayingInfo(nowPlaying, music)
        // Top line: the buttons, and on Sources what's playing beside them
        Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (onBar) "" else nowPlaying.title,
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

                            PanelButton.SOURCES -> {
                                Triple(R.drawable.ic_panel_photo, "Sources", true)
                            }

                            PanelButton.SETTINGS -> {
                                Triple(R.drawable.ic_panel_description, "Settings", true)
                            }

                            PanelButton.GOOGLE_SCREENSAVER -> {
                                if (state.defaultSaverAvailable) {
                                    Triple(R.drawable.ic_panel_space, "Google screensaver", true)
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
            PanelPage.BAR -> Unit

            PanelPage.SOURCES -> SourcesPage(state)

            // Settings is the side panel; the bar is sliding out
            PanelPage.SETTINGS_LIST, PanelPage.SETTINGS_PAGE, PanelPage.FILTERS -> Unit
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

    CardRow(state, PanelLayout.videoSources, PanelLayout.ROW_VIDEOS) {
        FiltersCard(selected = sel.row == PanelLayout.ROW_VIDEOS && sel.col == PanelLayout.COL_FILTERS)
    }
    Spacer(Modifier.height(16.dp))

    CardRow(state, state.photoCards, PanelLayout.ROW_PHOTOS)
    Spacer(Modifier.height(16.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((i, scene) in PanelLayout.scenes.withIndex()) {
            SceneChip(
                scene = scene,
                chip = state.chipState(scene),
                selected = sel.row == PanelLayout.ROW_SCENES && sel.col == i,
            )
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
    trailing: @Composable () -> Unit = {},
) {
    val selectedCol = if (state.selection.row == row) state.selection.col else -1
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        val gap = 16.dp
        val width = minOf(CARD_WIDTH, (maxWidth - gap * (cards.size - 1)) / cards.size)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            cards.forEachIndexed { i, source ->
                SourceCard(
                    source = source,
                    on = source in state.sourcesOn,
                    info = state.info(source),
                    selected = i == selectedCol,
                    width = width,
                )
            }
            Spacer(Modifier.weight(1f))
            trailing()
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
    chip: MixFilters.ChipState,
    selected: Boolean,
) {
    val on = chip != MixFilters.ChipState.OFF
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
        modifier = Modifier.height(40.dp).semantics { stateDescription = chip.word },
        fill = if (on) OnFill else OffFill,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp).fillMaxHeight().alpha(if (on) 1f else OFF_CONTENT_ALPHA),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            PanelIcon(icon, 20)
            Text(name, style = panelText(15, FontWeight.Medium), maxLines = 1)
            when (chip) {
                MixFilters.ChipState.ON -> PanelIcon(R.drawable.ic_panel_check, 16)

                // Partly: a dash where the check would be
                MixFilters.ChipState.PARTLY -> PartlyDash()

                MixFilters.ChipState.OFF -> Unit
            }
        }
    }
}

/** The last item of the video row, at its right end: a button, not a source, so no check and a "›" to say it opens a page. */
@Composable
private fun FiltersCard(selected: Boolean) {
    Selectable(
        selected = selected,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.width(CARD_WIDTH + 40.dp).height(84.dp),
        fill = OffFill,
    ) {
        Row(
            Modifier.fillMaxSize().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PanelIcon(R.drawable.ic_panel_tune, 30)
            Column {
                Text("Advanced filters", style = panelText(17, FontWeight.SemiBold), maxLines = 1)
                Text("Tags and photo subjects \u203A", style = panelText(13, FontWeight.Normal, 0.75f), maxLines = 1)
            }
        }
    }
}

/** The mark of a chip with only some of its filters on: a short bar in the check's 16 dp slot. */
@Composable
private fun PartlyDash() {
    Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(width = 10.dp, height = 2.5.dp).background(Color.White, RoundedCornerShape(2.dp)))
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
internal fun PanelIcon(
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

internal fun panelText(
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
            nowPlaying =
                DescriptionText(
                    title = "Liwa Oasis, United Arab Emirates",
                    description = "Rolling dunes at the edge of the Empty Quarter",
                    source = "Apple",
                    scene = "Aerial",
                ),
        )
    }
}
