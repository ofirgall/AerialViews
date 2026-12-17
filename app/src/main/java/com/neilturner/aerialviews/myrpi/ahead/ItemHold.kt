package com.neilturner.aerialviews.myrpi.ahead

/**
 * Keeps the item on screen while the panel previews a change (design.md, decision 7). While held,
 * an item's end does not move on: it is remembered, and releasing the hold carries it out. Explicit
 * skips are not this class's business and always work. Main thread only.
 */
class ItemHold {
    var held = false
        private set

    private var endCame = false

    /**
     * An item reached its end. True means move on now; false means the hold keeps the item, and the
     * end is remembered for [release].
     */
    fun onEnd(): Boolean {
        if (!held) return true
        endCame = true
        return false
    }

    /** Starts holding. A remembered end from an earlier hold never carries over. */
    fun hold() {
        if (!held) endCame = false
        held = true
    }

    /** Stops holding. True when an end came meanwhile, so the item should move on at once. */
    fun release(): Boolean {
        val advance = held && endCame
        held = false
        endCame = false
        return advance
    }

    /** A new item is on screen, so an end remembered for the old one no longer counts. */
    fun itemChanged() {
        endCame = false
    }
}
