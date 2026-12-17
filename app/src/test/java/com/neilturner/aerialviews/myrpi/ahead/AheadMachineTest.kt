package com.neilturner.aerialviews.myrpi.ahead

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** A playlist of "a", "b", "c", ... with a cursor on the item on screen, and a clock that only moves when told. */
private class Fake(
    var playlist: List<String> = listOf("a", "b", "c", "d", "e"),
    var cursor: Int = 0,
    val config: AheadConfig = AheadConfig(),
) : AheadEffects<String> {
    val events = mutableListOf<String>()
    var now = 0L
    private val timers = mutableMapOf<AheadTimer, Long>()
    var tickets = mutableMapOf<String, Int>()
    var dipAccepted = true
    val lefts = mutableListOf<String?>()
    val machine = AheadMachine(this, config)

    val onScreen get() = playlist[cursor]

    override fun pick(direction: Direction): String? {
        if (playlist.isEmpty()) return null
        cursor = Math.floorMod(cursor + if (direction == Direction.NEXT) 1 else -1, playlist.size)
        return playlist[cursor]
    }

    override fun unpick(direction: Direction) {
        cursor = Math.floorMod(cursor + if (direction == Direction.NEXT) -1 else 1, playlist.size)
        events += "unpick"
    }

    override fun prepare(
        item: String,
        ticket: Int,
    ) {
        tickets[item] = ticket
        events += "prepare $item"
    }

    override fun discard(item: String) {
        events += "discard $item"
    }

    override fun startDip(item: String): Boolean {
        events += "dip $item"
        return dipAccepted
    }

    override fun commit(
        item: String,
        left: String?,
    ) {
        events += "commit $item"
        lefts += left
    }

    override fun discardKept(item: String) {
        events += "discardKept $item"
    }

    override fun schedule(
        timer: AheadTimer,
        delayMs: Long,
    ) {
        timers[timer] = now + delayMs
        events += "schedule $timer $delayMs"
    }

    override fun cancel(timer: AheadTimer) {
        timers.remove(timer)
    }

    override fun log(message: String) {
        events += "log: $message"
    }

    fun ready(item: String) = machine.onPrepared(tickets.getValue(item))

    fun fail(item: String) = machine.onFailed(tickets.getValue(item))

    fun advance(ms: Long) {
        val end = now + ms
        while (true) {
            val next = timers.entries.filter { it.value <= end }.minByOrNull { it.value } ?: break
            now = next.value
            timers.remove(next.key)
            machine.onTimer(next.key)
        }
        now = end
    }

    /** What happened, without the logging and timer bookkeeping. */
    fun steps() = events.filter { !it.startsWith("log:") && !it.startsWith("schedule") }
}

class AheadMachineTest {
    @Test
    @DisplayName("an automatic change prepares in the last seconds, and the dip starts only once it is ready")
    fun automaticOrder() {
        val f = Fake()
        f.machine.nearEnd()
        assertEquals(listOf("prepare b"), f.steps())
        assertEquals(AheadPhase.PREPARING, f.machine.phase)

        // The item reaches its end before the next is ready: nothing dips, the current one holds.
        f.machine.finished()
        assertEquals(listOf("prepare b"), f.steps())

        f.ready("b")
        assertEquals(listOf("prepare b", "dip b"), f.steps())
        assertEquals(AheadPhase.SWITCHING, f.machine.phase)

        f.machine.onDipFinished()
        assertEquals(listOf("prepare b", "dip b", "commit b"), f.steps())
        assertEquals(AheadPhase.IDLE, f.machine.phase)
    }

    @Test
    @DisplayName("an item prepared early waits for its time to end before the dip")
    fun preparedEarlyWaits() {
        val f = Fake()
        f.machine.nearEnd()
        f.ready("b")
        assertEquals(AheadPhase.READY, f.machine.phase)
        assertEquals(listOf("prepare b"), f.steps())

        f.machine.finished()
        assertEquals(listOf("prepare b", "dip b"), f.steps())
    }

    @Test
    @DisplayName("without a nearEnd, an item that just ends is prepared first and shown when ready")
    fun finishedWithoutLead() {
        val f = Fake()
        f.machine.finished()
        assertEquals(listOf("prepare b"), f.steps())
        f.ready("b")
        assertEquals(listOf("prepare b", "dip b"), f.steps())
    }

