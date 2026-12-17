package com.neilturner.aerialviews.myrpi.ahead

enum class Direction { NEXT, PREVIOUS }

enum class AheadPhase {
    /** Nothing is being prepared. */
    IDLE,

    /** An item is loading in the hidden slot, or its load failed and another try is waiting. */
    PREPARING,

    /** The hidden slot shows the item's first frame, or holds the decoded photo. */
    READY,

    /** The dip to black has started. Ends when the black is reached and the item is put on screen. */
    SWITCHING,
}

enum class AheadTimer { RETRY, TIMEOUT, DIP, KEEP }

/** Times for [AheadMachine]. */
data class AheadConfig(
    /** How long before an item ends the next one starts loading. */
    val leadMs: Long = LEAD_MS,
    /** A load that takes longer than this is dropped and another item is tried. */
    val prepareTimeoutMs: Long = 15_000,
    /** The wait before trying another item after a failure; doubles each time up to [retryMaxMs]. */
    val retryBaseMs: Long = 250,
    val retryMaxMs: Long = 8_000,
    /** When the screen can't start the dip yet (a fade-in is running), it is asked again after this. */
    val dipRetryMs: Long = 100,
    /**
     * How long the item just left stays in the hidden player, paused where it was left, so the
     * opposite key swaps straight back. After that the hidden player loads the next item.
     */
    val keepMs: Long = KEEP_MS,
    /** After an item is put on screen without the machine (the first one), how long before the next starts loading. */
    val firstLoadMs: Long = FIRST_LOAD_MS,
) {
    companion object {
        const val LEAD_MS = 10_000L
        const val KEEP_MS = 8_000L
        const val FIRST_LOAD_MS = 3_000L
    }
}

/**
 * What the machine asks of the screen. Everything runs on the main thread, and nothing calls back
 * into the machine before it returns, except the callbacks named on each function, which come later.
 */
interface AheadEffects<T : Any> {
    /** Moves the playlist on in [direction] and returns that item, or null if it has none. */
    fun pick(direction: Direction): T?

    /** Moves the playlist back from a [pick] whose item was never shown. */
    fun unpick(direction: Direction)

    /** Starts loading [item] in the hidden slot. Later: [AheadMachine.onPrepared] or [AheadMachine.onFailed] with [ticket]. */
    fun prepare(
        item: T,
        ticket: Int,
    )

    /** Stops whatever the hidden slot is doing for [item], and lets go of what it holds. */
    fun discard(item: T)

    /**
     * Starts the fade to black. Later: [AheadMachine.onDipFinished]. Returns false if the screen
     * can't change item right now (the machine then asks again shortly).
     */
    fun startDip(item: T): Boolean

    /**
     * The screen is black: puts [item] on screen, already moving, and fades in. [left] is the item
     * that was on screen; it stays in the hidden player (see [discardKept]) until told otherwise.
     * [item] may be the one that was kept, still paused where it was left.
     */
    fun commit(
        item: T,
        left: T?,
    )

    /** Lets go of the item held since the last switch (a photo's bitmap, a video's decoder); it won't be swapped back. */
    fun discardKept(item: T)

    fun schedule(
        timer: AheadTimer,
        delayMs: Long,
    )

    fun cancel(timer: AheadTimer)

    fun log(message: String)
}

/**
 * Decides when the next item is loaded and when the dip to black starts. No Android in here.
 *
 * ```
 *  IDLE ──nearEnd / skip / finished──▶ PREPARING ──onPrepared──▶ READY ──(a switch was asked for)──▶ SWITCHING ──onDipFinished──▶ IDLE
 *                                        │  ▲                      │
 *                          onFailed /    │  │ retry                └─ asked for the other direction, or the playlist changed:
 *                          timeout ──────┘  │                          drop it, go back to PREPARING
 * ```
 *
 * - The current item keeps playing in every phase but SWITCHING. The dip starts only in READY.
 * - After a switch the item just left is kept in the hidden player for [AheadConfig.keepMs]. The key
 *   that goes back to it swaps instantly (READY at once). When the window ends, or the next item is
 *   needed sooner, it is let go and the NEXT item is loaded into the hidden player, so Right is
 *   instant from then on. The other way later than the window is prepared as before.
 * - A press during the dip is queued (at most one per direction) and runs after it.
 * - A switch is asked for by the item ending by itself ([finished], automatic) or by a press
 *   ([skip], explicit). An automatic one waits while paused; an explicit one doesn't.
 * - A failed or too slow item is dropped and another is picked, after a growing wait. The playlist
 *   isn't stepped back for it, so it isn't tried again at once.
 */
