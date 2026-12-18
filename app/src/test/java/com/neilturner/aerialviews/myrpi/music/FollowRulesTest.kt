package com.neilturner.aerialviews.myrpi.music

import com.neilturner.aerialviews.services.sonos.SonosClient.Track
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FollowRulesTest {
    private fun track(title: String) = Track(title, "Artist", "")

    private fun playing(title: String) = Reading.Playing(track(title))

    @Test
    fun `nothing playing is nothing`() {
        val r = listOf("192.0.2.1" to Reading.Idle, "192.0.2.2" to Reading.Idle)
        assertEquals(Decision.Nothing, FollowRules.decide(null, r, 0))
        assertEquals(Decision.Nothing, FollowRules.decide(null, emptyList(), 0))
    }

    @Test
    fun `the first speaker that plays is followed`() {
        val r = listOf("192.0.2.1" to Reading.Idle, "192.0.2.2" to playing("A"), "192.0.2.3" to playing("B"))
        assertEquals(Decision.Follow("192.0.2.2", track("A")), FollowRules.decide(null, r, 0))
    }

    @Test
    fun `the speaker already followed is kept while several play`() {
        val r = listOf("192.0.2.1" to playing("A"), "192.0.2.2" to playing("B"))
        assertEquals(Decision.Follow("192.0.2.2", track("B")), FollowRules.decide("192.0.2.2", r, 0))
    }

    @Test
    fun `when the followed speaker stops another that plays is followed`() {
        val r = listOf("192.0.2.1" to Reading.Idle, "192.0.2.2" to playing("B"))
        assertEquals(Decision.Follow("192.0.2.2", track("B")), FollowRules.decide("192.0.2.1", r, 0))
    }

    @Test
    fun `a group follower is idle, its coordinator is the one`() {
        val playingState = "PLAYING"
        val follower = FollowRules.readingOf(playingState, "x-rincon:RINCON_000E58AAAAAA01400", track("A"))
        val coordinator = FollowRules.readingOf(playingState, "x-sonos-spotify:spotify%3atrack", track("A"))
        assertEquals(Reading.Idle, follower)
        assertEquals(Reading.Playing(track("A")), coordinator)
        assertEquals(
            Decision.Follow("192.0.2.2", track("A")),
            FollowRules.decide(null, listOf("192.0.2.1" to follower, "192.0.2.2" to coordinator), 0),
        )
        // Queue and line-in URIs aren't followers
        assertFalse(FollowRules.isFollower("x-rincon-queue:RINCON_1#0"))
        assertFalse(FollowRules.isFollower("x-rincon-stream:RINCON_1"))
        assertTrue(FollowRules.isFollower("x-rincon:RINCON_1"))
    }

    @Test
    fun `readings from states`() {
        assertEquals(Reading.Idle, FollowRules.readingOf("PAUSED_PLAYBACK", null, null))
        assertEquals(Reading.Idle, FollowRules.readingOf("STOPPED", null, null))
        assertEquals(Reading.Unsure, FollowRules.readingOf("TRANSITIONING", null, null))
        // Playing with no track details (a TV input) shows nothing
        assertEquals(Reading.Idle, FollowRules.readingOf("PLAYING", "x-sonos-htastream:RINCON_1:spdif", null))
    }

    @Test
    fun `an unsure followed speaker holds a few polls, then counts as stopped`() {
        val r = listOf("192.0.2.1" to Reading.Unsure)
        for (holds in 0 until FollowRules.MAX_HOLDS) assertEquals(Decision.Hold, FollowRules.decide("192.0.2.1", r, holds))
        assertEquals(Decision.Nothing, FollowRules.decide("192.0.2.1", r, FollowRules.MAX_HOLDS))
    }

    @Test
    fun `an unsure speaker that isn't followed doesn't hold anything`() {
        val r = listOf("192.0.2.1" to Reading.Unsure, "192.0.2.2" to playing("B"))
        assertEquals(Decision.Follow("192.0.2.2", track("B")), FollowRules.decide(null, r, 0))
    }

    @Test
    fun `change detection by speaker, title, artist and art`() {
        val a = FollowRules.keyOf("192.0.2.1", Track("T", "A", "u"))
        assertEquals(a, FollowRules.keyOf("192.0.2.1", Track("T", "A", "u")))
        assertFalse(a == FollowRules.keyOf("192.0.2.2", Track("T", "A", "u")))
        assertFalse(a == FollowRules.keyOf("192.0.2.1", Track("T2", "A", "u")))
        assertFalse(a == FollowRules.keyOf("192.0.2.1", Track("T", "A2", "u")))
        assertFalse(a == FollowRules.keyOf("192.0.2.1", Track("T", "A", "u2")))
    }

    @Test
    fun `discovery runs at the start, every five minutes, and soon again while none is known`() {
        assertTrue(FollowRules.shouldDiscover(0, null))
        assertTrue(FollowRules.shouldDiscover(3, null))
        assertFalse(FollowRules.shouldDiscover(3, 4 * 60_000L))
        assertTrue(FollowRules.shouldDiscover(3, 5 * 60_000L))
        assertFalse(FollowRules.shouldDiscover(0, 5_000L))
        assertTrue(FollowRules.shouldDiscover(0, 10_000L))
    }
}