    @Test
    @DisplayName("Next prepares at once and the dip starts when it is ready")
    fun nextPress() {
        val f = Fake()
        f.machine.skip(Direction.NEXT)
        assertEquals(listOf("prepare b"), f.steps())
        f.machine.skip(Direction.NEXT) // a second press changes nothing
        assertEquals(listOf("prepare b"), f.steps())
        f.ready("b")
        f.machine.onDipFinished()
        assertEquals(listOf("prepare b", "dip b", "commit b"), f.steps())
    }

    @Test
    @DisplayName("Next uses the item that was already prepared, without preparing again")
    fun nextUsesPrepared() {
        val f = Fake()
        f.machine.nearEnd()
        f.ready("b")
        f.machine.skip(Direction.NEXT)
        assertEquals(listOf("prepare b", "dip b"), f.steps())
    }

    @Test
    @DisplayName("Previous prepares the item before the current one")
    fun previousPress() {
        val f = Fake(cursor = 2)
        f.machine.skip(Direction.PREVIOUS)
        assertEquals(listOf("prepare b"), f.steps())
        f.ready("b")
        f.machine.onDipFinished()
        assertEquals(listOf("prepare b", "dip b", "commit b"), f.steps())
    }

    @Test
    @DisplayName("Previous after the next was prepared drops it, steps the playlist back and prepares the previous")
    fun previousAfterNextPrepared() {
        val f = Fake(cursor = 2)
        f.machine.nearEnd()
        f.ready("d")
        f.machine.skip(Direction.PREVIOUS)
        assertEquals(listOf("prepare d", "discard d", "unpick", "prepare b"), f.steps())
        assertEquals(1, f.cursor)
        f.ready("b")
        assertEquals("dip b", f.steps().last())
    }

    @Test
    @DisplayName("Next after Previous started preparing drops it too")
    fun nextAfterPrevious() {
        val f = Fake(cursor = 2)
        f.machine.skip(Direction.PREVIOUS)
        f.machine.skip(Direction.NEXT)
        assertEquals(listOf("prepare b", "discard b", "unpick", "prepare d"), f.steps())
    }

    @Test
    @DisplayName("a failing item keeps the current one and another is tried, without a dip")
    fun failureTriesAnother() {
        val f = Fake()
        f.machine.skip(Direction.NEXT)
        f.fail("b")
        assertEquals(listOf("prepare b", "discard b"), f.steps())
        assertFalse(f.steps().any { it.startsWith("dip") })

        f.advance(249)
        assertEquals(listOf("prepare b", "discard b"), f.steps())
        f.advance(1)
        assertEquals(listOf("prepare b", "discard b", "prepare c"), f.steps())

        f.ready("c")
        f.machine.onDipFinished()
        assertEquals("commit c", f.steps().last())
    }

    @Test
    @DisplayName("failures wait longer each time, and the machine keeps trying")
    fun failuresBackOff() {
        val f = Fake(playlist = (1..20).map { "i$it" })
        f.machine.skip(Direction.NEXT)
        val waits = mutableListOf<Long>()
        repeat(8) { n ->
            f.fail("i${n + 2}")
            waits +=
                f.events
                    .last { it.startsWith("schedule RETRY") }
                    .substringAfterLast(' ')
                    .toLong()
            f.advance(waits.last())
        }
        assertEquals(listOf(250L, 500L, 1000L, 2000L, 4000L, 8000L, 8000L, 8000L), waits)
        assertEquals(AheadPhase.PREPARING, f.machine.phase)
    }

    @Test
    @DisplayName("an item that takes too long is dropped and another is tried; the current one is never touched")
    fun timeout() {
        val f = Fake()
        f.machine.nearEnd()
        f.machine.finished()
        f.advance(14_999)
        assertEquals(listOf("prepare b"), f.steps())
        f.advance(1)
        assertEquals(listOf("prepare b", "discard b"), f.steps())
        f.advance(250)
        assertEquals(listOf("prepare b", "discard b", "prepare c"), f.steps())
        assertFalse(f.steps().any { it.startsWith("dip") || it.startsWith("commit") })
    }