class AheadMachine<T : Any>(
    private val effects: AheadEffects<T>,
    private val config: AheadConfig = AheadConfig(),
) {
    private enum class Request { AUTO, EXPLICIT }

    var phase = AheadPhase.IDLE
        private set

    /** The direction of what is prepared or being prepared. */
    var direction = Direction.NEXT
        private set

    /** The item being prepared or ready; null while waiting to retry. */
    var item: T? = null
        private set

    private var request: Request? = null
    private var ticket = 0
    private var failures = 0

    /** How many items [AheadEffects.pick] moved the playlist on by that haven't been shown, to step back over. */
    private var steps = 0
    private var paused = false

    /** The item on screen, as far as the machine knows (it is told about the ones it didn't switch to). */
    private var current: T? = null

    /** The item just left, held in the hidden player; null once the window is over or it was let go. */
    private var kept: T? = null

    /** The key that goes back to [kept]. */
    private var keptDirection = Direction.PREVIOUS

    /** Presses made during the dip, in order, at most one per direction. */
    private val queue = ArrayDeque<Direction>()

    /** The current item is in its last seconds: its next item is wanted, even if nobody asked for the switch yet. */
    private var wanted = false

    val isPrepared: Boolean get() = phase == AheadPhase.READY

    /** The item held from the last switch, or null. */
    val keptItem: T? get() = kept

    /**
     * [item] was put on screen without the machine (the first item, or one loaded the old way).
     * The next item starts loading after [AheadConfig.firstLoadMs].
     */
    fun shown(item: T) {
        current = item
        dropKept()
        effects.schedule(AheadTimer.KEEP, config.firstLoadMs)
    }

    /** The current item has [AheadConfig.leadMs] left. */
    fun nearEnd() {
        if (phase == AheadPhase.SWITCHING) return
        // The window ends by itself and loads the next item then
        if (kept != null) return
        wanted = true
        if (phase == AheadPhase.IDLE) startPreparing(Direction.NEXT)
    }

    /** The current item ended by itself and the next one should replace it. */
    fun finished() = requestSwitch(Request.AUTO, Direction.NEXT)

    /** Next or Previous was pressed. */
    fun skip(direction: Direction) = requestSwitch(Request.EXPLICIT, direction)

    private fun requestSwitch(
        kind: Request,
        wantedDirection: Direction,
    ) {
        if (phase == AheadPhase.SWITCHING) {
            // A press during the dip is kept for after it; an item ending meanwhile is not
            if (kind == Request.EXPLICIT && wantedDirection !in queue) queue.addLast(wantedDirection)
            return
        }
        // A press stays in charge of the direction; an item ending meanwhile only agrees with it.
        if (kind == Request.AUTO && request == Request.EXPLICIT) return
        if (kind == Request.EXPLICIT && takeKept(wantedDirection)) return
        dropKept()
        request = if (kind == Request.EXPLICIT) Request.EXPLICIT else request ?: Request.AUTO
        wanted = true

        if (phase != AheadPhase.IDLE && direction != wantedDirection) {
            effects.log("Prepared the wrong way ($direction), preparing $wantedDirection instead")
            drop(undo = true)
        }
        if (phase == AheadPhase.IDLE) startPreparing(wantedDirection)
        maybeStartDip()
    }

    /** The press goes back to the item just left, which is still in the hidden player: no preparing. */
    private fun takeKept(wantedDirection: Direction): Boolean {
        val held = kept ?: return false
        if (phase != AheadPhase.IDLE || wantedDirection != keptDirection) return false
        val picked = effects.pick(wantedDirection) ?: return false
        if (picked != held) {
            // Not the item that was kept (the playlist changed): the normal way picks it again
            effects.unpick(wantedDirection)
            return false
        }
        effects.cancel(AheadTimer.KEEP)
        kept = null
        direction = wantedDirection
        item = held
        steps = 1
        ticket++
        failures = 0
        request = Request.EXPLICIT
        wanted = true
        phase = AheadPhase.READY
        effects.log("Going back to the item just left, which is still held")
        maybeStartDip()
        return true
    }

    private fun dropKept() {
        effects.cancel(AheadTimer.KEEP)
        val held = kept ?: return
        kept = null
        effects.discardKept(held)
    }

    fun onPrepared(ticket: Int) {
        if (phase != AheadPhase.PREPARING || ticket != this.ticket || item == null) return
        effects.cancel(AheadTimer.TIMEOUT)
        failures = 0
        phase = AheadPhase.READY
        maybeStartDip()
    }

    fun onFailed(ticket: Int) {
        if (phase != AheadPhase.PREPARING || ticket != this.ticket) return
        failAndRetry("failed to load")
    }

    /** The dip has reached black. */
    fun onDipFinished() {
        if (phase != AheadPhase.SWITCHING) return
        val ready = item ?: return
        val left = current
        val travelled = direction
        reset()
        current = ready
        effects.commit(ready, left)
        if (left != null) {
            kept = left
            keptDirection = if (travelled == Direction.NEXT) Direction.PREVIOUS else Direction.NEXT
            effects.schedule(AheadTimer.KEEP, config.keepMs)
        } else {
            effects.schedule(AheadTimer.KEEP, config.firstLoadMs)
        }
        // A press made during the dip runs now, one at a time
        queue.removeFirstOrNull()?.let { requestSwitch(Request.EXPLICIT, it) }
    }

    fun onPausedChanged(paused: Boolean) {
        this.paused = paused
        if (!paused) maybeStartDip()
    }

    /** The playlist was replaced: what was picked from the old one doesn't belong any more. */
    fun playlistReplaced() {
        if (phase == AheadPhase.SWITCHING) return
        if (phase == AheadPhase.IDLE) return
        val again = direction
        effects.log("Playlist replaced, dropping the prepared item")
        drop(undo = false)
        if (wanted) startPreparing(again)
        maybeStartDip()
    }

    /** Drops what is prepared, e.g. for a blackout or when an item is loaded the old way. */
    fun cancel() {
        drop(undo = true)
        dropKept()
        queue.clear()
        request = null
        wanted = false
    }

    /** The screen is closing. */
    fun release() {
        drop(undo = false)
        effects.cancel(AheadTimer.KEEP)
        kept = null
        current = null
        queue.clear()
        request = null
        wanted = false
    }

    /** The player that held the item just left is gone (e.g. replaced after an error). */
    fun keptLost() {
        effects.cancel(AheadTimer.KEEP)
        kept = null
    }

    fun onTimer(timer: AheadTimer) {
        when (timer) {
            AheadTimer.TIMEOUT -> {
                if (phase == AheadPhase.PREPARING && item != null) failAndRetry("took too long")
            }

            AheadTimer.DIP -> {
                maybeStartDip()
            }

            AheadTimer.RETRY -> {
                if (phase == AheadPhase.PREPARING && item == null) pickAndPrepare()
            }

            AheadTimer.KEEP -> {
                // The window is over: let the item just left go and load the next one
                dropKept()
                if (phase == AheadPhase.IDLE) startPreparing(Direction.NEXT)
            }
        }
    }

    private fun maybeStartDip() {
        val ready = item ?: return
        val asked = request ?: return
        if (phase != AheadPhase.READY) return
        if (asked == Request.AUTO && paused) return
        phase = AheadPhase.SWITCHING
        if (!effects.startDip(ready)) {
            // Not lost: a press or an ending waits for the screen (e.g. while a fade-in runs).
            phase = AheadPhase.READY
            effects.schedule(AheadTimer.DIP, config.dipRetryMs)
        }
    }

    private fun startPreparing(wantedDirection: Direction) {
        direction = wantedDirection
        phase = AheadPhase.PREPARING
        pickAndPrepare()
    }

    private fun pickAndPrepare() {
        val picked = effects.pick(direction)
        if (picked == null) {
            item = null
            effects.log("The playlist has no item to prepare, trying again")
            scheduleRetry()
            return
        }
        item = picked
        steps++
        ticket++
        effects.schedule(AheadTimer.TIMEOUT, config.prepareTimeoutMs)
        effects.prepare(picked, ticket)
    }

    private fun failAndRetry(why: String) {
        val failed = item
        effects.log("The next item $why, keeping the current one and trying another")
        effects.cancel(AheadTimer.TIMEOUT)
        if (failed != null) effects.discard(failed)
        item = null
        failures++
        scheduleRetry()
    }

    private fun scheduleRetry() {
        val shift = (failures - 1).coerceIn(0, 20)
        val wait = (config.retryBaseMs shl shift).coerceAtMost(config.retryMaxMs)
        effects.schedule(AheadTimer.RETRY, wait)
    }

    /** Lets go of the prepared item and goes back to IDLE. */
    private fun drop(undo: Boolean) {
        val dropped = item
        effects.cancel(AheadTimer.TIMEOUT)
        effects.cancel(AheadTimer.RETRY)
        effects.cancel(AheadTimer.DIP)
        if (dropped != null) effects.discard(dropped)
        if (undo) repeat(steps) { effects.unpick(direction) }
        steps = 0
        item = null
        phase = AheadPhase.IDLE
        failures = 0
        ticket++
    }

    private fun reset() {
        effects.cancel(AheadTimer.TIMEOUT)
        effects.cancel(AheadTimer.RETRY)
        effects.cancel(AheadTimer.DIP)
        item = null
        steps = 0
        phase = AheadPhase.IDLE
        request = null
        wanted = false
        failures = 0
        ticket++
    }
}
