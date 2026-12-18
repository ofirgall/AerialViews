package com.neilturner.aerialviews.myrpi.music

import android.graphics.Bitmap

/** What a followed speaker is playing. [art] is about 128 px, or null when there is none. */
data class NowPlaying(
    val title: String,
    val artist: String,
    val art: Bitmap?,
) {
    /** "Title · Artist", whichever parts exist. */
    val line: String get() = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" \u00b7 ")

    /** The panel bar's line, "\u266A Title \u00b7 Artist"; null when there is nothing to say. */
    val barLine: String? get() = line.takeIf { it.isNotEmpty() }?.let { "\u266A $it" }
}
