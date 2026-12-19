package com.neilturner.aerialviews.myrpi.panel

import com.neilturner.aerialviews.myrpi.mix.FilterCounts
import com.neilturner.aerialviews.myrpi.mix.MixFilters
import com.neilturner.aerialviews.myrpi.mix.MixFilters.Filter
import com.neilturner.aerialviews.myrpi.mix.MixScenes
import com.neilturner.aerialviews.myrpi.photos.PiPhotoScenes

/**
 * The Filters sheet: a tab row of the seven chips, and under the focused chip a Videos row (its tags) and a
 * Photos grid (its subjects, five a row). Rows are numbered as in [PanelState.filterSel]: 0 the tabs, 1 the
 * videos, 2 and 3 the photo rows. A row a chip has nothing for is empty and focus skips it. Pure, so the
 * moves and the texts are tested without a screen.
 */
object FilterSheetLayout {
    const val ROW_TABS = 0
    const val ROW_VIDEOS = 1
    const val ROW_PHOTOS = 2
    const val PHOTO_COLS = 5
    private const val ROWS = 4

    enum class Dir { UP, DOWN, LEFT, RIGHT }

    /** A position and, after a vertical move, the column to aim for in the next one (in photo columns; null = none yet). */
    data class Place(
        val sel: PanelSelection,
        val wantCol: Int? = null,
    )

    val tabs = PanelSelection(ROW_TABS, 0)

    fun videoRow(chip: PanelScene): List<Filter.Tag> = MixFilters.filtersOf(chip).filterIsInstance<Filter.Tag>()

    fun photoRows(chip: PanelScene): List<List<Filter.Subject>> =
        MixFilters
            .filtersOf(chip)
            .filterIsInstance<Filter.Subject>()
            .chunked(PHOTO_COLS)

    /** Cards of [row] (1 to 3); the tab row has none. */
    fun cards(
        chip: PanelScene,
        row: Int,
    ): List<Filter> =
        when (row) {
            ROW_VIDEOS -> videoRow(chip)
            else -> photoRows(chip).getOrNull(row - ROW_PHOTOS).orEmpty()
        }

    fun filterAt(
        chip: PanelScene,
        sel: PanelSelection,
    ): Filter? = cards(chip, sel.row).getOrNull(sel.col)

    /** The first card of the first row that has any; null if the chip has no filters. */
    fun firstCard(chip: PanelScene): PanelSelection? =
        (ROW_VIDEOS until ROWS).firstOrNull { cards(chip, it).isNotEmpty() }?.let { PanelSelection(it, 0) }

    /** [sel] if it is a card of [chip], else its first card, else the tabs. */
    fun valid(
        chip: PanelScene,
        sel: PanelSelection,
    ): PanelSelection = if (sel.row == ROW_TABS || filterAt(chip, sel) != null) sel else firstCard(chip) ?: tabs

    private fun wantOf(sel: PanelSelection) = if (sel.row == ROW_VIDEOS) sel.col * 2 else sel.col

    /** Video column v sits over photo column 2v, and photo column c under video column round(c / 2), clamped. */
    private fun colFor(
        row: Int,
        want: Int,
        size: Int,
    ): Int = (if (row == ROW_VIDEOS) (want + 1) / 2 else want).coerceIn(0, size - 1)

    /**
     * One Up, Down, Left or Right from [place], on the cards of [chip]. Left and Right stop at the row's ends and forget the
     * wanted column; Up and Down skip empty rows, snap to the column that is nearest by x, and remember where they came
     * from so Down then Up lands home. Up from the first row goes to the tabs; the tabs themselves are the reducer's.
     */
    fun move(
        chip: PanelScene,
        place: Place,
        dir: Dir,
    ): Place {
        val sel = place.sel
        if (sel.row == ROW_TABS) return if (dir == Dir.DOWN) Place(firstCard(chip) ?: sel) else place
        val size = cards(chip, sel.row).size
        return when (dir) {
            Dir.LEFT, Dir.RIGHT -> {
                val col = (sel.col + if (dir == Dir.LEFT) -1 else 1).coerceIn(0, size - 1)
                Place(PanelSelection(sel.row, col))
            }

            Dir.UP, Dir.DOWN -> {
                val step = if (dir == Dir.UP) -1 else 1
                var row = sel.row + step
                while (row in ROW_VIDEOS until ROWS && cards(chip, row).isEmpty()) row += step
                when {
                    row !in ROW_VIDEOS until ROWS -> {
                        if (dir == Dir.UP) Place(tabs) else place
                    }

                    else -> {
                        val want = place.wantCol ?: wantOf(sel)
                        Place(PanelSelection(row, colFor(row, want, cards(chip, row).size)), want)
                    }
                }
            }
        }
    }