    @Test
    @DisplayName("a late answer for a dropped item is ignored")
    fun staleAnswer() {
        val f = Fake()
        f.machine.skip(Direction.NEXT)
        val oldTicket = f.tickets.getValue("b")
        f.fail("b")
        f.advance(250)
        f.machine.onPrepared(oldTicket)
        assertEquals(AheadPhase.PREPARING, f.machine.phase)
        assertFalse(f.steps().any { it.startsWith("dip") })
    }

    @Test
    @DisplayName("a playlist replaced while preparing drops the item, without stepping the new playlist, and prepares again")
    fun playlistReplacedWhilePreparing() {
        val f = Fake()
        f.machine.skip(Direction.NEXT)
        f.playlist = listOf("x", "y", "z")
        f.cursor = -1 + 3 // a new playlist starts before its first item
        f.machine.playlistReplaced()
        assertEquals(listOf("prepare b", "discard b", "prepare x"), f.steps())
        f.ready("x")
        f.machine.onDipFinished()
        assertEquals("commit x", f.steps().last())
    }

    @Test
    @DisplayName("a playlist replaced while an item is ready drops it, and the switch that was asked for waits for the new one")
    fun playlistReplacedWhileReady() {
        val f = Fake()
        f.machine.nearEnd()
        f.ready("b")
        f.playlist = listOf("x", "y")
        f.cursor = 0
        f.machine.playlistReplaced()
        assertEquals(listOf("prepare b", "discard b", "prepare y"), f.steps())
        f.machine.finished()
        assertFalse(f.steps().any { it.startsWith("dip") })
        f.ready("y")
        assertEquals("dip y", f.steps().last())
    }

    @Test
    @DisplayName("a playlist replaced when nothing is prepared does nothing")
    fun playlistReplacedIdle() {
        val f = Fake()
        f.machine.playlistReplaced()
        assertEquals(emptyList<String>(), f.steps())
    }

    @Test
    @DisplayName("a playlist replaced with Next as well prepares one item and shows it")
    fun playlistReplacedThenNext() {
        val f = Fake()
        f.machine.nearEnd()
        f.ready("b")
        f.playlist = listOf("x", "y")
        f.cursor = 0
        f.machine.playlistReplaced()
        f.machine.skip(Direction.NEXT)
        f.ready("y")
        f.machine.onDipFinished()
        assertEquals(listOf("prepare b", "discard b", "prepare y", "dip y", "commit y"), f.steps())
    }

    @Test
    @DisplayName("pausing while preparing: the item gets ready but an automatic change waits for resume")
    fun pauseWhilePreparing() {
        val f = Fake()
        f.machine.nearEnd()
        f.machine.finished()
        f.machine.onPausedChanged(true)
        f.ready("b")
        assertEquals(AheadPhase.READY, f.machine.phase)
        assertEquals(listOf("prepare b"), f.steps())

        f.machine.onPausedChanged(false)
        assertEquals(listOf("prepare b", "dip b"), f.steps())
    }

    @Test
    @DisplayName("Next while paused still changes item")
    fun nextWhilePaused() {
        val f = Fake()
        f.machine.onPausedChanged(true)
        f.machine.skip(Direction.NEXT)
        f.ready("b")
        assertEquals(listOf("prepare b", "dip b"), f.steps())
    }

    @Test
    @DisplayName("Next while paused turns an automatic change that was waiting into one that goes ahead")
    fun nextUpgradesAuto() {
        val f = Fake()
        f.machine.finished()
        f.machine.onPausedChanged(true)
        f.ready("b")
        assertEquals(listOf("prepare b"), f.steps())
        f.machine.skip(Direction.NEXT)
        assertEquals(listOf("prepare b", "dip b"), f.steps())
    }

    @Test
    @DisplayName("an item ending by itself doesn't change the direction of a press")
    fun autoDoesNotOverridePress() {
        val f = Fake(cursor = 2)
        f.machine.skip(Direction.PREVIOUS)
        f.machine.finished()
        assertEquals(listOf("prepare b"), f.steps())
        assertEquals(Direction.PREVIOUS, f.machine.direction)
    }

    @Test
    @DisplayName("an item ending during the dip is ignored, and a press is not lost")
    fun duringDip() {
        val f = Fake()
        f.machine.skip(Direction.NEXT)
        f.ready("b")
        f.machine.finished()
        f.machine.nearEnd()
        assertEquals(listOf("prepare b", "dip b"), f.steps())
        f.machine.onDipFinished()
        assertEquals("commit b", f.steps().last())
        // after the switch everything starts over
        f.machine.skip(Direction.NEXT)
        assertEquals("prepare c", f.steps().last())
    }

