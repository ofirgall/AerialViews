package com.neilturner.aerialviews.myrpi.panel

import com.neilturner.aerialviews.myrpi.mix.MixFilters

/**
 * The Advanced filters page: a heading (the chip's name) before the first row of each chip, then
 * the rows. Pure, so the scrolling is tested without a screen. Heights are in dp.
 */
object FilterPageLayout {
    const val HEADING_DP = 32f
    const val ROW_DP = 56f

    sealed interface Entry {
        val heightDp: Float

        data class Heading(
            val chip: PanelScene,
        ) : Entry {
            override val heightDp get() = HEADING_DP
        }

        /** Row [index] of the category's rows. */
        data class Item(
            val index: Int,
        ) : Entry {
            override val heightDp get() = ROW_DP
        }
    }

    fun entries(rows: List<MixFilters.Row>): List<Entry> {
        val out = mutableListOf<Entry>()
        for ((i, row) in rows.withIndex()) {
            if (i == 0 || rows[i - 1].chip != row.chip) out += Entry.Heading(row.chip)
            out += Entry.Item(i)
        }
        return out
    }

    /**
     * How far (dp) the list is scrolled so row [focus] shows fully, with its heading if it is the first
     * under it, moving as little as possible from [current]. [viewport] is the height of the window.
     */
    fun top(
        entries: List<Entry>,
        focus: Int,
        current: Float,
        viewport: Float,
    ): Float {
        val at = entries.indexOfFirst { it is Entry.Item && it.index == focus }
        if (at < 0) return 0f

        fun offset(i: Int) = entries.take(i).sumOf { it.heightDp.toDouble() }.toFloat()
        val end = offset(at) + entries[at].heightDp
        val start = if (at > 0 && entries[at - 1] is Entry.Heading) offset(at - 1) else offset(at)
        val total = offset(entries.size)
        val wanted =
            when {
                start < current -> start
                end > current + viewport -> end - viewport
                else -> current
            }
        // The start of the group always wins over the bottom edge, if both cannot show
        return wanted.coerceAtMost(start).coerceIn(0f, (total - viewport).coerceAtLeast(0f)).coerceAtLeast(0f)
    }
}
