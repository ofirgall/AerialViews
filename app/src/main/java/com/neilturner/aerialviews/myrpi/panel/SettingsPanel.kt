package com.neilturner.aerialviews.myrpi.panel

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neilturner.aerialviews.myrpi.appearance.AppearanceSettings
import com.neilturner.aerialviews.myrpi.mix.MixFilters
import com.neilturner.aerialviews.myrpi.mix.MixScenes
import com.neilturner.aerialviews.myrpi.photos.PiPhotoScenes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.neilturner.aerialviews.myrpi.description.Preview as PreviewMode

private val PANEL_WIDTH = PreviewMode.SIDE_PANEL_DP.dp
private val FEATHER = 16.dp
private val PANEL_COLOR = Color.Black.copy(alpha = 0.84f)
private val ROW_HEIGHT = 52.dp
private val LIST_ROW_HEIGHT = 56.dp
private val ROW_SHAPE = 10.dp
private val TRACK_WIDTH = 256.dp
private val TRACK_HEIGHT = 4.dp
private val THUMB = 10.dp
private val THUMB_FOCUSED = 16.dp

/** A slider with more stops than this draws only its two end ticks. */
internal const val MAX_DOT_TICKS = 12

private const val SLIDE_MS = 120

/** Longest total of option labels that still sits beside a choice row's label; longer ones go under it. */
private const val INLINE_OPTION_CHARS = 24

/** The right side panel: 320 dp wide and full height, flat, with a feathered left edge. Collects the state itself. */
@Composable
internal fun SettingsPanel(stateFlow: StateFlow<PanelState>) {
    val state by stateFlow.collectDrawn()
    SettingsPanelContent(state)
}