    @Test
    @DisplayName("after a switch a late 'ready' or 'failed' does nothing")
    fun afterSwitch() {
        val f = Fake()
        f.machine.skip(Direction.NEXT)
        val t = f.tickets.getValue("b")
        f.ready("b")
        f.machine.onDipFinished()
        f.machine.onPrepared(t)
        f.machine.onFailed(t)
        assertEquals(listOf("prepare b", "dip b", "commit b"), f.steps())
        assertNull(f.machine.item)
    }

    @Test
    @DisplayName("when the screen can't dip yet (a fade-in runs), the press is kept and the dip starts shortly after")
    fun dipRefusedIsKept() {
        val f = Fake()
        f.dipAccepted = false
        f.machine.skip(Direction.NEXT)
        f.ready("b")
        assertEquals(listOf("prepare b", "dip b"), f.steps())
        assertEquals(AheadPhase.READY, f.machine.phase)
        f.advance(100)
        assertEquals(listOf("prepare b", "dip b", "dip b"), f.steps())
        f.dipAccepted = true
        f.advance(100)
        assertEquals(AheadPhase.SWITCHING, f.machine.phase)
        f.machine.onDipFinished()
        assertEquals("commit b", f.steps().last())
    }

    @Test
    @DisplayName("a press while preparing for an automatic change is not lost, and decides the direction")
    fun pressDuringAutoPreparing() {
        val f = Fake(cursor = 2)
        f.machine.nearEnd()
        f.machine.finished()
        f.machine.skip(Direction.PREVIOUS)
        assertEquals(listOf("prepare d", "discard d", "unpick", "prepare b"), f.steps())
        f.ready("b")
        assertEquals("dip b", f.steps().last())
    }

    @Test
    @DisplayName("a press right after a switch starts a new one")
    fun pressAfterSwitch() {
        val f = Fake()
        f.machine.skip(Direction.NEXT)
        f.ready("b")
        f.machine.onDipFinished()
        f.machine.skip(Direction.NEXT)
        f.ready("c")
        f.machine.onDipFinished()
        assertEquals("commit c", f.steps().last())
    }

    @Test
    @DisplayName("cancel (blackout, or an item loaded the old way) drops the prepared item and steps back")
    fun cancel() {
        val f = Fake()
        f.machine.nearEnd()
        f.ready("b")
        f.machine.cancel()
        assertEquals(listOf("prepare b", "discard b", "unpick"), f.steps())
        // nothing is wanted any more
        f.machine.finished()
        assertEquals("prepare b", f.steps().last())
    }

    @Test
    @DisplayName("going the other way after failures steps back over the failed items too")
    fun undoOverFailures() {
        val f = Fake(cursor = 2)
        f.machine.skip(Direction.NEXT)
        f.fail("d")
        f.advance(250) // picks "e"
        f.machine.skip(Direction.PREVIOUS)
        assertEquals(1, f.cursor)
        assertEquals("prepare b", f.steps().last())
    }

    @Test
    @DisplayName("an empty pick is retried later")
    fun emptyPick() {
        val f = Fake(playlist = emptyList())
        f.machine.skip(Direction.NEXT)
        assertEquals(emptyList<String>(), f.steps())
        assertEquals(AheadPhase.PREPARING, f.machine.phase)
    }

    // ---- the item just left, and the next one loaded ahead ----------------------------------

    /** a on screen (shown the old way), then Next to b, committed: a is held in the hidden player. */
    private fun afterNextTo_b(): Fake {
        val f = Fake()
        f.machine.shown("a")
        f.machine.skip(Direction.NEXT)
        f.ready("b")
        f.machine.onDipFinished()
        return f
    }

    @Test
    @DisplayName("after a switch the item just left is held, and the commit says what was left")
    fun leftItemHeld() {
        val f = afterNextTo_b()
        assertEquals(listOf("prepare b", "dip b", "commit b"), f.steps())
        assertEquals(listOf<String?>("a"), f.lefts)
        assertEquals("a", f.machine.keptItem)
    }

