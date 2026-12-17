package com.neilturner.aerialviews.myrpi.description

/** The three lines of the description view. An empty part is simply not drawn. */
data class DescriptionText(
    val title: String = "",
    val description: String = "",
    val source: String = "",
) {
    val isEmpty: Boolean get() = title.isEmpty() && description.isEmpty() && source.isEmpty()

    companion object {
        val EMPTY = DescriptionText()
    }
}