    // --- Texts ---

    /** One line under a card's name; [dim] draws it faint, [link] adds the link glyph (a filter shared with another chip). */
    data class Line(
        val text: String,
        val dim: Boolean = false,
        val link: Boolean = false,
    )

    private fun sourceName(
        source: PanelSource,
        short: Boolean,
    ) = when (source) {
        PanelSource.APPLE -> "Apple"
        PanelSource.AMAZON -> "Amazon"
        else -> if (short) "Co" else "Community"
    }

    private const val DOT = " \u00b7 "

    /**
     * A video tag's line: the sources that are on and know it, each with its count when known ("Apple 14 · Community 3"),
     * names only while counts are unknown. If every source that knows it is off: "Amazon is off".
     */
    fun tagLine(
        tag: Filter.Tag,
        sourcesOn: Set<PanelSource>,
        counts: FilterCounts,
    ): Line {
        val known = MixFilters.sourcesOf(tag)
        val on = known.filter { it in sourcesOn }
        if (on.isEmpty()) {
            return Line(known.joinToString(DOT) { sourceName(it, false) } + if (known.size == 1) " is off" else " are off", dim = true)
        }
        val short = on.size > 2
        val perSource = counts.tags[tag.value].orEmpty()
        return Line(
            on.joinToString(DOT) { source ->
                val name = sourceName(source, short)
                perSource[source]?.let { "$name $it" } ?: name
            },
        )
    }

    /** A photo subject's line: "23 photos", "17 · also Beach" for Coast, "Not available" when the Pi can't be reached. */
    fun subjectLine(
        subject: Filter.Subject,
        chip: PanelScene,
        counts: FilterCounts,
        available: Boolean,
    ): Line {
        if (!available) return Line(PanelState.MSG_NOT_AVAILABLE, dim = true)
        val also = MixFilters.sharedWith(subject, chip).map { PiPhotoScenes.chipLabel(MixScenes.name(it)) }
        val n = counts.subjects?.let { it[subject.key] ?: 0 }
        val unit = if (n == 1) "1 photo" else "$n photos"
        val parts =
            listOfNotNull(
                n?.let { if (also.isEmpty()) unit else it.toString() },
                also.takeIf { it.isNotEmpty() }?.let { "also " + it.joinToString(", ") },
            )
        return Line(parts.joinToString(DOT).ifEmpty { "Loading" }, link = also.isNotEmpty())
    }

    fun chipName(chip: PanelScene) = PiPhotoScenes.chipLabel(MixScenes.name(chip))

    fun emptyVideos(chip: PanelScene) = "No video tags: ${chipName(chip)} is photos only"

    fun emptyPhotos(chip: PanelScene) = "No photos in ${chipName(chip)}"

    /** The top line's left: "Nature · 9 of 12 on". */
    fun summary(
        chip: PanelScene,
        choice: MixFilters.Choice,
    ): String {
        val filters = MixFilters.filtersOf(chip)
        return "${chipName(chip)}$DOT${filters.count { MixFilters.on(choice, it) }} of ${filters.size} on"
    }

    /** The top line's right: what each source has now, "Apple 98 · Amazon 40 · Community 12 · Photos 50"; unknown counts are left out. */
    fun totals(info: Map<PanelSource, SourceInfo>): String =
        buildList {
            for (v in PanelSource.videos) info[v]?.count?.let { add("${sourceName(v, false)} $it") }
            info[PanelSource.PhotosPlaceholder]?.takeIf { it.available }?.count?.let { add("Photos $it") }
        }.joinToString(DOT)
}