    @Test
    @DisplayName("Right: after the window the next item is loaded at once, so Right starts the dip without preparing")
    fun rightAfterWindow() {
        val f = afterNextTo_b()
        f.advance(7_999)
        assertEquals(listOf("prepare b", "dip b", "commit b"), f.steps())
        f.advance(1)
        assertEquals(listOf("prepare b", "dip b", "commit b", "discardKept a", "prepare c"), f.steps())
        assertNull(f.machine.keptItem)
        f.ready("c")
        assertEquals(AheadPhase.READY, f.machine.phase)

        f.machine.skip(Direction.NEXT)
        assertEquals("dip c", f.steps().last())
        assertEquals(5 + 1, f.steps().size)
        f.machine.onDipFinished()
        assertEquals("commit c", f.steps().last())
        assertEquals(listOf<String?>("a", "b"), f.lefts)
    }

    @Test
    @DisplayName("Left within the window swaps straight back: no preparing, the playlist steps back, and b is held for Right")
    fun leftWithinWindow() {
        val f = afterNextTo_b()
        f.advance(3_000)
        f.machine.skip(Direction.PREVIOUS)
        assertEquals(listOf("prepare b", "dip b", "commit b", "dip a"), f.steps())
        assertEquals(0, f.cursor)
        f.machine.onDipFinished()
        assertEquals("commit a", f.steps().last())
        assertEquals("b", f.lefts.last())
        assertEquals("b", f.machine.keptItem)

        // and Right within the window goes forward again, just as quickly
        f.machine.skip(Direction.NEXT)
        assertEquals("dip b", f.steps().last())
        assertFalse(f.steps().any { it.startsWith("prepare c") })
        f.machine.onDipFinished()
        assertEquals(1, f.cursor)
        assertEquals("a", f.machine.keptItem)
    }

    @Test
    @DisplayName("Left after the window prepares the previous item as before: the prepared next is dropped, the current keeps playing")
    fun leftAfterWindow() {
        val f = afterNextTo_b()
        f.advance(8_000)
        f.ready("c")
        f.machine.skip(Direction.PREVIOUS)
        assertEquals(
            listOf("prepare b", "dip b", "commit b", "discardKept a", "prepare c", "discard c", "unpick", "prepare a"),
            f.steps(),
        )
        assertEquals(0, f.cursor)
        assertFalse(f.steps().any { it == "dip c" })
        f.ready("a")
        assertEquals("dip a", f.steps().last())
        f.machine.onDipFinished()
        assertEquals("commit a", f.steps().last())
    }

    @Test
    @DisplayName("Right within the window drops the held item and prepares the next one")
    fun rightWithinWindow() {
        val f = afterNextTo_b()
        f.advance(2_000)
        f.machine.skip(Direction.NEXT)
        assertEquals(listOf("prepare b", "dip b", "commit b", "discardKept a", "prepare c"), f.steps())
        f.ready("c")
        f.machine.onDipFinished()
        assertEquals("commit c", f.steps().last())
        assertEquals("b", f.machine.keptItem)
    }

    @Test
    @DisplayName("an item ending by itself within the window lets the held item go and prepares the next")
    fun endingWithinWindow() {
        val f = afterNextTo_b()
        f.machine.finished()
        assertEquals(listOf("prepare b", "dip b", "commit b", "discardKept a", "prepare c"), f.steps())
        f.ready("c")
        assertEquals("dip c", f.steps().last())
    }

    @Test
    @DisplayName("the last seconds of a short item don't end the window early")
    fun nearEndKeepsWindow() {
        val f = afterNextTo_b()
        f.machine.nearEnd()
        assertEquals(listOf("prepare b", "dip b", "commit b"), f.steps())
        f.machine.skip(Direction.PREVIOUS)
        assertEquals("dip a", f.steps().last())
    }

    @Test
    @DisplayName("the first item has nothing held: the next one is loaded shortly after it starts")
    fun firstItem() {
        val f = Fake()
        f.machine.shown("a")
        f.advance(2_999)
        assertEquals(emptyList<String>(), f.steps())
        f.advance(1)
        assertEquals(listOf("prepare b"), f.steps())
        f.ready("b")
        f.machine.skip(Direction.NEXT)
        assertEquals("dip b", f.steps().last())
    }

