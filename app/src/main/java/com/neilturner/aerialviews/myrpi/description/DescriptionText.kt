package com.neilturner.aerialviews.myrpi.description

/** The lines of the description view. An empty part is simply not drawn. */
data class DescriptionText(
    val title: String = "",
    val description: String = "",
    val source: String = "",
    /** The scene's name ("Nature", "Sea"…); empty when unknown. */
    val scene: String = "",
) {
    val isEmpty: Boolean get() = title.isEmpty() && description.isEmpty() && source.isEmpty() && scene.isEmpty()

    companion object {
        val EMPTY = DescriptionText()
    }
}