@Composable
internal fun SettingsPanelContent(state: PanelState) {
    val onFilters = state.page == PanelPage.FILTERS
    val onPage = state.page == PanelPage.SETTINGS_PAGE || onFilters
    val title = if (onPage) state.openCategory.title else "Settings"
    Column(
        Modifier
            .width(PANEL_WIDTH)
            .fillMaxHeight()
            .drawBehind {
                val feather = FEATHER.toPx()
                drawRect(
                    Brush.horizontalGradient(
                        0f to Color.Transparent,
                        feather / size.width to PANEL_COLOR,
                        1f to PANEL_COLOR,
                    ),
                )
            }.padding(start = FEATHER + 8.dp, end = 16.dp, top = 28.dp, bottom = 16.dp),
    ) {
        // The breadcrumb line is always there, so the title doesn't move between the list and a page
        Text(
            if (onFilters) {
                "\u2039 Sources"
            } else if (onPage) {
                "\u2039 Settings"
            } else {
                ""
            },
            modifier = Modifier.height(18.dp),
            style = panelText(13, FontWeight.Normal, 0.7f),
            maxLines = 1,
        )
        Text(title, modifier = Modifier.height(28.dp), style = panelText(20, FontWeight.SemiBold), maxLines = 1)
        Spacer(Modifier.height(12.dp))
        if (onFilters) {
            FilterPage(state, Modifier.weight(1f))
            Spacer(Modifier.height(8.dp))
        } else {
            if (onPage) CategoryPage(state) else CategoryList(state)
            Spacer(Modifier.weight(1f))
        }
        Text(SettingsHints.of(state), style = panelText(13, FontWeight.Normal, 0.6f), maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CategoryList(state: PanelState) {
    for ((i, category) in AppearanceSettings.categories.withIndex()) {
        CategoryRow(category.title, state.summary(category), state.category == i)
    }
}

@Composable
private fun CategoryRow(
    title: String,
    summary: String,
    focused: Boolean,
) {
    FocusFrame(focused, Modifier.fillMaxWidth().height(LIST_ROW_HEIGHT)) {
        Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.Center) {
            Text(title, style = panelText(16, FontWeight.SemiBold), maxLines = 1)
            Text(summary, style = panelText(14, FontWeight.Normal, 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The category's rows, each drawn from primitives so a row whose values didn't change is skipped. */
@Composable
private fun CategoryPage(state: PanelState) {
    for ((i, setting) in state.categoryRows.withIndex()) {
        val focused = state.settingsRow == i
        val dim = state.dimmed(setting)
        when (setting) {
            is AppearanceSettings.Stepped -> {
                val current = state.stepped(setting)
                if (setting.control == AppearanceSettings.Control.SLIDER) {
                    SliderRow(
                        label = setting.label,
                        value = setting.label(current),
                        index = setting.index(current),
                        count = setting.choices.size,
                        hollowFirst = setting.choices.first().label == "Off",
                        infinityLast = setting === AppearanceSettings.VIDEO_LIMIT,
                        focused = focused,
                        dim = dim,
                    )
                } else {
                    val options = remember(setting) { Options(setting.choices.map { it.label }) }
                    ChoiceRow(setting.label, options, setting.index(current), focused, dim)
                }
            }

            is AppearanceSettings.Toggle -> {
                SwitchRow(setting.label, state.toggled(setting), focused, dim)
            }

            is AppearanceSettings.Action -> {
                ActionRow(setting.label, setting.actionText, focused)
            }

            // Drawn by FilterPage, never here
            else -> {
                Unit
            }
        }
    }
}

/**
 * The Advanced filters page: the one page that scrolls. Each chip's name is a heading over its rows;
 * [FilterPageLayout] says how far to scroll so the focused row, and its heading when it is the group's
 * first, stay in view.
 */
@Composable
private fun FilterPage(
    state: PanelState,
    modifier: Modifier,
) {
    val rows = remember { AppearanceSettings.filtersPage.settings.filterIsInstance<MixFilters.Row>() }
    val entries = remember(rows) { FilterPageLayout.entries(rows) }
    val choice = state.filters
    BoxWithConstraints(modifier.fillMaxWidth().clipToBounds()) {
        var top by remember { mutableFloatStateOf(0f) }
        val target = FilterPageLayout.top(entries, state.settingsRow, top, maxHeight.value)
        SideEffect { top = target }
        val shown by animateDpAsState(target.dp, tween(SELECT_MS), label = "filterScroll")
        Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).offset(y = -shown)) {
            for (entry in entries) {
                when (entry) {
                    is FilterPageLayout.Entry.Heading -> {
                        Text(
                            PiPhotoScenes.chipLabel(MixScenes.name(entry.chip)),
                            modifier = Modifier.height(FilterPageLayout.HEADING_DP.dp).padding(start = 12.dp, top = 10.dp),
                            style = panelText(13, FontWeight.SemiBold, 0.7f),
                            maxLines = 1,
                        )
                    }

                    is FilterPageLayout.Entry.Item -> {
                        val row = rows[entry.index]
                        FilterRow(
                            label = MixFilters.label(row.filter),
                            affects = MixFilters.affects(row.filter),
                            on = MixFilters.on(choice, row.filter),
                            focused = state.settingsRow == entry.index,
                        )
                    }
                }
            }
        }
    }
}

/** A switch row with the sources it affects on a second, small line. */
@Composable
private fun FilterRow(
    label: String,
    affects: String,
    on: Boolean,
    focused: Boolean,
) {
    FocusFrame(focused, Modifier.fillMaxWidth().height(FilterPageLayout.ROW_DP.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = panelText(16, FontWeight.Medium), maxLines = 1)
                Text(affects, style = panelText(12, FontWeight.Normal, 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SwitchKnob(on)
        }
    }
}

/** A list of labels the compiler can trust not to change, so a [ChoiceRow] with the same options is skipped. */
@Immutable
internal class Options(
    val labels: List<String>,
)

/** The focused row's fill and 2 dp white outline, fading over 120 ms; the fade is read at draw time only. No scaling. */
@Composable
private fun FocusFrame(
    focused: Boolean,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val amount = animateFloatAsState(if (focused) 1f else 0f, tween(SELECT_MS), label = "focus")
    Box(
        modifier.drawBehind {
            val a = amount.value
            if (a > 0f) {
                val radius = CornerRadius(ROW_SHAPE.toPx())
                drawRoundRect(OnFill.copy(alpha = OnFill.alpha * a), cornerRadius = radius)
                val inset = 1.dp.toPx()
                drawRoundRect(
                    Color.White.copy(alpha = a),
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - 2 * inset, size.height - 2 * inset),
                    cornerRadius = radius,
                    style = Stroke(2.dp.toPx()),
                )
            }
        },
        contentAlignment = Alignment.CenterStart,
    ) {
        content()
    }
}

private fun Modifier.dimmed(dim: Boolean) = if (dim) alpha(OFF_CONTENT_ALPHA) else this

@Composable
internal fun SliderRow(
    label: String,
    value: String,
    index: Int,
    count: Int,
    hollowFirst: Boolean,
    infinityLast: Boolean,
    focused: Boolean,
    dim: Boolean,
) {
    // One animated position per slider; it is read only inside drawBehind, so a step redraws and never recomposes
    val position = remember { Animatable(index.toFloat()) }
    LaunchedEffect(index) { position.animateTo(index.toFloat(), tween(SLIDE_MS)) }
    FocusFrame(focused, Modifier.fillMaxWidth().height(ROW_HEIGHT)) {
        Column(Modifier.padding(horizontal = 12.dp).dimmed(dim), verticalArrangement = Arrangement.Center) {
            Row(Modifier.fillMaxWidth().height(22.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, modifier = Modifier.weight(1f), style = panelText(16, FontWeight.Medium), maxLines = 1)
                Text(value, style = panelText(16, FontWeight.SemiBold), maxLines = 1)
            }
            Box(Modifier.width(TRACK_WIDTH).height(22.dp)) {
                Box(
                    Modifier.fillMaxSize().drawBehind {
                        val thumbRadius = (if (focused) THUMB_FOCUSED else THUMB).toPx() / 2
                        val margin = THUMB_FOCUSED.toPx() / 2
                        val span = size.width - 2 * margin
                        val steps = (count - 1).coerceAtLeast(1)
                        val centerY = 8.dp.toPx()
                        val thumbX = margin + position.value / steps * span
                        val track = TRACK_HEIGHT.toPx()
                        val round = CornerRadius(track / 2)
                        drawRoundRect(
                            Color.White.copy(alpha = 0.25f),
                            Offset(0f, centerY - track / 2),
                            Size(size.width, track),
                            round,
                        )
                        drawRoundRect(
                            Color.White.copy(alpha = 0.9f),
                            Offset(0f, centerY - track / 2),
                            Size(thumbX, track),
                            round,
                        )
                        // A long slider draws only its two ends; a short one a dot per stop
                        val ticks = if (count > MAX_DOT_TICKS) listOf(0, count - 1) else (0 until count).toList()
                        for (i in ticks) {
                            val x = margin + i.toFloat() / steps * span
                            val filled = x <= thumbX
                            if (i == 0 && hollowFirst) {
                                drawCircle(
                                    if (filled) Color.Black.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.7f),
                                    radius = 3.dp.toPx(),
                                    center = Offset(x, centerY),
                                    style = Stroke(1.5.dp.toPx()),
                                )
                            } else {
                                drawCircle(
                                    if (filled) Color.Black.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.6f),
                                    radius = 1.dp.toPx(),
                                    center = Offset(x, centerY),
                                )
                            }
                        }
                        if (focused) {
                            drawCircle(
                                Color.White.copy(alpha = 0.35f),
                                thumbRadius + 3.dp.toPx(),
                                Offset(thumbX, centerY),
                                style = Stroke(2.dp.toPx()),
                            )
                        }
                        drawCircle(Color.White, thumbRadius, Offset(thumbX, centerY))
                        if (hollowFirst && index == 0) {
                            drawCircle(Color.Black.copy(alpha = 0.7f), thumbRadius * 0.45f, Offset(thumbX, centerY))
                        }
                    },
                )
                if (infinityLast) {
                    Text(
                        "\u221E",
                        modifier = Modifier.width(16.dp).align(Alignment.BottomStart).offset(x = TRACK_WIDTH - THUMB_FOCUSED / 2 - 8.dp),
                        style = panelText(11, FontWeight.Medium, 0.7f).copy(lineHeight = 11.sp, textAlign = TextAlign.Center),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ChoiceRow(
    label: String,
    options: Options,
    index: Int,
    focused: Boolean,
    dim: Boolean,
) {
    // Beside the label only when there is room for both: at most three short options
    val inline = options.labels.size <= 3 && options.labels.sumOf { it.length } <= INLINE_OPTION_CHARS
    FocusFrame(focused, Modifier.fillMaxWidth().height(ROW_HEIGHT)) {
        if (inline) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).dimmed(dim), verticalAlignment = Alignment.CenterVertically) {
                Text(label, modifier = Modifier.weight(1f), style = panelText(16, FontWeight.Medium), maxLines = 1)
                Segments(options, index, stretch = false, Modifier)
            }
        } else {
            Column(Modifier.padding(horizontal = 12.dp).dimmed(dim), verticalArrangement = Arrangement.Center) {
                Text(label, modifier = Modifier.height(22.dp), style = panelText(16, FontWeight.Medium), maxLines = 1)
                Segments(options, index, stretch = true, Modifier.width(TRACK_WIDTH))
            }
        }
    }
}

/** The options side by side, the current one filled. */
@Composable
private fun Segments(
    options: Options,
    index: Int,
    stretch: Boolean,
    modifier: Modifier,
) {
    Row(modifier.height(24.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for ((i, text) in options.labels.withIndex()) {
            val on = i == index
            val segment = if (stretch) Modifier.weight(1f) else Modifier
            Box(
                segment
                    .fillMaxHeight()
                    .drawBehind {
                        drawRoundRect(
                            if (on) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.12f),
                            cornerRadius = CornerRadius(6.dp.toPx()),
                        )
                    }.padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text,
                    style =
                        panelText(
                            13,
                            FontWeight.Medium,
                            if (on) 1f else 0.75f,
                        ).copy(color = if (on) Color.Black else Color.White.copy(alpha = 0.75f)),
                    maxLines = 1,
                )
            }
        }
    }
}

/** A row that does something: its name, and a button-like pill with what OK does. */
@Composable
internal fun ActionRow(
    label: String,
    actionText: String,
    focused: Boolean,
) {
    FocusFrame(focused, Modifier.fillMaxWidth().height(ROW_HEIGHT)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), style = panelText(16, FontWeight.Medium), maxLines = 1)
            Box(
                Modifier
                    .height(24.dp)
                    .drawBehind {
                        drawRoundRect(
                            Color.White.copy(alpha = if (focused) 0.9f else 0.25f),
                            cornerRadius = CornerRadius(size.height / 2),
                        )
                    }.padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    actionText,
                    style = panelText(13, FontWeight.Medium).copy(color = if (focused) Color.Black else Color.White),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun SwitchRow(
    label: String,
    on: Boolean,
    focused: Boolean,
    dim: Boolean,
) {
    FocusFrame(focused, Modifier.fillMaxWidth().height(ROW_HEIGHT)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).dimmed(dim), verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), style = panelText(16, FontWeight.Medium), maxLines = 1)
            SwitchKnob(on)
        }
    }
}

@Composable
private fun SwitchKnob(on: Boolean) {
    Box(
        Modifier.size(width = 40.dp, height = 22.dp).drawBehind {
            drawRoundRect(
                if (on) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.25f),
                cornerRadius = CornerRadius(size.height / 2),
            )
            val pad = 3.dp.toPx()
            val r = size.height / 2 - pad
            drawCircle(
                if (on) Color.Black.copy(alpha = 0.85f) else Color.White,
                r,
                Offset(if (on) size.width - pad - r else pad + r, size.height / 2),
            )
        },
    )
}

private fun previewState(
    page: PanelPage,
    category: Int,
    row: Int = 0,
    appearance: Map<String, String> = emptyMap(),
) = PanelState(open = true, page = page, category = category, rowMemory = mapOf(category to row), appearance = appearance)

@Preview(widthDp = 960, heightDp = 540, backgroundColor = 0xFFE8E2D0, showBackground = true)
@Composable
private fun SettingsListPreview() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        SettingsPanelContent(previewState(PanelPage.SETTINGS_LIST, 1))
    }
}

@Preview(widthDp = 960, heightDp = 540, backgroundColor = 0xFFE8E2D0, showBackground = true)
@Composable
private fun SettingsInfoPagePreview() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        SettingsPanelContent(
            previewState(
                PanelPage.SETTINGS_PAGE,
                0,
                1,
                mapOf(
                    "description_title_size" to "off",
                    "description_opacity" to "70",
                ),
            ),
        )
    }
}

@Preview(widthDp = 960, heightDp = 540, backgroundColor = 0xFFE8E2D0, showBackground = true)
@Composable
private fun SettingsTimingPagePreview() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        SettingsPanelContent(previewState(PanelPage.SETTINGS_PAGE, 3, 1))
    }
}