    @Test
    @DisplayName("several presses: each moves on one item")
    fun severalPresses() {
        val f = Fake()
        f.machine.shown("a")
        f.advance(3_000)
        f.ready("b")
        val shown = mutableListOf<String>()

        fun press(next: String) {
            f.machine.skip(Direction.NEXT)
            if (f.steps().last() != "dip $next") f.ready(next) // not ready yet: wait for it
            f.machine.onDipFinished()
            shown += f.onScreen
        }
        press("b") // instant: loaded ahead
        press("c") // within the window: the next one is prepared (Right isn't the held direction)
        press("d")
        assertEquals(listOf("b", "c", "d"), shown)
    }

    @Test
    @DisplayName("a press during the dip is queued and runs after it")
    fun pressDuringDip() {
        val f = Fake()
        f.machine.shown("a")
        f.machine.skip(Direction.NEXT)
        f.ready("b")
        assertEquals(AheadPhase.SWITCHING, f.machine.phase)

        f.machine.skip(Direction.PREVIOUS)
        f.machine.skip(Direction.PREVIOUS) // at most one per direction
        f.machine.skip(Direction.NEXT)
        f.machine.skip(Direction.NEXT)
        assertEquals(listOf("prepare b", "dip b"), f.steps())

        f.machine.onDipFinished()
        // the Left that was queued first goes back to a, which is still held
        assertEquals(listOf("prepare b", "dip b", "commit b", "dip a"), f.steps())
        f.machine.onDipFinished()
        // then the Right: b was left, and is held
        assertEquals(listOf("prepare b", "dip b", "commit b", "dip a", "commit a", "dip b"), f.steps())
        f.machine.onDipFinished()
        assertEquals("commit b", f.steps().last())
        assertEquals(AheadPhase.IDLE, f.machine.phase)
    }

    @Test
    @DisplayName("a press during the dip that can't be instant is prepared after it, no press lost")
    fun queuedPressPrepares() {
        val f = Fake()
        f.machine.shown("a")
        f.machine.skip(Direction.NEXT)
        f.ready("b")
        f.machine.skip(Direction.NEXT)
        f.machine.onDipFinished()
        assertEquals(listOf("prepare b", "dip b", "commit b", "discardKept a", "prepare c"), f.steps())
        f.ready("c")
        f.machine.onDipFinished()
        assertEquals("commit c", f.steps().last())
    }

    @Test
    @DisplayName("an item ending during the dip is not queued")
    fun endingDuringDipNotQueued() {
        val f = Fake()
        f.machine.shown("a")
        f.machine.skip(Direction.NEXT)
        f.ready("b")
        f.machine.finished()
        f.machine.onDipFinished()
        assertEquals(listOf("prepare b", "dip b", "commit b"), f.steps())
    }

    @Test
    @DisplayName("if the held item isn't what the playlist gives back (it changed), the item is prepared the normal way")
    fun heldItemMismatch() {
        val f = afterNextTo_b()
        f.playlist = listOf("x", "b", "z")
        f.cursor = 1
        f.machine.skip(Direction.PREVIOUS)
        assertEquals(listOf("prepare b", "dip b", "commit b", "unpick", "discardKept a", "prepare x"), f.steps())
        f.ready("x")
        assertEquals("dip x", f.steps().last())
    }

    @Test
    @DisplayName("cancel (blackout, an item loaded the old way) lets the held item go too")
    fun cancelDropsHeld() {
        val f = afterNextTo_b()
        f.machine.cancel()
        assertEquals("discardKept a", f.steps().last())
        assertNull(f.machine.keptItem)
        f.advance(10_000)
        assertEquals("discardKept a", f.steps().last()) // nothing is loaded by the old timer
    }

    @Test
    @DisplayName("looping: the item never ends, the next one is held ready, and Right is instant")
    fun loopingKeepsNextReady() {
        val f = Fake()
        f.machine.shown("a") // a looping video: finished() never comes
        f.advance(3_000)
        f.ready("b")
        f.advance(120_000)
        assertEquals(listOf("prepare b"), f.steps())
        f.machine.skip(Direction.NEXT)
        assertEquals("dip b", f.steps().last())
    }

    @Test
    @DisplayName("the screen closing forgets what was held")
    fun releaseForgets() {
        val f = afterNextTo_b()
        f.machine.release()
        f.advance(10_000)
        assertEquals(listOf("prepare b", "dip b", "commit b"), f.steps())
    }
}
